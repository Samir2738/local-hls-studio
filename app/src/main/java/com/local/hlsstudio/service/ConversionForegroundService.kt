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
import com.local.hlsstudio.data.model.ConversionRequest
import com.local.hlsstudio.data.model.ExportedFileInfo
import com.local.hlsstudio.data.model.JobStateBus
import com.local.hlsstudio.data.model.QualityPreset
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
                        stage = "Preparing conversion...",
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

        JobStateBus.beginJob(request.jobId, "Preparing...")
        acquireWakeLock()

        try {
            if (!inputFile.exists() || inputFile.length() <= 0L) {
                throw IllegalStateException("Input file not found in temp cache. Please pick the MP4 again.")
            }

            val freeBytes = StorageUtils.getFreeInternalBytes(cacheDir)
            val recommendedBytes = request.probe.recommendedDiskBytes
            if (freeBytes < recommendedBytes) {
                JobStateBus.appendLog(
                    "[Warning] Free internal storage (${StorageUtils.formatBytes(freeBytes)}) is below recommended 3× (${StorageUtils.formatBytes(recommendedBytes)}).",
                )
            }
            if (freeBytes < request.probe.fileSizeBytes) {
                throw IllegalStateException(
                    "Insufficient storage: ${StorageUtils.formatBytes(freeBytes)} free, need at least ${StorageUtils.formatBytes(request.probe.fileSizeBytes)}.",
                )
            }

            // Build deterministic weighted progress plan so overall bar moves smoothly from 0% to 100%.
            val stepAQualities = request.stepAQualities
            val hlsQualities = request.orderedHlsQualities
            val weights = buildStageWeights(request, stepAQualities, hlsQualities)
            val totalWeight = weights.total.coerceAtLeast(1f)
            var completedWeight = 0f

            fun report(
                stage: String,
                detail: String,
                stepProgress: Float,
                currentStageWeight: Float,
                speedLabel: String? = null,
                forceNotify: Boolean = false,
            ) {
                val overall = ((completedWeight + stepProgress.coerceIn(0f, 1f) * currentStageWeight) / totalWeight)
                    .coerceIn(0f, 1f)
                JobStateBus.updateProgress(
                    stageLabel = stage,
                    detailLabel = detail,
                    stepProgress = stepProgress,
                    overallProgress = overall,
                    speedLabel = speedLabel,
                    elapsedMs = elapsedMs(),
                )
                maybeNotifyProgress(
                    stage = stage,
                    detail = detail,
                    percent = (overall * 100f).toInt().coerceIn(0, 100),
                    indeterminate = false,
                    force = forceNotify,
                )
            }

            // -----------------------------------------------------------------
            // Step A: Generate Selected MP4 Outputs (360p, 480p, 720p) ONCE
            // -----------------------------------------------------------------
            val stepAOutputs = linkedMapOf<QualityPreset, File>()
            val probeHelper = VideoProbeHelper(mediaEngine)

            for (quality in stepAQualities) {
                ensureActiveOrCancelled()
                val stageWeight = weights.stepA[quality] ?: 1f
                val isStreamCopy = quality == QualityPreset.P720 &&
                    FfmpegCommandBuilder.canStreamCopy720p(request.probe, request.forceAlignedKeyframes720p)
                val stageLabel = if (isStreamCopy) {
                    "Copying ${quality.label}..."
                } else {
                    "Encoding ${quality.label}..."
                }
                val modeDetail = if (isStreamCopy) {
                    "Stream copy (-c copy, no re-encode)"
                } else {
                    "libx264 ${request.encodePreset.ffmpegName} • CRF ${quality.crf} • 2s GOP"
                }

                val outFile = File(workDir, "${request.sanitizedBaseName}_${quality.label}.mp4")
                val cmd = FfmpegCommandBuilder.buildMp4Command(
                    inputPath = inputFile.absolutePath,
                    outputPath = outFile.absolutePath,
                    probe = request.probe,
                    quality = quality,
                    encodePreset = request.encodePreset,
                    forceAlignedKeyframes720p = request.forceAlignedKeyframes720p,
                )

                JobStateBus.appendLog("[Step A] $stageLabel")
                JobStateBus.appendLog("ffmpeg ${cmd.joinToString(" ")}")
                report(stageLabel, modeDetail, 0f, stageWeight, forceNotify = true)

                val result = mediaEngine.execute(
                    arguments = cmd,
                    onLog = { line -> JobStateBus.appendLog(line) },
                    onProgress = { progress ->
                        val ratio = if (request.probe.durationMs > 0L) {
                            (progress.timeMs.toFloat() / request.probe.durationMs.toFloat()).coerceIn(0f, 0.99f)
                        } else {
                            0f
                        }
                        val speedTxt = if (progress.speed > 0.0) {
                            String.format(Locale.US, "%.2fx", progress.speed)
                        } else {
                            null
                        }
                        report(stageLabel, modeDetail, ratio, stageWeight, speedLabel = speedTxt)
                    },
                )

                if (result.isCancelled || cancelledByUser.get() || timedOut.get()) {
                    throw CancellationException("Cancelled during $stageLabel")
                }
                if (!result.isSuccess || !outFile.exists() || outFile.length() <= 0L) {
                    val hint = result.failStackTrace?.take(240)
                        ?: result.lastLogs.lineSequence().lastOrNull().orEmpty()
                    throw IllegalStateException("FFmpeg failed during $stageLabel (code ${result.returnCode}). $hint")
                }

                stepAOutputs[quality] = outFile
                completedWeight += stageWeight
                JobStateBus.appendLog("[Step A] Finished ${quality.label} (${StorageUtils.formatBytes(outFile.length())})")
                report(stageLabel, modeDetail, 1f, 0f, forceNotify = false)
            }

            // -----------------------------------------------------------------
            // Step B: Slice Step A MP4s into HLS (Zero Re-encoding)
            // -----------------------------------------------------------------
            val zipFile: File? = if (request.exportHlsZip && hlsQualities.isNotEmpty()) {
                hlsRootDir.mkdirs()
                val renditionSpecs = mutableListOf<HlsRenditionSpec>()

                for (quality in hlsQualities) {
                    ensureActiveOrCancelled()
                    val mp4File = stepAOutputs[quality]
                        ?: throw IllegalStateException("Missing Step A output for HLS ${quality.label}")
                    val renditionDir = File(hlsRootDir, quality.label).apply { mkdirs() }
                    val stageWeight = weights.stepB[quality] ?: 1f
                    val stageLabel = "Slicing HLS ${quality.label}..."
                    val detail = "Zero re-encode (-c copy) • ${request.segmentDuration.seconds}s segments"

                    // Probe generated MP4 for exact resolution, RFC 6381 codecs, and duration.
                    val probedOutput = probeHelper.probe(mp4File.absolutePath)
                        .getOrElse { request.probe }

                    val sliceCmd = FfmpegCommandBuilder.buildHlsSliceCommand(
                        inputMp4Path = mp4File.absolutePath,
                        renditionDir = renditionDir,
                        segmentDuration = request.segmentDuration,
                        hasAudio = probedOutput.hasAudio,
                    )

                    JobStateBus.appendLog("[Step B] $stageLabel")
                    JobStateBus.appendLog("ffmpeg ${sliceCmd.joinToString(" ")}")
                    report(stageLabel, detail, 0f, stageWeight, forceNotify = true)

                    val result = mediaEngine.execute(
                        arguments = sliceCmd,
                        onLog = { line -> JobStateBus.appendLog(line) },
                        onProgress = { progress ->
                            val ratio = if (probedOutput.durationMs > 0L) {
                                (progress.timeMs.toFloat() / probedOutput.durationMs.toFloat()).coerceIn(0f, 0.99f)
                            } else {
                                0f
                            }
                            report(stageLabel, detail, ratio, stageWeight)
                        },
                    )

                    if (result.isCancelled || cancelledByUser.get() || timedOut.get()) {
                        throw CancellationException("Cancelled during $stageLabel")
                    }
                    val indexPlaylist = File(renditionDir, "index.m3u8")
                    if (!result.isSuccess || !indexPlaylist.exists()) {
                        throw IllegalStateException("HLS slicing failed for ${quality.label} (code ${result.returnCode}).")
                    }

                    renditionSpecs.add(
                        HlsRenditionSpec(
                            quality = quality,
                            folderName = quality.label,
                            mp4SizeBytes = mp4File.length(),
                            probedOutput = probedOutput,
                        ),
                    )
                    completedWeight += stageWeight
                    JobStateBus.appendLog("[Step B] Sliced ${quality.label} -> ${renditionDir.list()?.size ?: 0} files")
                }

                // Write relative master.m3u8
                val masterFile = HlsManifestGenerator.writeMasterPlaylist(hlsRootDir, renditionSpecs)
                JobStateBus.appendLog("[Step B] Generated master.m3u8 (${masterFile.length()} B)")

                // -------------------------------------------------------------
                // Step C: Zip the HLS Folder (NO_COMPRESSION, flat root)
                // -------------------------------------------------------------
                ensureActiveOrCancelled()
                val targetZip = File(workDir, "${request.sanitizedBaseName}_hls.zip")
                val zipWeight = weights.stepC
                val zipStage = "Zipping HLS package..."
                JobStateBus.appendLog("[Step C] Creating flat uncompressed zip: ${targetZip.name}")
                report(zipStage, "Deflater.NO_COMPRESSION • 64 KB buffers", 0f, zipWeight, forceNotify = true)

                ZipPackager.zipDirectoryFlat(
                    sourceDir = hlsRootDir,
                    outputZipFile = targetZip,
                    onProgress = { written, total ->
                        val ratio = (written.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        report(
                            zipStage,
                            "${StorageUtils.formatBytes(written)} / ${StorageUtils.formatBytes(total)}",
                            ratio,
                            zipWeight,
                        )
                    },
                )
                completedWeight += zipWeight
                JobStateBus.appendLog("[Step C] Zip ready (${StorageUtils.formatBytes(targetZip.length())})")
                targetZip
            } else {
                null
            }

            // -----------------------------------------------------------------
            // Step D: Export finished files via MediaStore
            // -----------------------------------------------------------------
            ensureActiveOrCancelled()
            val filesToExport = mutableListOf<Triple<File, String, String>>()
            for (quality in QualityPreset.entries) {
                if (quality in request.mp4Qualities) {
                    val file = stepAOutputs[quality]
                    if (file != null && file.exists()) {
                        filesToExport.add(
                            Triple(file, "${request.sanitizedBaseName}_${quality.label}.mp4", "video/mp4"),
                        )
                    }
                }
            }
            if (zipFile != null && zipFile.exists()) {
                filesToExport.add(Triple(zipFile, zipFile.name, "application/zip"))
            }

            val exportTotalBytes = filesToExport.sumOf { it.first.length() }.coerceAtLeast(1L)
            var exportedBytesSoFar = 0L
            val exportWeight = weights.stepD

            for ((srcFile, targetName, mimeType) in filesToExport) {
                ensureActiveOrCancelled()
                val stage = "Saving to Downloads..."
                JobStateBus.appendLog("[Step D] Exporting $targetName")
                val info = MediaStoreExporter.exportFile(
                    context = this@ConversionForegroundService,
                    sourceFile = srcFile,
                    sanitizedFolderName = request.sanitizedBaseName,
                    targetFileName = targetName,
                    mimeType = mimeType,
                    onBytesCopied = { copied, _ ->
                        val totalRatio = ((exportedBytesSoFar + copied).toFloat() / exportTotalBytes.toFloat())
                            .coerceIn(0f, 1f)
                        report(stage, targetName, totalRatio, exportWeight)
                    },
                )
                exportedBytesSoFar += srcFile.length()
                exportedFiles.add(info)
            }
            completedWeight += exportWeight

            val outputFolder = exportedFiles.firstOrNull()?.relativeFolder
                ?: "Downloads/LocalHLS/${request.sanitizedBaseName}"
            JobStateBus.appendLog("[Done] Exported ${exportedFiles.size} file(s) to $outputFolder")
            JobStateBus.markCompleted(outputFolder, exportedFiles, elapsedMs())
            postTerminalNotification(
                title = "Conversion complete",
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
            // Always clean up temp files in cacheDir/work/<job_id> and release WakeLock.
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
        stepAQualities: List<QualityPreset>,
        hlsQualities: List<QualityPreset>,
    ): StageWeights {
        val stepA = stepAQualities.associateWith { q ->
            if (q == QualityPreset.P720 &&
                FfmpegCommandBuilder.canStreamCopy720p(request.probe, request.forceAlignedKeyframes720p)
            ) {
                6f
            } else {
                q.workWeight
            }
        }
        val stepB = hlsQualities.associateWith { 6f }
        val stepC = if (hlsQualities.isNotEmpty()) 10f else 0f
        val stepD = 8f
        val total = stepA.values.sum() + stepB.values.sum() + stepC + stepD
        return StageWeights(stepA, stepB, stepC, stepD, total)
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

    @Suppress("DEPRECATION")
    private fun extractRequest(intent: Intent): ConversionRequest? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getSerializableExtra(EXTRA_REQUEST, ConversionRequest::class.java)
        } else {
            intent.getSerializableExtra(EXTRA_REQUEST) as? ConversionRequest
        }
    }

    private data class StageWeights(
        val stepA: Map<QualityPreset, Float>,
        val stepB: Map<QualityPreset, Float>,
        val stepC: Float,
        val stepD: Float,
        val total: Float,
    )

    companion object {
        const val ACTION_START = "com.local.hlsstudio.action.START"
        const val ACTION_CANCEL = "com.local.hlsstudio.action.CANCEL"
        const val EXTRA_REQUEST = "extra_conversion_request"

        private const val CHANNEL_ID = "local_hls_conversion"
        private const val NOTIFICATION_ID = 1001
        private const val RESULT_NOTIFICATION_ID = 1002
        private const val WAKE_LOCK_TAG = "LocalHLSStudio::ConversionWakeLock"
        private const val WAKE_LOCK_TIMEOUT_MS = 2L * 60L * 60L * 1000L // 2-hour safety timeout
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

        fun cancel(context: Context) {
            val intent = Intent(context, ConversionForegroundService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }
}
