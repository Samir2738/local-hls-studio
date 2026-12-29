package com.local.hlsstudio.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.hlsstudio.ads.PreviewRewardedAdManager
import com.local.hlsstudio.ads.RewardedAdGate
import com.local.hlsstudio.ads.RewardedAdManager
import com.local.hlsstudio.data.HistoryRepository
import com.local.hlsstudio.data.model.ConversionRequest
import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.EncoderEngine
import com.local.hlsstudio.data.model.ExportHistoryEntry
import com.local.hlsstudio.data.model.ExportedFileInfo
import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.JobKind
import com.local.hlsstudio.data.model.JobStateBus
import com.local.hlsstudio.data.model.JobStatus
import com.local.hlsstudio.data.model.LiveJobSnapshot
import com.local.hlsstudio.data.model.MergeClipInput
import com.local.hlsstudio.data.model.MergeCompatibility
import com.local.hlsstudio.data.model.MergeRequest
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.data.model.VideoQuality
import com.local.hlsstudio.media.FfmpegCommandBuilder
import com.local.hlsstudio.media.HlsPreviewHelper
import com.local.hlsstudio.media.MediaEngineFactory
import com.local.hlsstudio.media.OutputSizeEstimate
import com.local.hlsstudio.media.OutputSizeEstimator
import com.local.hlsstudio.media.OutputSizeRange
import com.local.hlsstudio.media.StorageUtils
import com.local.hlsstudio.media.ThumbnailHelper
import com.local.hlsstudio.media.VideoProbeHelper
import com.local.hlsstudio.service.ConversionForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class StudioTab {
    STUDIO,
    MERGE,
    EXPORTS,
}

data class UiMergeClip(
    val id: String,
    val filePath: String,
    val displayName: String,
    val probe: VideoProbeResult,
    val thumbnail: Bitmap?,
)

