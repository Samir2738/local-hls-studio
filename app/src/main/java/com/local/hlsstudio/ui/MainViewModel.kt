package com.local.hlsstudio.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.hlsstudio.data.HistoryRepository
import com.local.hlsstudio.data.model.ConversionRequest
import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.ExportHistoryEntry
import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.JobStateBus
import com.local.hlsstudio.data.model.JobStatus
import com.local.hlsstudio.data.model.LiveJobSnapshot
import com.local.hlsstudio.data.model.QualityPreset
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.media.FfmpegCommandBuilder
import com.local.hlsstudio.media.MediaEngineFactory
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
    EXPORTS,
}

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
    val mp4Qualities: Set<QualityPreset> = setOf(
        QualityPreset.P360,
        QualityPreset.P480,
        QualityPreset.P720,
    ),
    val exportHlsZip: Boolean = true,
    val hlsQualities: Set<QualityPreset> = setOf(
        QualityPreset.P360,
        QualityPreset.P480,
        QualityPreset.P720,
    ),
    val encodePreset: EncodePreset = EncodePreset.ULTRAFAST,
    val segmentDuration: SegmentDuration = SegmentDuration.SIX,
    val audioMode: HlsAudioMode = HlsAudioMode.MUXED,
    val zeroPadSegments: Boolean = true,
    val forceAlignedKeyframes720p: Boolean = false,
    val previewZipExpanded: Boolean = false,
    val settingsSheetOpen: Boolean = false,
    val logExpanded: Boolean = false,
    val cancelDialogOpen: Boolean = false,
    val history: List<ExportHistoryEntry> = emptyList(),
    val verifiedExistingFiles: Map<String, Set<String>> = emptyMap(),
    val toastMessage: String? = null,
    val liveJob: LiveJobSnapshot = LiveJobSnapshot(),
) {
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
        get() = probe == null || freeStorageBytes >= probe.recommendedDiskBytes

    val canConvert: Boolean
        get() = !isRunning &&
            !isImporting &&
            probe != null &&
            stagedInputPath != null &&
            stagedJobId != null &&
            (mp4Qualities.isNotEmpty() || (exportHlsZip && hlsQualities.isNotEmpty()))

    val settingsSummaryText: String
        get() = "${encodePreset.displayLabel} • ${segmentDuration.displayLabel} segments • ${audioMode.shortLabel}"
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val probeHelper = VideoProbeHelper(MediaEngineFactory.create())
    private var importJob: Job? = null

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
                _uiState.update { state ->
                    if (justFinished) {
                        state.copy(
                            liveJob = snapshot,
                            stagedJobId = null,
                            stagedInputPath = null,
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

    fun onVideoPicked(uri: Uri) {
        if (_uiState.value.isRunning) {
            showMessage("Wait for the active conversion to finish or cancel it first.")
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
            replaceThumbnail(null)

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
                    importStatusText = "Copying to local workspace...",
                    importError = null,
                )
            }

            try {
                val copiedBytes = StorageUtils.copyUriToFile(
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
                        importStatusText = "Inspecting streams & extracting preview...",
                    )
                }

                val probeResult = probeHelper.probe(destFile.absolutePath).getOrElse { throw it }
                val thumb = ThumbnailHelper.extractThumbnail(destFile.absolutePath)

                val allowedMp4 = _uiState.value.mp4Qualities
                    .filterNot { FfmpegCommandBuilder.isUpscaleBlocked(probeResult, it) }
                    .toSet()
                    .ifEmpty { setOf(QualityPreset.P720) }
                val allowedHls = _uiState.value.hlsQualities
                    .filterNot { FfmpegCommandBuilder.isUpscaleBlocked(probeResult, it) }
                    .toSet()
                    .ifEmpty { setOf(QualityPreset.P720) }

                val freeBytes = withContext(Dispatchers.IO) {
                    StorageUtils.getFreeInternalBytes(appContext.cacheDir)
                }
                val cacheBytes = withContext(Dispatchers.IO) {
                    StorageUtils.getDirectorySizeBytes(StorageUtils.workRootDir(appContext.cacheDir))
                }

                replaceThumbnail(thumb)
                _uiState.update {
                    it.copy(
                        stagedJobId = newJobId,
                        stagedInputPath = destFile.absolutePath,
                        probe = probeResult,
                        isImporting = false,
                        importProgress = 1f,
                        importStatusText = "",
                        importError = null,
                        freeStorageBytes = freeBytes,
                        cacheSizeBytes = cacheBytes,
                        mp4Qualities = allowedMp4,
                        hlsQualities = allowedHls,
                        toastMessage = if (freeBytes < copiedBytes * 3L) {
                            "Low storage warning: less than 3× video size available."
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
                        importError = t.message ?: "Could not import or probe the selected MP4.",
                    )
                }
                refreshStorageStats()
            }
        }
    }

    fun toggleMp4Quality(quality: QualityPreset) {
        val probe = _uiState.value.probe
        if (probe != null && FfmpegCommandBuilder.isUpscaleBlocked(probe, quality)) return
        _uiState.update { state ->
            val updated = if (quality in state.mp4Qualities) {
                state.mp4Qualities - quality
            } else {
                state.mp4Qualities + quality
            }
            state.copy(mp4Qualities = updated)
        }
    }

    fun toggleExportHlsZip(enabled: Boolean) {
        _uiState.update { it.copy(exportHlsZip = enabled) }
    }

    fun toggleHlsQuality(quality: QualityPreset) {
        val probe = _uiState.value.probe
        if (probe != null && FfmpegCommandBuilder.isUpscaleBlocked(probe, quality)) return
        _uiState.update { state ->
            val updated = if (quality in state.hlsQualities) {
                state.hlsQualities - quality
            } else {
                state.hlsQualities + quality
            }
            state.copy(hlsQualities = updated)
        }
    }

    fun selectEncodePreset(preset: EncodePreset) {
        _uiState.update { it.copy(encodePreset = preset) }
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

    fun toggleForceAlignedKeyframes720p(enabled: Boolean) {
        _uiState.update { it.copy(forceAlignedKeyframes720p = enabled) }
    }

    fun togglePreviewZipExpanded() {
        _uiState.update { it.copy(previewZipExpanded = !it.previewZipExpanded) }
    }

    fun setSettingsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(settingsSheetOpen = open) }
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
            showMessage("Please pick an MP4 video first.")
            return
        }
        if (state.mp4Qualities.isEmpty() && !(state.exportHlsZip && state.hlsQualities.isNotEmpty())) {
            showMessage("Select at least one MP4 output or HLS quality.")
            return
        }
        if (state.isRunning) {
            showMessage("A conversion is already running.")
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
            segmentDuration = state.segmentDuration,
            audioMode = state.audioMode,
            zeroPadSegments = state.zeroPadSegments,
            forceAlignedKeyframes720p = state.forceAlignedKeyframes720p,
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
        replaceThumbnail(null)
        _uiState.update {
            it.copy(
                selectedTab = if (openExportsTab) StudioTab.EXPORTS else StudioTab.STUDIO,
                stagedJobId = null,
                stagedInputPath = null,
                sourceDisplayName = null,
                outputIdInput = "",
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
            showMessage("Cancel the active conversion before clearing temp cache.")
            return
        }
        importJob?.cancel()
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                StorageUtils.clearWorkCache(appContext.cacheDir)
            }
            val freeBytes = withContext(Dispatchers.IO) {
                StorageUtils.getFreeInternalBytes(appContext.cacheDir)
            }
            JobStateBus.resetToIdle()
            replaceThumbnail(null)
            _uiState.update {
                it.copy(
                    stagedJobId = null,
                    stagedInputPath = null,
                    probe = null,
                    sourceDisplayName = null,
                    outputIdInput = "",
                    importError = null,
                    isImporting = false,
                    cacheSizeBytes = 0L,
                    freeStorageBytes = freeBytes,
                    toastMessage = if (freed > 0L) {
                        "Cleared ${StorageUtils.formatBytes(freed)} of temp cache."
                    } else {
                        "Temp cache is already clean."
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
                StorageUtils.getDirectorySizeBytes(StorageUtils.workRootDir(appContext.cacheDir))
            }
            _uiState.update { it.copy(freeStorageBytes = free, cacheSizeBytes = cache) }
        }
    }

    private fun replaceThumbnail(newBitmap: Bitmap?) {
        _uiState.update { it.copy(thumbnail = newBitmap) }
    }

    private fun showMessage(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }
}
