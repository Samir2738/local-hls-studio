package com.local.hlsstudio.media

/**
 * Result returned from a single FFmpeg command execution.
 */
data class MediaExecutionResult(
    val returnCode: Int,
    val isSuccess: Boolean,
    val isCancelled: Boolean,
    val failStackTrace: String? = null,
    val lastLogs: String = "",
)

/**
 * Result returned from probing a media file with ffprobe.
 */
data class ProbeExecutionResult(
    val isSuccess: Boolean,
    val jsonOutput: String,
    val errorMessage: String? = null,
)

/**
 * Progress snapshot reported during FFmpeg execution.
 * [timeMs] is the encoded media timestamp in milliseconds.
 */
data class MediaProgress(
    val timeMs: Long,
    val speed: Double,
    val bitrateKbps: Double,
    val videoFps: Float,
    val outputSizeBytes: Long,
)

/**
 * Clean abstraction over the underlying FFmpeg/FFprobe binary or library.
 * Allows swapping between the maintained community FFmpegKit fork
 * (dev.ffmpegkit-maintained:ffmpeg-kit-min-gpl) and a locally built arm64-v8a AAR/binary
 * without touching pipeline, service, or UI code.
 */
interface MediaEngine {
    suspend fun probeJson(arguments: List<String>): ProbeExecutionResult

    suspend fun execute(
        arguments: List<String>,
        onLog: (String) -> Unit,
        onProgress: (MediaProgress) -> Unit,
    ): MediaExecutionResult

    fun cancelActive()
}

object MediaEngineFactory {
    @Volatile
    private var provider: () -> MediaEngine = { FfmpegKitMediaEngine() }

    fun create(): MediaEngine = provider()

    /** Allows plugging in a custom engine implementation (e.g., local binary runner or fake in tests). */
    fun setProvider(customProvider: () -> MediaEngine) {
        provider = customProvider
    }
}
