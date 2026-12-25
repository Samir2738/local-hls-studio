package com.local.hlsstudio.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Extracts a single memory-bounded 16:9 video frame via MediaMetadataRetriever
 * so preview cards stay crisp without stressing 4 GB RAM devices.
 */
object ThumbnailHelper {
    private const val MAX_WIDTH_PX = 640

    suspend fun extractThumbnail(videoPath: String): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoPath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            // Pick a frame ~10% in (capped at 3s) to avoid black fade-in frames.
            val targetTimeUs = (minOf(durationMs / 10L, 3_000L).coerceAtLeast(0L)) * 1_000L

            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 640
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 360
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val dispW = if (rot == 90 || rot == 270) h else w
                val dispH = if (rot == 90 || rot == 270) w else h
                val scale = (MAX_WIDTH_PX.toFloat() / maxOf(dispW, 1)).coerceAtMost(1f)
                val targetW = (dispW * scale).roundToInt().coerceAtLeast(160)
                val targetH = (dispH * scale).roundToInt().coerceAtLeast(90)
                retriever.getScaledFrameAtTime(
                    targetTimeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetW,
                    targetH,
                )
            } else {
                retriever.getFrameAtTime(targetTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { bmp ->
                        val scale = (MAX_WIDTH_PX.toFloat() / maxOf(bmp.width, 1)).coerceAtMost(1f)
                        if (scale < 1f) {
                            val scaled = Bitmap.createScaledBitmap(
                                bmp,
                                (bmp.width * scale).roundToInt().coerceAtLeast(1),
                                (bmp.height * scale).roundToInt().coerceAtLeast(1),
                                true,
                            )
                            if (scaled !== bmp) bmp.recycle()
                            scaled
                        } else {
                            bmp
                        }
                    }
            }
            raw
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
