package com.local.hlsstudio.data.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-local state bridge between ConversionForegroundService and MainViewModel.
 * Uses a bounded ring buffer of log lines so memory remains predictable on 4 GB RAM devices.
 */
object JobStateBus {
    private const val MAX_LOG_LINES = 300

    private val lock = Any()
    private val ringBuffer = ArrayDeque<String>(MAX_LOG_LINES)

    private val _snapshot = MutableStateFlow(LiveJobSnapshot())
    val snapshot: StateFlow<LiveJobSnapshot> = _snapshot.asStateFlow()

    fun beginJob(jobId: String, initialStage: String) {
        synchronized(lock) {
            ringBuffer.clear()
        }
        _snapshot.value = LiveJobSnapshot(
            status = JobStatus.RUNNING,
            jobId = jobId,
            stageLabel = initialStage,
            overallProgress = 0f,
            stepProgress = 0f,
            logLines = emptyList(),
        )
    }

    fun updateProgress(
        stageLabel: String,
        detailLabel: String = "",
        stepProgress: Float,
        overallProgress: Float,
        speedLabel: String? = null,
        elapsedMs: Long = 0L,
    ) {
        _snapshot.update { current ->
            current.copy(
                stageLabel = stageLabel,
                detailLabel = detailLabel,
                stepProgress = stepProgress.coerceIn(0f, 1f),
                overallProgress = overallProgress.coerceIn(0f, 1f),
                speedLabel = speedLabel,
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
    ) {
        _snapshot.update { current ->
            current.copy(
                status = JobStatus.COMPLETED,
                stageLabel = "Completed",
                detailLabel = "Saved ${exportedFiles.size} file(s) to $outputFolderLabel",
                stepProgress = 1f,
                overallProgress = 1f,
                speedLabel = null,
                errorMessage = null,
                outputFolderLabel = outputFolderLabel,
                exportedFiles = exportedFiles,
                elapsedMs = elapsedMs,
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