data class StudioUiState(
    val selectedTab: StudioTab = StudioTab.STUDIO,
    val isDarkTheme: Boolean = true,
    val stagedJobId: String? = null,
    val stagedInputPath: String? = null,
    val sourceUriString: String? = null,
    val sourceDisplayName: String? = null,
    val outputIdInput: String = "",
    val thumbnail: Bitmap? = null,
    val probe: VideoProbeResult? = null,
    val isImporting: Boolean = false,
    val importProgress: Float = 0f,
    val importStatusText: String = "",
    val importError: String? = null,
    val freeStorageBytes: Long = 0L,
    val cacheSizeBytes: Long = 0L,
    val mp4Qualities: Set<VideoQuality> = setOf(
        VideoQuality.SD_360,
        VideoQuality.SD_480,
    ),
    val exportHlsZip: Boolean = true,
    val hlsQualities: Set<VideoQuality> = setOf(
        VideoQuality.SD_360,
        VideoQuality.SD_480,
    ),
    val encodePreset: EncodePreset = EncodePreset.ULTRAFAST,
    val encoderEngine: EncoderEngine = EncoderEngine.SOFTWARE,
    val segmentDuration: SegmentDuration = SegmentDuration.SIX,
    val audioMode: HlsAudioMode = HlsAudioMode.MUXED,
    val zeroPadSegments: Boolean = true,
    val forceAlignedKeyframesOnSource: Boolean = false,
    val previewZipExpanded: Boolean = false,
    val settingsSheetOpen: Boolean = false,
    val aboutSheetOpen: Boolean = false,
    val notificationRationaleShown: Boolean = false,
    val notificationRationaleDialogOpen: Boolean = false,
    val hdUnlockCredits: Int = 0,
    val rewardedUnlockDialogOpen: Boolean = false,
    val pendingUnlockQuality: VideoQuality? = null,
    val pendingUnlockForHls: Boolean = false,
    val previewFile: ExportedFileInfo? = null,
    // Merge state
    val mergeJobId: String? = null,
    val mergeClips: List<UiMergeClip> = emptyList(),
    val mergeOutputIdInput: String = "merged-video",
    val isAddingMergeClips: Boolean = false,
    val mergeImportStatusText: String = "",
    val mergeError: String? = null,
    val logExpanded: Boolean = false,
    val cancelDialogOpen: Boolean = false,
    val history: List<ExportHistoryEntry> = emptyList(),
    val verifiedExistingFiles: Map<String, Set<String>> = emptyMap(),
    val toastMessage: String? = null,
    val liveJob: LiveJobSnapshot = LiveJobSnapshot(),
) {
    val availableQualities: List<VideoQuality>
        get() = probe?.let { VideoQuality.availableFor(it.detectedTier) }
            ?: listOf(VideoQuality.SD_360, VideoQuality.SD_480, VideoQuality.HD_720)

    val selectedStepAQualities: Set<VideoQuality>
        get() = if (exportHlsZip) mp4Qualities + hlsQualities else mp4Qualities

    val isHdUnlockedForNextConversion: Boolean
        get() = hdUnlockCredits > 0

    val hasAnyLockedHdQualityAvailable: Boolean
        get() = probe != null && availableQualities.any { RewardedAdGate.requiresHdUnlock(it) }

    val selectedUsesHdPlus: Boolean
        get() = RewardedAdGate.usesHdPlusQuality(mp4Qualities, exportHlsZip, hlsQualities)

    val outputSizeEstimate: OutputSizeEstimate?
        get() {
            val p = probe ?: return null
            return OutputSizeEstimator.estimateJob(
                probe = p,
                availableQualities = availableQualities,
                mp4Qualities = mp4Qualities,
                exportHlsZip = exportHlsZip,
                hlsQualities = hlsQualities,
                encodePreset = encodePreset,
                encoderEngine = encoderEngine,
                audioMode = audioMode,
                forceAlignedKeyframesOnSource = forceAlignedKeyframesOnSource,
            )
        }

    val mergeCompatibility: MergeCompatibility?
        get() = if (mergeClips.isEmpty()) {
            null
        } else {
            FfmpegCommandBuilder.analyzeMergeCompatibility(
                mergeClips.map { MergeClipInput(it.id, it.filePath, it.displayName, it.probe) },
            )
        }

    val mergeEstimatedSize: OutputSizeRange?
        get() = mergeCompatibility?.let {
            OutputSizeEstimator.estimateMergedSize(it, encodePreset, encoderEngine)
        }

    val effectiveMergeOutputId: String
        get() = StorageUtils.sanitizeOutputId(mergeOutputIdInput.ifBlank { "merged-video" })

    val canMerge: Boolean
        get() = !isRunning && !isAddingMergeClips && mergeClips.size >= 2

    val recommendedDiskBytes: Long
        get() {
            val p = probe ?: return 0L
            return FfmpegCommandBuilder.computeRequiredStorageBytes(
                probe = p,
                selectedStepAQualities = selectedStepAQualities,
                forceAlignedKeyframesOnSource = forceAlignedKeyframesOnSource,
            )
        }

    val hasHighResReencodeSelected: Boolean
        get() {
            val p = probe ?: return false
            return selectedStepAQualities.any { q ->
                q.isHighResolution && !FfmpegCommandBuilder.canStreamCopyTier(p, q, forceAlignedKeyframesOnSource)
            }
        }

    val effectiveOutputId: String
        get() = StorageUtils.sanitizeOutputId(outputIdInput.ifBlank { sourceDisplayName ?: "video" })

    val isRunning: Boolean
        get() = liveJob.status == JobStatus.RUNNING

    val showProgressOverlay: Boolean
        get() = liveJob.status == JobStatus.RUNNING ||
            liveJob.status == JobStatus.COMPLETED ||
            liveJob.status == JobStatus.CANCELLED ||
            liveJob.status == JobStatus.FAILED

    val hasEnoughRecommendedSpace: Boolean
        get() = probe == null || freeStorageBytes >= recommendedDiskBytes

    val canConvert: Boolean
        get() = !isRunning &&
            !isImporting &&
            probe != null &&
            stagedInputPath != null &&
            stagedJobId != null &&
            (mp4Qualities.isNotEmpty() || (exportHlsZip && hlsQualities.isNotEmpty()))

    val settingsSummaryText: String
        get() = if (encoderEngine == EncoderEngine.HARDWARE) {
            "Hardware accelerated • ${segmentDuration.displayLabel} clips • ${audioMode.shortLabel}"
        } else {
            "${encodePreset.displayLabel} speed • ${segmentDuration.displayLabel} clips • ${audioMode.shortLabel}"
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val probeHelper = VideoProbeHelper(MediaEngineFactory.create())
    val rewardedAdManager: RewardedAdManager = PreviewRewardedAdManager()
    private var importJob: Job? = null
    private var mergeImportJob: Job? = null

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        refreshStorageStats()

        viewModelScope.launch {
            HistoryRepository.darkThemeFlow(appContext).collect { isDark ->
                _uiState.update { it.copy(isDarkTheme = isDark) }
            }
        }

        viewModelScope.launch {
            HistoryRepository.notificationRationaleShownFlow(appContext).collect { shown ->
                _uiState.update { it.copy(notificationRationaleShown = shown) }
            }
        }

        viewModelScope.launch {
            HistoryRepository.hdUnlockCreditsFlow(appContext).collect { credits ->
                _uiState.update { it.copy(hdUnlockCredits = credits) }
            }
        }

        viewModelScope.launch {
            HistoryRepository.historyFlow(appContext).collect { entries ->
                _uiState.update { it.copy(history = entries) }
                val verified = HistoryRepository.filterExistingEntries(appContext, entries)
                _uiState.update { it.copy(verifiedExistingFiles = verified) }
            }
        }

        viewModelScope.launch {
            var previousStatus = JobStatus.IDLE
            JobStateBus.snapshot.collect { snapshot ->
                val justFinished = previousStatus == JobStatus.RUNNING &&
                    (snapshot.status == JobStatus.COMPLETED ||
                        snapshot.status == JobStatus.CANCELLED ||
                        snapshot.status == JobStatus.FAILED)

                previousStatus = snapshot.status

                if (justFinished && snapshot.jobKind == JobKind.MERGE && snapshot.status == JobStatus.COMPLETED && snapshot.mergedStagedPath != null && snapshot.mergedJobId != null) {
                    loadMergedVideoIntoStudio(
                        stagedJobId = snapshot.mergedJobId,
                        stagedPath = snapshot.mergedStagedPath,
                        displayName = snapshot.mergedDisplayName ?: "merged.mp4",
                    )
                    return@collect
                }

                _uiState.update { state ->
                    if (justFinished && snapshot.jobKind == JobKind.CONVERT) {
                        state.copy(
                            liveJob = snapshot,
                            stagedJobId = null,
                            stagedInputPath = null,
                            cancelDialogOpen = false,
                        )
                    } else if (justFinished && snapshot.jobKind == JobKind.MERGE) {
                        state.copy(
                            liveJob = snapshot,
                            mergeJobId = null,
                            mergeClips = emptyList(),
                            cancelDialogOpen = false,
                        )
                    } else {
                        state.copy(liveJob = snapshot)
                    }
                }
                if (justFinished) {
                    refreshStorageStats()
                }
            }
        }
    }

    private fun loadMergedVideoIntoStudio(
        stagedJobId: String,
        stagedPath: String,
        displayName: String,
    ) {
        viewModelScope.launch {
            val probeResult = probeHelper.probe(stagedPath).getOrNull()
            val thumb = ThumbnailHelper.extractThumbnail(stagedPath)
            JobStateBus.resetToIdle()

            if (probeResult == null) {
                showMessage("Merged video saved, but preview metadata could not be read.")
                return@launch
            }
            val selection = pickInitialQualities(probeResult.detectedTier, _uiState.value.hdUnlockCredits > 0)
            _uiState.update {
                it.copy(
                    selectedTab = StudioTab.STUDIO,
                    mergeJobId = null,
                    mergeClips = emptyList(),
                    stagedJobId = stagedJobId,
                    stagedInputPath = stagedPath,
                    sourceDisplayName = displayName,
                    outputIdInput = StorageUtils.sanitizeBaseName(displayName),
                    probe = probeResult,
                    thumbnail = thumb,
                    mp4Qualities = selection,
                    hlsQualities = selection,
                    liveJob = LiveJobSnapshot(),
                    toastMessage = "Merged video ready in Studio — pick your qualities to convert!",
                )
            }
            refreshStorageStats()
        }
    }

    private fun pickInitialQualities(detectedTier: VideoQuality, hdUnlocked: Boolean): Set<VideoQuality> {
        val defaults = VideoQuality.defaultSelectionFor(detectedTier)
        return if (hdUnlocked) {
            defaults
        } else {
            val freeOnly = defaults.filter { !RewardedAdGate.requiresHdUnlock(it) }.toSet()
            freeOnly.ifEmpty { VideoQuality.availableFor(detectedTier).take(1).toSet() }
        }
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == StudioTab.EXPORTS) {
            refreshHistoryVerification()
            refreshStorageStats()
        }
    }

    fun toggleDarkTheme() {
        val next = !_uiState.value.isDarkTheme
        _uiState.update { it.copy(isDarkTheme = next) }
        viewModelScope.launch {
            HistoryRepository.setDarkTheme(appContext, next)
        }
    }

    fun onOutputIdChanged(value: String) {
        _uiState.update { it.copy(outputIdInput = value.take(64)) }
    }

    fun clearOutputId() {
        _uiState.update { it.copy(outputIdInput = "") }
    }

    fun onMergeOutputIdChanged(value: String) {
        _uiState.update { it.copy(mergeOutputIdInput = value.take(64)) }
    }

    fun requestPreview(file: ExportedFileInfo) {
        _uiState.update { it.copy(previewFile = file) }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(previewFile = null) }
    }

    fun openRewardedUnlockDialog(pendingQuality: VideoQuality? = null, forHls: Boolean = false) {
        _uiState.update {
            it.copy(
                rewardedUnlockDialogOpen = true,
                pendingUnlockQuality = pendingQuality,
                pendingUnlockForHls = forHls,
            )
        }
    }

    fun dismissRewardedUnlockDialog() {
        _uiState.update {
            it.copy(
                rewardedUnlockDialogOpen = false,
                pendingUnlockQuality = null,
            )
        }
    }

    fun completeRewardedAdUnlock() {
        val pendingQ = _uiState.value.pendingUnlockQuality
        val forHls = _uiState.value.pendingUnlockForHls
        viewModelScope.launch {
            HistoryRepository.grantHdUnlockCredit(appContext)
            _uiState.update { state ->
                val updatedMp4 = if (pendingQ != null && !forHls) state.mp4Qualities + pendingQ else state.mp4Qualities
                val updatedHls = if (pendingQ != null && forHls) state.hlsQualities + pendingQ else state.hlsQualities
                state.copy(
                    rewardedUnlockDialogOpen = false,
                    pendingUnlockQuality = null,
                    mp4Qualities = updatedMp4,
                    hlsQualities = updatedHls,
                    toastMessage = "HD+ qualities (720p–4K) unlocked for your next conversion!",
                )
            }
        }
    }

    fun onVideoPicked(uri: Uri) {
        if (_uiState.value.isRunning) {
            showMessage("Wait for the active job to finish or cancel it first.")
            return
        }

        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }

        importJob?.cancel()
        importJob = viewModelScope.launch {
            val previousJobId = _uiState.value.stagedJobId
            if (previousJobId != null) {
                withContext(Dispatchers.IO) {
                    StorageUtils.deleteJobWorkDir(appContext.cacheDir, previousJobId)
                }
            }
            JobStateBus.resetToIdle()
            _uiState.update { it.copy(thumbnail = null) }

            val newJobId = UUID.randomUUID().toString().take(12)
            val displayName = withContext(Dispatchers.IO) {
                StorageUtils.getDisplayName(appContext, uri)
            }
            val expectedSize = withContext(Dispatchers.IO) {
                StorageUtils.getContentSizeBytes(appContext, uri)
            }
            val defaultOutputId = StorageUtils.sanitizeBaseName(displayName)
            val destFile = File(StorageUtils.jobWorkDir(appContext.cacheDir, newJobId), "input.mp4")

            _uiState.update {
                it.copy(
                    stagedJobId = null,
                    stagedInputPath = null,
                    sourceUriString = uri.toString(),
                    sourceDisplayName = displayName,
                    outputIdInput = defaultOutputId,
                    probe = null,
                    isImporting = true,
                    importProgress = 0f,
                    importStatusText = "Preparing your video...",
                    importError = null,
                )
            }

            try {
                StorageUtils.copyUriToFile(
                    context = appContext,
                    uri = uri,
                    destFile = destFile,
                    expectedBytes = expectedSize,
                    onProgress = { copied, total ->
                        val ratio = if (total > 0L) (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        _uiState.update { state ->
                            state.copy(
                                importProgress = ratio,
                                importStatusText = if (total > 0L) {
                                    "Copying ${StorageUtils.formatBytes(copied)} / ${StorageUtils.formatBytes(total)}"
                                } else {
                                    "Copying ${StorageUtils.formatBytes(copied)}..."
                                },
                            )
                        }
                    },
                )

                _uiState.update {
                    it.copy(
                        importProgress = 1f,
                        importStatusText = "Reading video details & preview...",
                    )
                }

                val probeResult = probeHelper.probe(destFile.absolutePath).getOrElse { throw it }
                val thumb = ThumbnailHelper.extractThumbnail(destFile.absolutePath)

                val defaultSet = pickInitialQualities(probeResult.detectedTier, _uiState.value.hdUnlockCredits > 0)
                val recommendedBytes = FfmpegCommandBuilder.computeRequiredStorageBytes(
                    probe = probeResult,
                    selectedStepAQualities = defaultSet,
                    forceAlignedKeyframesOnSource = _uiState.value.forceAlignedKeyframesOnSource,
                )

                val freeBytes = withContext(Dispatchers.IO) {
                    StorageUtils.getFreeInternalBytes(appContext.cacheDir)
                }
                val cacheBytes = withContext(Dispatchers.IO) {
                    StorageUtils.getDirectorySizeBytes(StorageUtils.workRootDir(appContext.cacheDir))
                }

                _uiState.update {
                    it.copy(
                        stagedJobId = newJobId,
                        stagedInputPath = destFile.absolutePath,
                        probe = probeResult,
                        thumbnail = thumb,
                        isImporting = false,
                        importProgress = 1f,
                        importStatusText = "",
                        importError = null,
                        freeStorageBytes = freeBytes,
                        cacheSizeBytes = cacheBytes,
                        mp4Qualities = defaultSet,
                        hlsQualities = defaultSet,
                        toastMessage = if (freeBytes < recommendedBytes) {
                            "Low storage warning: less than recommended free space available."
                        } else {
                            null
                        },
                    )
                }
            } catch (_: CancellationException) {
                withContext(Dispatchers.IO) {
                    StorageUtils.deleteJobWorkDir(appContext.cacheDir, newJobId)
                }
                _uiState.update { it.copy(isImporting = false, importStatusText = "") }
                refreshStorageStats()
            } catch (t: Throwable) {
                withContext(Dispatchers.IO) {
                    StorageUtils.deleteJobWorkDir(appContext.cacheDir, newJobId)
                }
                _uiState.update {
                    it.copy(
                        isImporting = false,
                        importStatusText = "",
                        importError = t.message ?: "Could not open the selected video.",
                    )
                }
                refreshStorageStats()
            }
        }
    }

    fun onAddMergeClips(uris: List<Uri>) {
        if (uris.isEmpty() || _uiState.value.isRunning) return

        mergeImportJob?.cancel()
        mergeImportJob = viewModelScope.launch {
            val activeMergeJobId = _uiState.value.mergeJobId ?: ("merge_" + UUID.randomUUID().toString().take(8))
            _uiState.update {
                it.copy(
                    mergeJobId = activeMergeJobId,
                    isAddingMergeClips = true,
                    mergeError = null,
                    mergeImportStatusText = "Adding ${uris.size} clip(s)...",
                )
            }

            try {
                val added = mutableListOf<UiMergeClip>()
                for ((idx, uri) in uris.withIndex()) {
                    val displayName = withContext(Dispatchers.IO) {
                        StorageUtils.getDisplayName(appContext, uri)
                    }
                    val expected = withContext(Dispatchers.IO) {
                        StorageUtils.getContentSizeBytes(appContext, uri)
                    }
                    val clipId = UUID.randomUUID().toString().take(8)
                    val destFile = File(StorageUtils.jobWorkDir(appContext.cacheDir, activeMergeJobId), "clip_$clipId.mp4")

                    _uiState.update {
                        it.copy(mergeImportStatusText = "Loading clip ${idx + 1} of ${uris.size}: $displayName")
                    }

                    StorageUtils.copyUriToFile(appContext, uri, destFile, expected)
                    val probeResult = probeHelper.probe(destFile.absolutePath).getOrElse {
                        destFile.delete()
                        throw it
                    }
                    val thumb = ThumbnailHelper.extractThumbnail(destFile.absolutePath)
                    added.add(UiMergeClip(clipId, destFile.absolutePath, displayName, probeResult, thumb))
                }

                _uiState.update { state ->
                    val mergedList = state.mergeClips + added
                    val defaultName = if (state.mergeClips.isEmpty() && added.isNotEmpty()) {
                        StorageUtils.sanitizeBaseName(added.first().displayName) + "-merged"
                    } else {
                        state.mergeOutputIdInput
                    }
                    state.copy(
                        mergeClips = mergedList,
                        mergeOutputIdInput = defaultName.take(64),
                        isAddingMergeClips = false,
                        mergeImportStatusText = "",
                    )
                }
                refreshStorageStats()
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isAddingMergeClips = false, mergeImportStatusText = "") }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isAddingMergeClips = false,
                        mergeImportStatusText = "",
                        mergeError = t.message ?: "Could not load one of the selected videos.",
                    )
                }
            }
        }
    }

    fun moveMergeClip(index: Int, delta: Int) {
        _uiState.update { state ->
            val target = index + delta
            if (index !in state.mergeClips.indices || target !in state.mergeClips.indices) return@update state
            val list = state.mergeClips.toMutableList()
            val item = list.removeAt(index)
            list.add(target, item)
            state.copy(mergeClips = list)
        }
    }

    fun removeMergeClip(id: String) {
        val removed = _uiState.value.mergeClips.firstOrNull { it.id == id }
        if (removed != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { File(removed.filePath).delete() }
                refreshStorageStats()
            }
        }
        _uiState.update { state ->
            state.copy(mergeClips = state.mergeClips.filterNot { it.id == id })
        }
    }

    fun clearMergeClips() {
        val jobId = _uiState.value.mergeJobId
        if (jobId != null) {
            viewModelScope.launch(Dispatchers.IO) {
                StorageUtils.deleteJobWorkDir(appContext.cacheDir, jobId)
                refreshStorageStats()
            }
        }
        _uiState.update {
            it.copy(
                mergeJobId = null,
                mergeClips = emptyList(),
                mergeError = null,
                mergeOutputIdInput = "merged-video",
            )
        }
    }

    fun startMerge(sendToStudioAfterMerge: Boolean) {
        val state = _uiState.value
        val mergeJobId = state.mergeJobId ?: return
        val compat = state.mergeCompatibility ?: return
        if (state.mergeClips.size < 2) {
            showMessage("Add at least 2 videos to merge.")
            return
        }
        if (state.isRunning) {
            showMessage("Wait for the active job to finish first.")
            return
        }
        val req = MergeRequest(
            jobId = mergeJobId,
            outputId = state.effectiveMergeOutputId,
            clips = state.mergeClips.map { MergeClipInput(it.id, it.filePath, it.displayName, it.probe) },
            compatibility = compat,
            encodePreset = state.encodePreset,
            encoderEngine = state.encoderEngine,
            sendToStudioAfterMerge = sendToStudioAfterMerge,
        )
        _uiState.update { it.copy(selectedTab = StudioTab.STUDIO, logExpanded = false) }
        ConversionForegroundService.startMerge(appContext, req)
    }

    fun toggleMp4Quality(quality: VideoQuality) {
        val probe = _uiState.value.probe
        if (probe != null && FfmpegCommandBuilder.isUpscaleBlocked(probe, quality)) return
        val state = _uiState.value
        val selecting = quality !in state.mp4Qualities
        if (selecting && RewardedAdGate.requiresHdUnlock(quality) && !state.isHdUnlockedForNextConversion) {
            openRewardedUnlockDialog(pendingQuality = quality, forHls = false)
            return
        }
        _uiState.update { s ->
            val updated = if (quality in s.mp4Qualities) s.mp4Qualities - quality else s.mp4Qualities + quality
            s.copy(mp4Qualities = updated)
        }
    }

    fun toggleExportHlsZip(enabled: Boolean) {
        _uiState.update { it.copy(exportHlsZip = enabled) }
    }

    fun toggleHlsQuality(quality: VideoQuality) {
        val probe = _uiState.value.probe
        if (probe != null && FfmpegCommandBuilder.isUpscaleBlocked(probe, quality)) return
        val state = _uiState.value
        val selecting = quality !in state.hlsQualities
        if (selecting && RewardedAdGate.requiresHdUnlock(quality) && !state.isHdUnlockedForNextConversion) {
            openRewardedUnlockDialog(pendingQuality = quality, forHls = true)
            return
        }
        _uiState.update { s ->
            val updated = if (quality in s.hlsQualities) s.hlsQualities - quality else s.hlsQualities + quality
            s.copy(hlsQualities = updated)
        }
    }

    fun selectAllHlsQualities() {
        val state = _uiState.value
        if (!state.isHdUnlockedForNextConversion && state.availableQualities.any { RewardedAdGate.requiresHdUnlock(it) }) {
            openRewardedUnlockDialog()
            return
        }
        _uiState.update { it.copy(hlsQualities = state.availableQualities.toSet()) }
    }

    fun selectMobileLadderHls() {
        val state = _uiState.value
        val mobile = state.availableQualities
            .filter { it.rank <= VideoQuality.FHD_1080.rank }
            .toSet()
        if (!state.isHdUnlockedForNextConversion && mobile.any { RewardedAdGate.requiresHdUnlock(it) }) {
            openRewardedUnlockDialog()
            return
        }
        if (mobile.isNotEmpty()) {
            _uiState.update { it.copy(hlsQualities = mobile) }
        }
    }

    fun selectEncodePreset(preset: EncodePreset) {
        _uiState.update { it.copy(encodePreset = preset) }
    }

    fun selectEncoderEngine(engine: EncoderEngine) {
        _uiState.update { it.copy(encoderEngine = engine) }
    }

    fun selectSegmentDuration(duration: SegmentDuration) {
        _uiState.update { it.copy(segmentDuration = duration) }
    }

    fun selectAudioMode(mode: HlsAudioMode) {
        _uiState.update { it.copy(audioMode = mode) }
    }

    fun toggleZeroPadSegments(enabled: Boolean) {
        _uiState.update { it.copy(zeroPadSegments = enabled) }
    }

    fun toggleForceAlignedKeyframesOnSource(enabled: Boolean) {
        _uiState.update { it.copy(forceAlignedKeyframesOnSource = enabled) }
    }

    fun togglePreviewZipExpanded() {
        _uiState.update { it.copy(previewZipExpanded = !it.previewZipExpanded) }
    }

    fun setSettingsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(settingsSheetOpen = open) }
    }

    fun setAboutSheetOpen(open: Boolean) {
        _uiState.update { it.copy(aboutSheetOpen = open) }
    }

    fun setNotificationRationaleDialogOpen(open: Boolean) {
        _uiState.update { it.copy(notificationRationaleDialogOpen = open) }
    }

    fun markNotificationRationaleShown() {
        _uiState.update { it.copy(notificationRationaleShown = true, notificationRationaleDialogOpen = false) }
        viewModelScope.launch {
            HistoryRepository.markNotificationRationaleShown(appContext)
        }
    }

    fun toggleLogExpanded() {
        _uiState.update { it.copy(logExpanded = !it.logExpanded) }
    }

    fun setCancelDialogOpen(open: Boolean) {
        _uiState.update { it.copy(cancelDialogOpen = open) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun startConversion() {
        val state = _uiState.value
        val jobId = state.stagedJobId
        val inputPath = state.stagedInputPath
        val probe = state.probe
        val displayName = state.sourceDisplayName ?: "video.mp4"
        val outputId = state.effectiveOutputId

        if (jobId == null || inputPath == null || probe == null) {
            showMessage("Please choose a video first.")
            return
        }
        if (state.mp4Qualities.isEmpty() && !(state.exportHlsZip && state.hlsQualities.isNotEmpty())) {
            showMessage("Select at least one MP4 quality or streaming package.")
            return
        }
        if (state.selectedUsesHdPlus && !state.isHdUnlockedForNextConversion) {
            openRewardedUnlockDialog()
            return
        }
        if (state.isRunning) {
            showMessage("A job is already running.")
            return
        }

        val request = ConversionRequest(
            jobId = jobId,
            inputFilePath = inputPath,
            sourceDisplayName = displayName,
            outputId = outputId,
            probe = probe,
            mp4Qualities = state.mp4Qualities,
            exportHlsZip = state.exportHlsZip,
            hlsQualities = state.hlsQualities,
            encodePreset = state.encodePreset,
            encoderEngine = state.encoderEngine,
            segmentDuration = state.segmentDuration,
            audioMode = state.audioMode,
            zeroPadSegments = state.zeroPadSegments,
            forceAlignedKeyframesOnSource = state.forceAlignedKeyframesOnSource,
            consumesHdUnlockCredit = state.selectedUsesHdPlus,
        )

        _uiState.update { it.copy(selectedTab = StudioTab.STUDIO, logExpanded = false) }
        ConversionForegroundService.start(appContext, request)
    }

    fun confirmCancelConversion() {
        _uiState.update { it.copy(cancelDialogOpen = false) }
        ConversionForegroundService.cancel(appContext)
    }

    fun resetToNewVideo(openExportsTab: Boolean = false) {
        JobStateBus.resetToIdle()
        _uiState.update {
            it.copy(
                selectedTab = if (openExportsTab) StudioTab.EXPORTS else StudioTab.STUDIO,
                stagedJobId = null,
                stagedInputPath = null,
                sourceDisplayName = null,
                outputIdInput = "",
                thumbnail = null,
                probe = null,
                importError = null,
                logExpanded = false,
                previewZipExpanded = false,
            )
        }
        if (openExportsTab) {
            refreshHistoryVerification()
        }
        refreshStorageStats()
    }

    fun clearTempCache() {
        if (_uiState.value.isRunning) {
            showMessage("Cancel the active job before clearing temporary files.")
            return
        }
        importJob?.cancel()
        mergeImportJob?.cancel()
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                val workFreed = StorageUtils.clearWorkCache(appContext.cacheDir)
                val previewFreed = StorageUtils.getDirectorySizeBytes(HlsPreviewHelper.previewRootDir(appContext.cacheDir))
                HlsPreviewHelper.clearAllPreviewCache(appContext.cacheDir)
                workFreed + previewFreed
            }
            val freeBytes = withContext(Dispatchers.IO) {
                StorageUtils.getFreeInternalBytes(appContext.cacheDir)
            }
            JobStateBus.resetToIdle()
            _uiState.update {
                it.copy(
                    stagedJobId = null,
                    stagedInputPath = null,
                    thumbnail = null,
                    probe = null,
                    sourceDisplayName = null,
                    outputIdInput = "",
                    importError = null,
                    isImporting = false,
                    mergeJobId = null,
                    mergeClips = emptyList(),
                    isAddingMergeClips = false,
                    cacheSizeBytes = 0L,
                    freeStorageBytes = freeBytes,
                    toastMessage = if (freed > 0L) {
                        "Cleared ${StorageUtils.formatBytes(freed)} of temporary files."
                    } else {
                        "Temporary files are already clean."
                    },
                )
            }
        }
    }

    fun removeHistoryEntryOnly(entry: ExportHistoryEntry) {
        viewModelScope.launch {
            HistoryRepository.removeEntry(appContext, entry.id)
            showMessage("Removed ${entry.outputId} from history.")
        }
    }

    fun deleteHistoryFilesAndEntry(entry: ExportHistoryEntry) {
        viewModelScope.launch {
            val deleted = HistoryRepository.deleteFilesAndEntry(appContext, entry)
            showMessage("Deleted $deleted file(s) and removed ${entry.outputId}.")
            refreshStorageStats()
        }
    }

    fun refreshHistoryVerification() {
        viewModelScope.launch {
            val entries = _uiState.value.history
            val verified = HistoryRepository.filterExistingEntries(appContext, entries)
            _uiState.update { it.copy(verifiedExistingFiles = verified) }
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val free = withContext(Dispatchers.IO) {
                StorageUtils.getFreeInternalBytes(appContext.cacheDir)
            }
            val cache = withContext(Dispatchers.IO) {
                StorageUtils.getDirectorySizeBytes(StorageUtils.workRootDir(appContext.cacheDir)) +
                    StorageUtils.getDirectorySizeBytes(HlsPreviewHelper.previewRootDir(appContext.cacheDir))
            }
            _uiState.update { it.copy(freeStorageBytes = free, cacheSizeBytes = cache) }
        }
    }

    private fun showMessage(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }
}
