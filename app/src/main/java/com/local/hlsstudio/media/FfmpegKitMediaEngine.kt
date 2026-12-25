package com.local.hlsstudio.media

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * MediaEngine backed by the actively maintained community fork:
 * dev.ffmpegkit-maintained:ffmpeg-kit-min-gpl:8.1.9 (GPL-3.0, libx264, NDK r27c, 16 KB page aligned).
 *
 * Uses executeWithArguments / executeWithArgumentsAsync instead of string shell commands so
 * filenames with spaces, quotes, parentheses, and non-ASCII characters never break parsing.
 */
class FfmpegKitMediaEngine : MediaEngine {
    private val activeSession = AtomicReference<FFmpegSession?>(null)

    override suspend fun probeJson(arguments: List<String>): ProbeExecutionResult =
        withContext(Dispatchers.IO) {
            val session = FFprobeKit.executeWithArguments(arguments.toTypedArray())
            val rc = session.returnCode
            val ok = ReturnCode.isSuccess(rc)
            ProbeExecutionResult(
                isSuccess = ok,
                jsonOutput = session.output.orEmpty(),
                errorMessage = if (ok) null else (session.failStackTrace ?: "ffprobe failed (code=$rc)"),
            )
        }

    override suspend fun execute(
        arguments: List<String>,
        onLog: (String) -> Unit,
        onProgress: (MediaProgress) -> Unit,
    ): MediaExecutionResult = suspendCancellableCoroutine { continuation ->
        val tailLogs = ArrayDeque<String>(40)
        val tailLock = Any()

        lateinit var session: FFmpegSession
        session = FFmpegKit.executeWithArgumentsAsync(
            arguments.toTypedArray(),
            { completed ->
                activeSession.compareAndSet(completed, null)
                val rc = completed.returnCode
                val lastLogs = synchronized(tailLock) { tailLogs.joinToString("\n") }
                if (continuation.isActive) {
                    continuation.resume(
                        MediaExecutionResult(
                            returnCode = rc?.value ?: -1,
                            isSuccess = ReturnCode.isSuccess(rc),
                            isCancelled = ReturnCode.isCancel(rc),
                            failStackTrace = completed.failStackTrace,
                            lastLogs = lastLogs,
                        ),
                    )
                }
            },
            { log ->
                val message = log.message.orEmpty().trimEnd()
                if (message.isNotEmpty()) {
                    synchronized(tailLock) {
                        if (tailLogs.size >= 40) tailLogs.removeFirst()
                        tailLogs.addLast(message)
                    }
                    onLog(message)
                }
            },
            { stats ->
                // FFmpegKit Statistics.getTime() reports encoded time in milliseconds.
                val timeMs = stats.time.toLong()
                if (timeMs >= 0L) {
                    onProgress(
                        MediaProgress(
                            timeMs = timeMs,
                            speed = stats.speed,
                            bitrateKbps = stats.bitrate,
                            videoFps = stats.videoFps,
                            outputSizeBytes = stats.size,
                        ),
                    )
                }
            },
        )
        activeSession.set(session)

        continuation.invokeOnCancellation {
            FFmpegKit.cancel(session.sessionId)
            activeSession.compareAndSet(session, null)
        }
    }

    override fun cancelActive() {
        val current = activeSession.getAndSet(null)
        if (current != null) {
            FFmpegKit.cancel(current.sessionId)
        } else {
            FFmpegKit.cancel()
        }
    }
}
