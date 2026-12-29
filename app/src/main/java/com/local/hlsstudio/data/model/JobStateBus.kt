package com.local.hlsstudio.data.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-local state bridge between ConversionForegroundService and MainViewModel.
 * Caps log lines at 500 to keep memory bounded on 4 GB RAM devices.
 */
object JobStateBus {
    private const val MAX_LOG_LINES = 500

    private val lock = Any()
    private val ringBuffer = ArrayDeque<String>(MAX_LOG_LINES)

    private val _snapshot = MutableStateFlow(LiveJobSnapshot())
    val snapshot: StateFlow<LiveJobSnapshot> = _snapshot.asStateFlow()

    fun beginJob(
        jobId: String,
        outputId: String,
        initialStage: String,
        jobKind: JobKind = JobKind.CONVERT,
    ) {
        synchronized(lock) {
            ringBuffer.clear()
        }
        _snapshot.value = LiveJobSnapshot(
            jobKind = jobKind,
            status = JobStatus.RUNNING,
            jobId = jobId,
            outputId = outputId,
            activeStage = PipelineStage.INSPECTING,
            completedStages = emptySet(),
            stageSubLabels = mapOf(
                PipelineStage.INSPECTING to if (jobKind == JobKind.MERGE) {
                    "Checking clips & compatibility..."
                } else {
                    "Checking video & available storage..."
                },
            ),
            stageLabel = initialStage,
            overallProgress = 0f,
            stepProgress = 0f,
            logLines = emptyList(),
        )
    }

    fun markStageCompleted(stage: PipelineStage, summary: String? = null) {
        _snapshot.update { current ->
            val updatedSub = if (summary != null) {
                current.stageSubLabels + (stage to summary)
            } else {
                current.stageSubLabels
            }
            current.copy(
                completedStages = current.completedStages + stage,
                stageSubLabels = updatedSub,
            )
        }
    }

    fun updateProgress(
        activeStage: PipelineStage,
        stageLabel: String,
        detailLabel: String = "",
        stepProgress: Float,
        overallProgress: Float,
        speedLabel: String? = null,
        etaMs: Long? = null,
        elapsedMs: Long = 0L,
    ) {
        _snapshot.update { current ->
            val stageDetail = buildString {
                if (detailLabel.isNotBlank()) append(detailLabel)
                if (!speedLabel.isNullOrBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(speedLabel).append(" speed")
                }
            }
            val updatedSubs = if (stageDetail.isNotEmpty()) {
                current.stageSubLabels + (activeStage to stageDetail)
            } else {
                current.stageSubLabels
            }
            current.copy(
                activeStage = activeStage,
                stageLabel = stageLabel,
                detailLabel = detailLabel,
                stageSubLabels = updatedSubs,
                stepProgress = stepProgress.coerceIn(0f, 1f),
                overallProgress = overallProgress.coerceIn(0f, 1f),
                speedLabel = speedLabel,
                etaMs = etaMs,
                elapsedMs = elapsedMs,
            )
        }
    }

    fun appendLog(rawLine: String) {
        val cleaned = rawLine.trimEnd()
        if (cleaned.isEmpty()) return
        val copy = synchronized(lock) {
            if (ringBuffer.size >= MAX_LOG_LINES) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(cleaned)
            ringBuffer.toList()
        }
        _snapshot.update { it.copy(logLines = copy) }
    }

    fun markCompleted(
        outputFolderLabel: String,
        exportedFiles: List<ExportedFileInfo>,
        elapsedMs: Long,
        mergedStagedPath: String? = null,
        mergedDisplayName: String? = null,
        mergedJobId: String? = null,
    ) {
        _snapshot.update { current ->
            current.copy(
                status = JobStatus.COMPLETED,
                activeStage = PipelineStage.PACKAGING_EXPORTING,
                completedStages = PipelineStage.entries.toSet(),
                stageLabel = "Completed",
                detailLabel = if (mergedStagedPath != null) {
                    "Merged video ready in Studio."
                } else {
                    "Saved ${exportedFiles.size} file(s) to $outputFolderLabel"
                },
                stepProgress = 1f,
                overallProgress = 1f,
                speedLabel = null,
                etaMs = 0L,
                errorMessage = null,
                outputFolderLabel = outputFolderLabel,
                exportedFiles = exportedFiles,
                elapsedMs = elapsedMs,
                mergedStagedPath = mergedStagedPath,
                mergedDisplayName = mergedDisplayName,
                mergedJobId = mergedJobId,
            )
        }
    }

    fun markCancelled(elapsedMs: Long) {
        _snapshot.update { current ->
            current.copy(
                status = JobStatus.CANCELLED,
                stageLabel = "Cancelled",
                detailLabel = "Temporary files cleaned up.",
                speedLabel = null,
                etaMs = null,
                errorMessage = null,
                elapsedMs = elapsedMs,
            )
        }
    }

    fun markFailed(message: String, elapsedMs: Long) {
        _snapshot.update { current ->
            current.copy(
                status = JobStatus.FAILED,
                stageLabel = "Failed",
                detailLabel = message,
                speedLabel = null,
                etaMs = null,
                errorMessage = message,
                elapsedMs = elapsedMs,
            )
        }
    }

    fun resetToIdle() {
        synchronized(lock) {
            ringBuffer.clear()
        }
        _snapshot.value = LiveJobSnapshot()
    }
}
