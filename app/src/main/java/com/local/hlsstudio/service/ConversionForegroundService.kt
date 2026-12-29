package com.local.hlsstudio.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.local.hlsstudio.R
import com.local.hlsstudio.data.HistoryRepository
import com.local.hlsstudio.data.model.ConversionRequest
import com.local.hlsstudio.data.model.EncoderEngine
import com.local.hlsstudio.data.model.ExportHistoryEntry
import com.local.hlsstudio.data.model.ExportedFileInfo
import com.local.hlsstudio.data.model.JobStateBus
import com.local.hlsstudio.data.model.PipelineStage
import com.local.hlsstudio.data.model.VideoQuality
import com.local.hlsstudio.media.FfmpegCommandBuilder
import com.local.hlsstudio.media.HlsManifestGenerator
import com.local.hlsstudio.media.HlsRenditionSpec
import com.local.hlsstudio.media.MediaEngine
import com.local.hlsstudio.media.MediaEngineFactory
import com.local.hlsstudio.media.MediaStoreExporter
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.media.VideoProbeHelper
import com.local.hlsstudio.media.ZipPackager
import com.local.hlsstudio.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class ConversionForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pipelineMutex = Mutex()
    private val mediaEngine: MediaEngine = MediaEngineFactory.create()

    private val cancelledByUser = AtomicBoolean(false)
    private val timedOut = AtomicBoolean(false)
    private val lastNotifyElapsedMs = AtomicLong(0L)

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var currentJobId: String? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                handleCancelRequest()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val request = extractRequest(intent)
                if (request == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (activeJob?.isActive == true) {
                    JobStateBus.appendLog("[Studio] A conversion job is already running sequentially; ignoring duplicate start.")
                    return START_NOT_STICKY
                }
                cancelledByUser.set(false)
                timedOut.set(false)
                currentJobId = request.jobId

                startForegroundCompat(
                    buildProgressNotification(
                        stage = "Preparing ${request.outputId}...",
                        detail = request.sourceDisplayName,
                        percent = 0,
                        indeterminate = true,
                    ),
                )

                activeJob = serviceScope.launch {
                    pipelineMutex.withLock {
                        runConversionPipeline(request)
                    }
                }
                return START_NOT_STICKY
            }

            ACTION_MERGE -> {
                val request = extractMergeRequest(intent)
                if (request == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (activeJob?.isActive == true) {
                    JobStateBus.appendLog("[Studio] A job is already running sequentially; ignoring duplicate start.")
                    return START_NOT_STICKY
                }
                cancelledByUser.set(false)
                timedOut.set(false)
                currentJobId = request.jobId

                startForegroundCompat(
                    buildProgressNotification(
                        stage = "Merging ${request.outputId}...",
                        detail = "${request.clips.size} video clips",
                        percent = 0,
                        indeterminate = true,
                    ),
                )

                activeJob = serviceScope.launch {
                    pipelineMutex.withLock {
                        runMergePipeline(request)
                    }
                }
                return START_NOT_STICKY
            }

            else -> {
                if (activeJob?.isActive != true) {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        timedOut.set(true)
        JobStateBus.appendLog("[Studio] Foreground service time limit reached (fgsType=$fgsType); cancelling cleanly.")
        handleCancelRequest(isTimeout = true)
    }

    override fun onDestroy() {
        if (activeJob?.isActive == true) {
            cancelledByUser.set(true)
            mediaEngine.cancelActive()
            activeJob?.cancel()
        }
        releaseWakeLock()
        currentJobId?.let { StorageUtils.deleteJobWorkDir(cacheDir, it) }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleCancelRequest(isTimeout: Boolean = false) {
        if (!isTimeout) {
            cancelledByUser.set(true)
        }
        JobStateBus.appendLog(if (isTimeout) "[Studio] Stopping due to Android FGS timeout..." else "[Studio] Cancellation requested by user...")
        mediaEngine.cancelActive()
        val job = activeJob
        if (job?.isActive == true) {
            job.cancel()
        } else {
            currentJobId?.let { StorageUtils.deleteJobWorkDir(cacheDir, it) }
            releaseWakeLock()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun runConversionPipeline(request: ConversionRequest) {
        val startedAtMs = SystemClock.elapsedRealtime()
        val workDir = StorageUtils.jobWorkDir(cacheDir, request.jobId)
        val inputFile = File(request.inputFilePath)
        val hlsRootDir = File(workDir, "hls")
        val exportedFiles = mutableListOf<ExportedFileInfo>()

        fun elapsedMs() = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)

        JobStateBus.beginJob(request.jobId, request.outputId, "Reading video details...")
        acquireWakeLock()

        try {
            // -----------------------------------------------------------------
            // Stage 1: Inspecting Video & Dynamic Storage Check (3x or 4x for 2K/4K re-encode)
            // -----------------------------------------------------------------
            if (!inputFile.exists() || inputFile.length() <= 0L) {
                throw IllegalStateException("Could not read the selected video. Please choose it again.")
            }

            val stepAQualities = request.stepAQualities
            val hlsQualities = request.orderedHlsQualitiesDescending
            val freeBytes = StorageUtils.getFreeInternalBytes(cacheDir)
            val recommendedBytes = FfmpegCommandBuilder.computeRequiredStorageBytes(
                probe = request.probe,
                selectedStepAQualities = stepAQualities,
                forceAlignedKeyframesOnSource = request.forceAlignedKeyframesOnSource,
            )
            if (freeBytes < recommendedBytes) {
                val mult = if (recommendedBytes >= request.probe.fileSizeBytes * 4L) "4×" else "3×"
                JobStateBus.appendLog(
                    "[Warning] Free internal storage (${StorageUtils.formatBytes(freeBytes)}) is below recommended $mult (${StorageUtils.formatBytes(recommendedBytes)}).",
                )
            }
            if (freeBytes < request.probe.fileSizeBytes) {
                throw IllegalStateException(
                    "Not enough storage space: ${StorageUtils.formatBytes(freeBytes)} free, need at least ${StorageUtils.formatBytes(request.probe.fileSizeBytes)}.",
                )
            }

            val inspectSummary = "${request.probe.detectedTier.detectedBadgeLabel} • ${
                StorageUtils.formatBytes(request.probe.fileSizeBytes)
            }"
            JobStateBus.markStageCompleted(PipelineStage.INSPECTING, inspectSummary)
            JobStateBus.appendLog(
                "[Inspect] Detected ${request.probe.detectedTier.label} (${request.probe.displayWidth}×${request.probe.displayHeight}) • ${
                    StorageUtils.formatBytes(request.probe.fileSizeBytes)
                }",
            )

            val weights = buildStageWeights(request, stepAQualities, hlsQualities)
            val totalWeight = weights.total.coerceAtLeast(1f)
            var completedWeight = 0f

            fun estimateEtaMs(overall: Float, elapsed: Long): Long? {
                if (overall < 0.04f || elapsed < 1500L || overall >= 0.995f) return null
                val remaining = (elapsed.toDouble() / overall.toDouble()) * (1.0 - overall.toDouble())
                return remaining.toLong().coerceAtLeast(0L)
            }

            fun report(
                stageEnum: PipelineStage,
                stageLabel: String,
                detail: String,
                stepProgress: Float,
                currentStageWeight: Float,
                speedLabel: String? = null,
                forceNotify: Boolean = false,
            ) {
                val elapsed = elapsedMs()
                val overall = ((completedWeight + stepProgress.coerceIn(0f, 1f) * currentStageWeight) / totalWeight)
                    .coerceIn(0f, 1f)
                val eta = estimateEtaMs(overall, elapsed)
                JobStateBus.updateProgress(
                    activeStage = stageEnum,
                    stageLabel = stageLabel,
                    detailLabel = detail,
                    stepProgress = stepProgress,
                    overallProgress = overall,
                    speedLabel = speedLabel,
                    etaMs = eta,
                    elapsedMs = elapsed,
                )
                maybeNotifyProgress(
                    stage = stageLabel,
                    detail = detail,
                    percent = (overall * 100f).toInt().coerceIn(0, 100),
                    indeterminate = false,
                    force = forceNotify,
                )
            }

            // -----------------------------------------------------------------
            // Stage 2 (Step A): Encode / Copy Selected MP4 Outputs (highest -> lowest)
            // -----------------------------------------------------------------
            val stepAOutputs = linkedMapOf<VideoQuality, File>()
            val probeHelper = VideoProbeHelper(mediaEngine)

            for (quality in stepAQualities) {
                ensureActiveOrCancelled()
                val stageWeight = weights.stepA[quality] ?: 1f
                val isStreamCopy = FfmpegCommandBuilder.canStreamCopyTier(
                    probe = request.probe,
                    quality = quality,
                    forceAlignedKeyframesOnSource = request.forceAlignedKeyframesOnSource,
                )
                val outFile = File(workDir, "${request.outputId}_${quality.fileSuffix}.mp4")

                val stageLabel = if (isStreamCopy) {
                    "Fast copy ${quality.label}..."
                } else {
                    "Converting ${quality.label}..."
                }
                val preferHw = !isStreamCopy && request.encoderEngine == EncoderEngine.HARDWARE
                val modeDetail = when {
                    isStreamCopy -> "Instant copy"
                    preferHw -> "Hardware accelerated"
                    else -> "${request.encodePreset.displayLabel} speed"
                }
                val techMode = when {
                    isStreamCopy -> "Stream copy (-c copy)"
                    preferHw -> "MediaCodec H.264"
                    else -> "libx264 ${request.encodePreset.ffmpegName}"
                }

                val primaryCmd = FfmpegCommandBuilder.buildMp4Command(
                    inputPath = inputFile.absolutePath,
                    outputPath = outFile.absolutePath,
                    probe = request.probe,
                    quality = quality,
                    encodePreset = request.encodePreset,
                    forceAlignedKeyframesOnSource = request.forceAlignedKeyframesOnSource,
                    useHardwareEncoder = preferHw,
                )

                JobStateBus.appendLog("[Step A] $stageLabel ($techMode)")
                JobStateBus.appendLog("ffmpeg ${primaryCmd.joinToString(" ")}")
                report(PipelineStage.ENCODING_MP4, stageLabel, modeDetail, 0f, stageWeight, forceNotify = true)

                var result = mediaEngine.execute(
                    arguments = primaryCmd,
                    onLog = { line -> JobStateBus.appendLog(line) },
                    onProgress = { progress ->
                        val ratio = if (request.probe.durationMs > 0L) {
                            (progress.timeMs.toFloat() / request.probe.durationMs.toFloat()).coerceIn(0f, 0.99f)
                        } else {
                            0f
                        }
                        val speedTxt = if (progress.speed > 0.0) {
                            String.format(Locale.US, "%.2f×", progress.speed)
                        } else {
                            null
                        }
                        report(PipelineStage.ENCODING_MP4, stageLabel, modeDetail, ratio, stageWeight, speedLabel = speedTxt)
                    },
                )

                if (result.isCancelled || cancelledByUser.get() || timedOut.get()) {
                    throw CancellationException("Cancelled during $stageLabel")
                }

                // Graceful fallback: if hardware h264_mediacodec fails, automatically retry with libx264!
                if (preferHw && (!result.isSuccess || !outFile.exists() || outFile.length() <= 0L)) {
                    outFile.delete()
                    JobStateBus.appendLog(
                        "[Fallback] h264_mediacodec failed on ${quality.label} (code ${result.returnCode}); retrying with libx264...",
                    )
                    val fallbackDetail = "Standard mode (${request.encodePreset.displayLabel} speed)"
                    val fallbackCmd = FfmpegCommandBuilder.buildMp4Command(
                        inputPath = inputFile.absolutePath,
                        outputPath = outFile.absolutePath,
                        probe = request.probe,
                        quality = quality,
                        encodePreset = request.encodePreset,
                        forceAlignedKeyframesOnSource = request.forceAlignedKeyframesOnSource,
                        useHardwareEncoder = false,
                    )
                    JobStateBus.appendLog("ffmpeg ${fallbackCmd.joinToString(" ")}")
                    report(PipelineStage.ENCODING_MP4, stageLabel, fallbackDetail, 0f, stageWeight, forceNotify = true)

                    result = mediaEngine.execute(
                        arguments = fallbackCmd,
                        onLog = { line -> JobStateBus.appendLog(line) },
                        onProgress = { progress ->
                            val ratio = if (request.probe.durationMs > 0L) {
                                (progress.timeMs.toFloat() / request.probe.durationMs.toFloat()).coerceIn(0f, 0.99f)
                            } else {
                                0f
                            }
                            val speedTxt = if (progress.speed > 0.0) {
                                String.format(Locale.US, "%.2f×", progress.speed)
                            } else {
                                null
                            }
                            report(PipelineStage.ENCODING_MP4, stageLabel, fallbackDetail, ratio, stageWeight, speedLabel = speedTxt)
                        },
                    )

                    if (result.isCancelled || cancelledByUser.get() || timedOut.get()) {
                        throw CancellationException("Cancelled during $stageLabel")
                    }
                }

                if (!result.isSuccess || !outFile.exists() || outFile.length() <= 0L) {
                    val hint = result.failStackTrace?.take(240)
                        ?: result.lastLogs.lineSequence().lastOrNull().orEmpty()
                    JobStateBus.appendLog("[Error] Step A ${quality.label} failed (code ${result.returnCode}): $hint")
                    throw IllegalStateException("Could not finish converting ${quality.label}. Open Technical Details for more information.")
                }

                stepAOutputs[quality] = outFile
                completedWeight += stageWeight
                JobStateBus.appendLog("[Step A] Finished ${quality.label} (${StorageUtils.formatBytes(outFile.length())})")
                report(PipelineStage.ENCODING_MP4, stageLabel, modeDetail, 1f, 0f, forceNotify = false)
            }

            JobStateBus.markStageCompleted(
                PipelineStage.ENCODING_MP4,
                "Ready: ${stepAQualities.joinToString(", ") { it.label }}",
            )

            // -----------------------------------------------------------------
            // Stage 3 (Step B): Slice Flat HLS Segments (Zero Re-encoding)
            // -----------------------------------------------------------------
            val zipFile: File? = if (request.exportHlsZip && hlsQualities.isNotEmpty()) {
                hlsRootDir.mkdirs()
                val renditionSpecs = mutableListOf<HlsRenditionSpec>()

                var nextPlaylistIndex = 1
                var demuxedAudioPlaylistName: String? = null
                var demuxedAudioCodec = "mp4a.40.2"

                if (request.useDemuxedAudio) {
                    ensureActiveOrCancelled()
                    val audioSourceEntry = stepAOutputs.entries.first()
                    val audioSourceFile = audioSourceEntry.value
                    val audioProbe = probeHelper.probe(audioSourceFile.absolutePath).getOrElse { request.probe }
                    val audioProfile = audioProbe.audioProfile?.lowercase(Locale.ROOT).orEmpty()
                    demuxedAudioCodec = when {
                        audioProfile.contains("he-aacv2") -> "mp4a.40.29"
                        audioProfile.contains("he-aac") -> "mp4a.40.5"
                        else -> "mp4a.40.2"
                    }

                    val audioIdx = nextPlaylistIndex++
                    val audioPlaylistName = "playlist-$audioIdx.m3u8"
                    val audioCmd = FfmpegCommandBuilder.buildHlsAudioOnlySliceCommand(
                        inputMp4Path = audioSourceFile.absolutePath,
                        hlsRootDir = hlsRootDir,
                        playlistIndex = audioIdx,
                        segmentDuration = request.segmentDuration,
                        zeroPadSegments = request.zeroPadSegments,
                    )

                    val stageLabel = "Preparing audio track..."
                    JobStateBus.appendLog("[Step B] Slicing audio ($audioPlaylistName)...")
                    JobStateBus.appendLog("ffmpeg ${audioCmd.joinToString(" ")}")
                    report(PipelineStage.SLICING_HLS, stageLabel, "Separate audio • instant split", 0f, weights.stepBAudio, forceNotify = true)

                    val audioResult = mediaEngine.execute(
                        arguments = audioCmd,
                        onLog = { line -> JobStateBus.appendLog(line) },
                        onProgress = { progress ->
                            val ratio = if (audioProbe.durationMs > 0L) {
                                (progress.timeMs.toFloat() / audioProbe.durationMs.toFloat()).coerceIn(0f, 0.99f)
                            } else {
                                0f
                            }
                            report(PipelineStage.SLICING_HLS, stageLabel, "Separate audio • instant split", ratio, weights.stepBAudio)
                        },
                    )
                    if (audioResult.isCancelled || cancelledByUser.get() || timedOut.get()) {
                        throw CancellationException("Cancelled during $stageLabel")
                    }
                    val audioPlaylistFile = File(hlsRootDir, audioPlaylistName)
                    if (!audioResult.isSuccess || !audioPlaylistFile.exists()) {
                        JobStateBus.appendLog("[Error] Audio slicing failed (code ${audioResult.returnCode})")
                        throw IllegalStateException("Could not prepare the separate audio track. Open Technical Details for more information.")
                    }
                    HlsManifestGenerator.normalizeMediaPlaylistFile(audioPlaylistFile)
                    demuxedAudioPlaylistName = audioPlaylistName
                    completedWeight += weights.stepBAudio
                }

                for (quality in hlsQualities) {
                    ensureActiveOrCancelled()
                    val mp4File = stepAOutputs[quality]
                        ?: throw IllegalStateException("Missing converted video for ${quality.label}.")
                    val playlistIndex = nextPlaylistIndex++
                    val playlistFileName = "playlist-$playlistIndex.m3u8"
                    val stageWeight = weights.stepB[quality] ?: 1f
                    val stageLabel = "Preparing ${quality.label} stream..."
                    val includeAudioInVariant = !request.useDemuxedAudio && request.probe.hasAudio
                    val modeLabel = if (request.useDemuxedAudio) "Video only" else if (includeAudioInVariant) "Combined audio" else "Video only"
                    val detail = "${request.segmentDuration.seconds}s clips • $modeLabel"

                    val probedOutput = probeHelper.probe(mp4File.absolutePath).getOrElse { request.probe }
                    val sliceCmd = FfmpegCommandBuilder.buildHlsSliceCommand(
                        inputMp4Path = mp4File.absolutePath,
                        hlsRootDir = hlsRootDir,
                        playlistIndex = playlistIndex,
                        segmentDuration = request.segmentDuration,
                        includeAudio = includeAudioInVariant && probedOutput.hasAudio,
                        zeroPadSegments = request.zeroPadSegments,
                    )

                    JobStateBus.appendLog("[Step B] Slicing $playlistFileName (${quality.label})")
                    JobStateBus.appendLog("ffmpeg ${sliceCmd.joinToString(" ")}")
                    report(PipelineStage.SLICING_HLS, stageLabel, detail, 0f, stageWeight, forceNotify = true)

                    val result = mediaEngine.execute(
                        arguments = sliceCmd,
                        onLog = { line -> JobStateBus.appendLog(line) },
                        onProgress = { progress ->
                            val ratio = if (probedOutput.durationMs > 0L) {
                                (progress.timeMs.toFloat() / probedOutput.durationMs.toFloat()).coerceIn(0f, 0.99f)
                            } else {
                                0f
                            }
                            report(PipelineStage.SLICING_HLS, stageLabel, detail, ratio, stageWeight)
                        },
                    )

                    if (result.isCancelled || cancelledByUser.get() || timedOut.get()) {
                        throw CancellationException("Cancelled during $stageLabel")
                    }
                    val playlistFile = File(hlsRootDir, playlistFileName)
                    if (!result.isSuccess || !playlistFile.exists()) {
                        JobStateBus.appendLog("[Error] HLS slicing failed for ${quality.label} (code ${result.returnCode})")
                        throw IllegalStateException("Could not prepare streaming segments for ${quality.label}. Open Technical Details for more information.")
                    }

                    HlsManifestGenerator.normalizeMediaPlaylistFile(playlistFile)

                    renditionSpecs.add(
                        HlsRenditionSpec(
                            quality = quality,
                            playlistIndex = playlistIndex,
                            playlistFileName = playlistFileName,
                            mp4SizeBytes = mp4File.length(),
                            probedOutput = probedOutput,
                        ),
                    )
                    completedWeight += stageWeight
                    JobStateBus.appendLog("[Step B] Sliced $playlistFileName (${quality.label})")
                }

                val masterFile = HlsManifestGenerator.writeMasterPlaylist(
                    hlsRootDir = hlsRootDir,
                    renditions = renditionSpecs,
                    demuxedAudioPlaylistFileName = demuxedAudioPlaylistName,
                    demuxedAudioCodecCode = demuxedAudioCodec,
                )
                val totalFlatFiles = hlsRootDir.listFiles { f -> f.isFile }?.size ?: 0
                JobStateBus.appendLog("[Step B] Generated master.m3u8 (${masterFile.length()} B), $totalFlatFiles flat files")
                JobStateBus.markStageCompleted(
                    PipelineStage.SLICING_HLS,
                    "$totalFlatFiles streaming file(s) ready",
                )

                // -------------------------------------------------------------
                // Stage 4a (Step C): Flat Uncompressed ZIP
                // -------------------------------------------------------------
                ensureActiveOrCancelled()
                val targetZip = File(workDir, "${request.outputId}_hls.zip")
                val zipWeight = weights.stepC
                val zipStage = "Creating ZIP package..."
                JobStateBus.appendLog("[Step C] Creating flat stored ZIP: ${targetZip.name}")
                report(PipelineStage.PACKAGING_EXPORTING, zipStage, "Packaging streaming files...", 0f, zipWeight, forceNotify = true)

                ZipPackager.zipDirectoryFlat(
                    sourceDir = hlsRootDir,
                    outputZipFile = targetZip,
                    entryTimestampMs = System.currentTimeMillis(),
                    onProgress = { written, total ->
                        val ratio = (written.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        report(
                            PipelineStage.PACKAGING_EXPORTING,
                            zipStage,
                            "${StorageUtils.formatBytes(written)} / ${StorageUtils.formatBytes(total)}",
                            ratio,
                            zipWeight,
                        )
                    },
                )
                completedWeight += zipWeight
                JobStateBus.appendLog("[Step C] ZIP ready (${StorageUtils.formatBytes(targetZip.length())})")
                targetZip
            } else {
                JobStateBus.markStageCompleted(PipelineStage.SLICING_HLS, "Not selected (MP4 only)")
                null
            }

            // -----------------------------------------------------------------
            // Stage 4b (Step D): Export via MediaStore
            // -----------------------------------------------------------------
            ensureActiveOrCancelled()
            val filesToExport = mutableListOf<Triple<File, String, String>>()
            if (zipFile != null && zipFile.exists()) {
                filesToExport.add(Triple(zipFile, zipFile.name, "application/zip"))
            }
            for (quality in VideoQuality.entries.sortedByDescending { it.rank }) {
                if (quality in request.mp4Qualities) {
                    val file = stepAOutputs[quality]
                    if (file != null && file.exists()) {
                        filesToExport.add(
                            Triple(file, "${request.outputId}_${quality.fileSuffix}.mp4", "video/mp4"),
                        )
                    }
                }
            }

            val exportTotalBytes = filesToExport.sumOf { it.first.length() }.coerceAtLeast(1L)
            var exportedBytesSoFar = 0L
            val exportWeight = weights.stepD

            for ((srcFile, targetName, mimeType) in filesToExport) {
                ensureActiveOrCancelled()
                val stage = "Saving files to Downloads..."
                JobStateBus.appendLog("[Step D] Saving $targetName")
                val info = MediaStoreExporter.exportFile(
                    context = this@ConversionForegroundService,
                    sourceFile = srcFile,
                    sanitizedFolderName = request.outputId,
                    targetFileName = targetName,
                    mimeType = mimeType,
                    onBytesCopied = { copied, _ ->
                        val totalRatio = ((exportedBytesSoFar + copied).toFloat() / exportTotalBytes.toFloat())
                            .coerceIn(0f, 1f)
                        report(PipelineStage.PACKAGING_EXPORTING, stage, targetName, totalRatio, exportWeight)
                    },
                )
                exportedBytesSoFar += srcFile.length()
                exportedFiles.add(info)
            }
            completedWeight += exportWeight

            val outputFolder = exportedFiles.firstOrNull()?.relativeFolder
                ?: "Downloads/LocalHLS/${request.outputId}"
            val finalElapsed = elapsedMs()

            val historyEntry = ExportHistoryEntry(
                id = UUID.randomUUID().toString(),
                outputId = request.outputId,
                createdAtEpochMs = System.currentTimeMillis(),
                elapsedMs = finalElapsed,
                outputFolder = outputFolder,
                hasHlsZip = zipFile != null,
                qualities = request.stepAQualities.map { it.label },
                totalSizeBytes = exportedFiles.sumOf { it.sizeBytes },
                files = exportedFiles.toList(),
            )
            runCatching { HistoryRepository.addEntry(this@ConversionForegroundService, historyEntry) }
            if (request.consumesHdUnlockCredit) {
                runCatching { HistoryRepository.consumeHdUnlockCredit(this@ConversionForegroundService) }
            }

            JobStateBus.appendLog("[Done] Exported ${exportedFiles.size} file(s) to $outputFolder")
            JobStateBus.markCompleted(outputFolder, exportedFiles, finalElapsed)
            postTerminalNotification(
                title = "Conversion complete • ${request.outputId}",
                text = "Saved ${exportedFiles.size} file(s) to $outputFolder",
            )
        } catch (_: CancellationException) {
            val message = if (timedOut.get()) {
                "Stopped: Android background processing time limit reached."
            } else {
                "Temporary files cleaned up."
            }
            JobStateBus.appendLog("[Studio] Job cancelled. Cleaning temp files...")
            if (timedOut.get()) {
                JobStateBus.markFailed(message, elapsedMs())
                postTerminalNotification("Conversion stopped", message)
            } else {
                JobStateBus.markCancelled(elapsedMs())
                postTerminalNotification("Conversion cancelled", message)
            }
        } catch (t: Throwable) {
            val err = t.message?.takeIf { it.isNotBlank() } ?: "Unexpected conversion error."
            JobStateBus.appendLog("[Error] $err")
            JobStateBus.markFailed(err, elapsedMs())
            postTerminalNotification("Conversion failed", err)
        } finally {
            StorageUtils.deleteJobWorkDir(cacheDir, request.jobId)
            releaseWakeLock()
            currentJobId = null
            activeJob = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun ensureActiveOrCancelled() {
        kotlin.coroutines.coroutineContext.ensureActive()
        if (cancelledByUser.get() || timedOut.get()) {
            throw CancellationException("Job cancelled")
        }
    }

    private fun buildStageWeights(
        request: ConversionRequest,
        stepAQualities: List<VideoQuality>,
        hlsQualities: List<VideoQuality>,
    ): StageWeights {
        val stepA = stepAQualities.associateWith { q ->
            if (FfmpegCommandBuilder.canStreamCopyTier(request.probe, q, request.forceAlignedKeyframesOnSource)) {
                6f
            } else {
                q.workWeight
            }
        }
        val stepBAudio = if (request.useDemuxedAudio) 4f else 0f
        val stepB = hlsQualities.associateWith { 6f }
        val stepC = if (hlsQualities.isNotEmpty()) 10f else 0f
        val stepD = 8f
        val total = stepA.values.sum() + stepBAudio + stepB.values.sum() + stepC + stepD
        return StageWeights(stepA, stepBAudio, stepB, stepC, stepD, total)
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        val lock = wakeLock
        wakeLock = null
        if (lock != null && lock.isHeld) {
            runCatching { lock.release() }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        val fgsType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        lastNotifyElapsedMs.set(SystemClock.elapsedRealtime())
    }

    private fun maybeNotifyProgress(
        stage: String,
        detail: String,
        percent: Int,
        indeterminate: Boolean,
        force: Boolean,
    ) {
        val now = SystemClock.elapsedRealtime()
        val prev = lastNotifyElapsedMs.get()
        if (!force && now - prev < NOTIFY_THROTTLE_MS) return
        if (lastNotifyElapsedMs.compareAndSet(prev, now) || force) {
            runCatching {
                notificationManager.notify(
                    NOTIFICATION_ID,
                    buildProgressNotification(stage, detail, percent, indeterminate),
                )
            }
        }
    }

    private fun buildProgressNotification(
        stage: String,
        detail: String,
        percent: Int,
        indeterminate: Boolean,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val cancelIntent = Intent(this, ConversionForegroundService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val text = if (detail.isNotBlank()) "$detail • $percent%" else "$percent%"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(stage)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(contentPendingIntent)
            .setProgress(100, percent, indeterminate)
            .addAction(
                R.drawable.ic_stop,
                getString(R.string.action_cancel),
                cancelPendingIntent,
            )
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun postTerminalNotification(title: String, text: String) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()
        runCatching {
            notificationManager.notify(RESULT_NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private suspend fun runMergePipeline(request: com.local.hlsstudio.data.model.MergeRequest) {
        val startedAtMs = SystemClock.elapsedRealtime()
        val mergeWorkDir = StorageUtils.jobWorkDir(cacheDir, request.jobId)
        val studioJobId = if (request.sendToStudioAfterMerge) UUID.randomUUID().toString().take(12) else null
        val targetOutFile = if (studioJobId != null) {
            File(StorageUtils.jobWorkDir(cacheDir, studioJobId), "input.mp4")
        } else {
            File(mergeWorkDir, "${request.outputId}_merged.mp4")
        }
        targetOutFile.parentFile?.mkdirs()

        fun elapsedMs() = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)

        JobStateBus.beginJob(
            jobId = request.jobId,
            outputId = request.outputId,
            initialStage = "Checking clips...",
            jobKind = com.local.hlsstudio.data.model.JobKind.MERGE,
        )
        acquireWakeLock()

        var succeededForStudio = false
        try {
            if (request.clips.size < 2) {
                throw IllegalStateException("Please add at least 2 videos to merge.")
            }
            val missing = request.clips.firstOrNull { !File(it.filePath).exists() }
            if (missing != null) {
                throw IllegalStateException("Missing clip: ${missing.displayName}. Please add it again.")
            }

            val totalDurationMs = request.compatibility.totalDurationMs.coerceAtLeast(1L)
            val totalInputBytes = request.compatibility.totalInputBytes
            val freeBytes = StorageUtils.getFreeInternalBytes(cacheDir)
            if (freeBytes < totalInputBytes) {
                throw IllegalStateException(
                    "Not enough storage space: ${StorageUtils.formatBytes(freeBytes)} free, need at least ${StorageUtils.formatBytes(totalInputBytes)}.",
                )
            }

            val compat = request.compatibility
            JobStateBus.markStageCompleted(
                PipelineStage.INSPECTING,
                "${request.clips.size} clips • ${StorageUtils.formatDuration(totalDurationMs)}",
            )
            JobStateBus.appendLog("[Merge] ${request.clips.size} clips | canStreamCopy=${compat.canStreamCopy} | ${compat.reason}")

            fun reportMerge(
                stageEnum: PipelineStage,
                stageLabel: String,
                detail: String,
                stepProgress: Float,
                overallProgress: Float,
                speedLabel: String? = null,
                forceNotify: Boolean = false,
            ) {
                val elapsed = elapsedMs()
                val eta = if (overallProgress >= 0.04f && elapsed >= 1200L && overallProgress < 0.995f) {
                    ((elapsed.toDouble() / overallProgress.toDouble()) * (1.0 - overallProgress.toDouble()))
                        .toLong().coerceAtLeast(0L)
                } else {
                    null
                }
                JobStateBus.updateProgress(
                    activeStage = stageEnum,
                    stageLabel = stageLabel,
                    detailLabel = detail,
                    stepProgress = stepProgress,
                    overallProgress = overallProgress,
                    speedLabel = speedLabel,
                    etaMs = eta,
                    elapsedMs = elapsed,
                )
                maybeNotifyProgress(
                    stage = stageLabel,
                    detail = detail,
                    percent = (overallProgress * 100f).toInt().coerceIn(0, 100),
                    indeterminate = false,
                    force = forceNotify,
                )
            }

            val stageLabel = if (compat.canStreamCopy) "Joining clips..." else "Merging videos..."
            val modeDetail = if (compat.canStreamCopy) "Instant Fast Join" else "Matching format (${compat.targetWidth}×${compat.targetHeight})"

            var cmd: List<String>
            val preferHw = !compat.canStreamCopy && request.encoderEngine == EncoderEngine.HARDWARE
            if (compat.canStreamCopy) {
                val concatFile = File(mergeWorkDir, "concat.txt")
                concatFile.writeText(
                    FfmpegCommandBuilder.buildConcatListContent(request.clips.map { it.filePath }),
                )
                cmd = FfmpegCommandBuilder.buildMergeFastCopyCommand(
                    concatListPath = concatFile.absolutePath,
                    outputPath = targetOutFile.absolutePath,
                )
            } else {
                cmd = FfmpegCommandBuilder.buildMergeReencodeCommand(
                    clips = request.clips,
                    compatibility = compat,
                    outputPath = targetOutFile.absolutePath,
                    encodePreset = request.encodePreset,
                    useHardwareEncoder = preferHw,
                )
            }

            JobStateBus.appendLog("ffmpeg ${cmd.joinToString(" ")}")
            reportMerge(PipelineStage.ENCODING_MP4, stageLabel, modeDetail, 0f, 0.02f, forceNotify = true)

            var result = mediaEngine.execute(
                arguments = cmd,
                onLog = { line -> JobStateBus.appendLog(line) },
                onProgress = { progress ->
                    val ratio = (progress.timeMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 0.99f)
                    val speedTxt = if (progress.speed > 0.0) {
                        String.format(Locale.US, "%.2f×", progress.speed)
                    } else {
                        null
                    }
                    reportMerge(
                        PipelineStage.ENCODING_MP4,
                        stageLabel,
                        modeDetail,
                        ratio,
                        0.05f + ratio * (if (request.sendToStudioAfterMerge) 0.92f else 0.78f),
                        speedLabel = speedTxt,
                    )
                },
            )

            if (result.isCancelled || cancelledByUser.get() || timedOut.get()) {
                throw CancellationException("Cancelled during merge")
            }

            // Fallback from hardware MediaCodec to libx264 on merge failure
            if (preferHw && (!result.isSuccess || !targetOutFile.exists() || targetOutFile.length() <= 0L)) {
                targetOutFile.delete()
                JobStateBus.appendLog("[Fallback] h264_mediacodec merge failed (code ${result.returnCode}); retrying with libx264...")
                cmd = FfmpegCommandBuilder.buildMergeReencodeCommand(
                    clips = request.clips,
                    compatibility = compat,
                    outputPath = targetOutFile.absolutePath,
                    encodePreset = request.encodePreset,
                    useHardwareEncoder = false,
                )
                JobStateBus.appendLog("ffmpeg ${cmd.joinToString(" ")}")
                result = mediaEngine.execute(
                    arguments = cmd,
                    onLog = { line -> JobStateBus.appendLog(line) },
                    onProgress = { progress ->
                        val ratio = (progress.timeMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 0.99f)
                        val speedTxt = if (progress.speed > 0.0) {
                            String.format(Locale.US, "%.2f×", progress.speed)
                        } else {
                            null
                        }
                        reportMerge(
                            PipelineStage.ENCODING_MP4,
                            stageLabel,
                            "Standard mode (${request.encodePreset.displayLabel} speed)",
                            ratio,
                            0.05f + ratio * (if (request.sendToStudioAfterMerge) 0.92f else 0.78f),
                            speedLabel = speedTxt,
                        )
                    },
                )
                if (result.isCancelled || cancelledByUser.get() || timedOut.get()) {
                    throw CancellationException("Cancelled during merge")
                }
            }

            if (!result.isSuccess || !targetOutFile.exists() || targetOutFile.length() <= 0L) {
                JobStateBus.appendLog("[Error] Merge failed (code ${result.returnCode}): ${result.lastLogs.takeLast(300)}")
                throw IllegalStateException("Could not merge these videos. Open Technical Details for more information.")
            }

            JobStateBus.markStageCompleted(PipelineStage.ENCODING_MP4, StorageUtils.formatBytes(targetOutFile.length()))
            JobStateBus.markStageCompleted(PipelineStage.SLICING_HLS, if (request.sendToStudioAfterMerge) "Opening in Studio" else "Skipped (MP4 only)")

            if (request.sendToStudioAfterMerge && studioJobId != null) {
                succeededForStudio = true
                val finalElapsed = elapsedMs()
                JobStateBus.appendLog("[Done] Merged clip staged for Studio (${StorageUtils.formatBytes(targetOutFile.length())})")
                JobStateBus.markCompleted(
                    outputFolderLabel = "Ready in Studio",
                    exportedFiles = emptyList(),
                    elapsedMs = finalElapsed,
                    mergedStagedPath = targetOutFile.absolutePath,
                    mergedDisplayName = "${request.outputId}_merged.mp4",
                    mergedJobId = studioJobId,
                )
                postTerminalNotification(
                    title = "Videos merged • ${request.outputId}",
                    text = "Ready to convert in Studio.",
                )
            } else {
                ensureActiveOrCancelled()
                val targetName = "${request.outputId}_merged.mp4"
                reportMerge(PipelineStage.PACKAGING_EXPORTING, "Saving merged video...", targetName, 0f, 0.85f, forceNotify = true)
                val info = MediaStoreExporter.exportFile(
                    context = this@ConversionForegroundService,
                    sourceFile = targetOutFile,
                    sanitizedFolderName = request.outputId,
                    targetFileName = targetName,
                    mimeType = "video/mp4",
                    onBytesCopied = { copied, total ->
                        val ratio = (copied.toFloat() / total.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        reportMerge(PipelineStage.PACKAGING_EXPORTING, "Saving merged video...", targetName, ratio, 0.85f + ratio * 0.14f)
                    },
                )
                val historyEntry = ExportHistoryEntry(
                    id = UUID.randomUUID().toString(),
                    outputId = request.outputId,
                    createdAtEpochMs = System.currentTimeMillis(),
                    elapsedMs = elapsedMs(),
                    outputFolder = info.relativeFolder,
                    hasHlsZip = false,
                    qualities = listOf("Merged MP4"),
                    totalSizeBytes = info.sizeBytes,
                    files = listOf(info),
                )
                runCatching { HistoryRepository.addEntry(this@ConversionForegroundService, historyEntry) }
                JobStateBus.appendLog("[Done] Exported $targetName to ${info.relativeFolder}")
                JobStateBus.markCompleted(info.relativeFolder, listOf(info), elapsedMs())
                postTerminalNotification(
                    title = "Merge complete • ${request.outputId}",
                    text = "Saved $targetName to ${info.relativeFolder}",
                )
            }
        } catch (_: CancellationException) {
            val message = if (timedOut.get()) {
                "Stopped: Android background processing time limit reached."
            } else {
                "Temporary files cleaned up."
            }
            if (timedOut.get()) {
                JobStateBus.markFailed(message, elapsedMs())
                postTerminalNotification("Merge stopped", message)
            } else {
                JobStateBus.markCancelled(elapsedMs())
                postTerminalNotification("Merge cancelled", message)
            }
        } catch (t: Throwable) {
            val err = t.message?.takeIf { it.isNotBlank() } ?: "Unexpected error while merging videos."
            JobStateBus.appendLog("[Error] $err")
            JobStateBus.markFailed(err, elapsedMs())
            postTerminalNotification("Merge failed", err)
        } finally {
            StorageUtils.deleteJobWorkDir(cacheDir, request.jobId)
            if (studioJobId != null && !succeededForStudio) {
                StorageUtils.deleteJobWorkDir(cacheDir, studioJobId)
            }
            releaseWakeLock()
            currentJobId = null
            activeJob = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractRequest(intent: Intent): ConversionRequest? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getSerializableExtra(EXTRA_REQUEST, ConversionRequest::class.java)
        } else {
            intent.getSerializableExtra(EXTRA_REQUEST) as? ConversionRequest
        }
    }

    @Suppress("DEPRECATION")
    private fun extractMergeRequest(intent: Intent): com.local.hlsstudio.data.model.MergeRequest? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getSerializableExtra(EXTRA_MERGE_REQUEST, com.local.hlsstudio.data.model.MergeRequest::class.java)
        } else {
            intent.getSerializableExtra(EXTRA_MERGE_REQUEST) as? com.local.hlsstudio.data.model.MergeRequest
        }
    }

    private data class StageWeights(
        val stepA: Map<VideoQuality, Float>,
        val stepBAudio: Float,
        val stepB: Map<VideoQuality, Float>,
        val stepC: Float,
        val stepD: Float,
        val total: Float,
    )

    companion object {
        const val ACTION_START = "com.local.hlsstudio.action.START"
        const val ACTION_MERGE = "com.local.hlsstudio.action.MERGE"
        const val ACTION_CANCEL = "com.local.hlsstudio.action.CANCEL"
        const val EXTRA_REQUEST = "extra_conversion_request"
        const val EXTRA_MERGE_REQUEST = "extra_merge_request"

        private const val CHANNEL_ID = "local_hls_conversion"
        private const val NOTIFICATION_ID = 1001
        private const val RESULT_NOTIFICATION_ID = 1002
        private const val WAKE_LOCK_TAG = "LocalHLSStudio::ConversionWakeLock"
        private const val WAKE_LOCK_TIMEOUT_MS = 2L * 60L * 60L * 1000L
        private const val NOTIFY_THROTTLE_MS = 400L

        fun start(context: Context, request: ConversionRequest) {
            val intent = Intent(context, ConversionForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_REQUEST, request)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startMerge(context: Context, request: com.local.hlsstudio.data.model.MergeRequest) {
            val intent = Intent(context, ConversionForegroundService::class.java).apply {
                action = ACTION_MERGE
                putExtra(EXTRA_MERGE_REQUEST, request)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancel(context: Context) {
            val intent = Intent(context, ConversionForegroundService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }
}
