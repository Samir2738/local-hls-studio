package com.local.hlsstudio.media

import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.data.model.VideoQuality
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.roundToLong

class VideoProbeHelper(private val engine: MediaEngine) {

    suspend fun probe(filePath: String): Result<VideoProbeResult> {
        val file = File(filePath)
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalArgumentException("Video file does not exist or is empty."))
        }
        val args = listOf(
            "-v", "error",
            "-print_format", "json",
            "-show_format",
            "-show_streams",
            filePath,
        )
        val raw = engine.probeJson(args)
        if (!raw.isSuccess) {
            return Result.failure(IllegalStateException(raw.errorMessage ?: "ffprobe failed."))
        }
        return runCatching {
            parseProbeJson(raw.jsonOutput, filePath, file.length())
        }
    }

    companion object {
        fun parseProbeJson(
            jsonString: String,
            filePath: String,
            fileSizeBytes: Long,
        ): VideoProbeResult {
            val trimmed = jsonString.trim()
            val jsonStart = trimmed.indexOf('{')
            require(jsonStart >= 0) { "ffprobe returned non-JSON output." }
            val root = JSONObject(trimmed.substring(jsonStart))

            val streams = root.optJSONArray("streams")
                ?: throw IllegalStateException("No media streams found in video file.")
            val format = root.optJSONObject("format")

            var videoStream: JSONObject? = null
            var audioStream: JSONObject? = null

            for (i in 0 until streams.length()) {
                val stream = streams.optJSONObject(i) ?: continue
                when (stream.optString("codec_type")) {
                    "video" -> {
                        val disposition = stream.optJSONObject("disposition")
                        val isAttachedPic = disposition?.optInt("attached_pic", 0) == 1
                        if (videoStream == null && !isAttachedPic) {
                            videoStream = stream
                        }
                    }

                    "audio" -> {
                        if (audioStream == null) {
                            audioStream = stream
                        }
                    }
                }
            }

            val v = videoStream ?: throw IllegalStateException("No video stream found in file.")

            val storedWidth = v.optInt("width", 0)
            val storedHeight = v.optInt("height", 0)
            require(storedWidth > 0 && storedHeight > 0) {
                "Invalid video dimensions (${storedWidth}x${storedHeight})."
            }

            val rotation = extractRotationDegrees(v)
            val displayWidth = if (rotation == 90 || rotation == 270) storedHeight else storedWidth
            val displayHeight = if (rotation == 90 || rotation == 270) storedWidth else storedHeight
            val detectedTier = VideoProbeResult.classifyTier(displayWidth, displayHeight)

            val avgFps = parseFraction(v.optString("avg_frame_rate"))
            val nominalFps = parseFraction(v.optString("r_frame_rate"))
            val frameRate = when {
                avgFps != null && avgFps in 1.0..240.0 -> avgFps
                nominalFps != null && nominalFps in 1.0..240.0 -> nominalFps
                else -> 30.0
            }

            val formatDurationSec = format?.optString("duration")?.toDoubleOrNull()
            val streamDurationSec = v.optString("duration").toDoubleOrNull()
            val durationSec = when {
                formatDurationSec != null && formatDurationSec > 0.0 -> formatDurationSec
                streamDurationSec != null && streamDurationSec > 0.0 -> streamDurationSec
                else -> 0.0
            }
            val durationMs = (durationSec * 1000.0).roundToLong().coerceAtLeast(0L)

            val videoCodec = v.optString("codec_name", "unknown")
            val videoProfile = v.optString("profile").takeIf { it.isNotBlank() && it != "unknown" }
            val videoLevel = if (v.has("level") && !v.isNull("level")) {
                v.optInt("level", -1).takeIf { it > 0 }
            } else {
                null
            }
            val pixelFormat = v.optString("pix_fmt", "unknown")
            val videoBitrate = v.optString("bit_rate").toLongOrNull()
                ?: format?.optString("bit_rate")?.toLongOrNull()

            val hasAudio = audioStream != null
            val audioCodec = audioStream?.optString("codec_name")?.takeIf { it.isNotBlank() }
            val audioProfile = audioStream?.optString("profile")?.takeIf { it.isNotBlank() && it != "unknown" }
            val audioSampleRate = audioStream?.optString("sample_rate")?.toIntOrNull()
            val audioChannels = audioStream?.optInt("channels", 0)?.takeIf { it > 0 }
            val audioBitrate = audioStream?.optString("bit_rate")?.toLongOrNull()

            return VideoProbeResult(
                filePath = filePath,
                fileSizeBytes = fileSizeBytes,
                durationMs = durationMs,
                storedWidth = storedWidth,
                storedHeight = storedHeight,
                rotationDegrees = rotation,
                frameRate = frameRate,
                videoCodec = videoCodec,
                videoProfile = videoProfile,
                videoLevel = videoLevel,
                pixelFormat = pixelFormat,
                videoBitrateBps = videoBitrate,
                hasAudio = hasAudio,
                audioCodec = audioCodec,
                audioProfile = audioProfile,
                audioSampleRate = audioSampleRate,
                audioChannels = audioChannels,
                audioBitrateBps = audioBitrate,
                detectedTier = detectedTier,
            )
        }

        private fun extractRotationDegrees(videoStream: JSONObject): Int {
            val tagRotate = videoStream.optJSONObject("tags")?.optString("rotate")?.toDoubleOrNull()
            if (tagRotate != null) {
                return normalizeRotation(tagRotate)
            }
            val sideData = videoStream.optJSONArray("side_data_list")
            if (sideData != null) {
                for (i in 0 until sideData.length()) {
                    val entry = sideData.optJSONObject(i) ?: continue
                    val type = entry.optString("side_data_type")
                    if (type.contains("display matrix", ignoreCase = true) || entry.has("rotation")) {
                        val rot = entry.optDouble("rotation", Double.NaN)
                        if (!rot.isNaN()) {
                            return normalizeRotation(rot)
                        }
                    }
                }
            }
            return 0
        }

        private fun normalizeRotation(degrees: Double): Int {
            val rounded = ((degrees / 90.0).roundToLong() * 90L).toInt()
            return ((rounded % 360) + 360) % 360
        }

        private fun parseFraction(value: String?): Double? {
            if (value.isNullOrBlank()) return null
            val parts = value.split('/')
            if (parts.size == 1) {
                return parts[0].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
            }
            if (parts.size != 2) return null
            val num = parts[0].toDoubleOrNull() ?: return null
            val den = parts[1].toDoubleOrNull() ?: return null
            if (den <= 0.0 || num <= 0.0) return null
            return (num / den).takeIf { it.isFinite() && it > 0.0 }
        }

        /**
         * Builds an RFC 6381 CODECS string matching the probed video & audio streams.
         * Falls back to [fallbackQuality]'s H.264 level (up to L5.2 for 4K60) when level metadata is absent.
         */
        fun buildRfc6381Codecs(
            probe: VideoProbeResult,
            fallbackQuality: VideoQuality? = null,
        ): String {
            val videoCode = when (probe.videoCodec.lowercase(Locale.ROOT)) {
                "h264", "avc", "avc1" -> {
                    val profilePrefix = when (probe.videoProfile?.lowercase(Locale.ROOT)) {
                        "constrained baseline" -> "42c0"
                        "baseline" -> "4200"
                        "extended" -> "58a0"
                        "main" -> "4d40"
                        "high" -> "6400"
                        "high 10" -> "6e00"
                        "high 4:2:2" -> "7a00"
                        "high 4:4:4 predictive" -> "f400"
                        else -> "6400"
                    }
                    val defaultLevel = (fallbackQuality ?: probe.detectedTier).h264LevelForFps(probe.frameRate)
                    val levelHex = (probe.videoLevel ?: defaultLevel)
                        .coerceIn(10, 62)
                        .toString(16)
                        .padStart(2, '0')
                    "avc1.$profilePrefix$levelHex"
                }

                "hevc", "h265" -> "hvc1.1.6.L120.B0"
                else -> {
                    val defaultLevel = (fallbackQuality ?: probe.detectedTier).h264LevelForFps(probe.frameRate)
                    "avc1.6400${defaultLevel.toString(16).padStart(2, '0')}"
                }
            }

            if (!probe.hasAudio || probe.audioCodec.isNullOrBlank()) {
                return videoCode
            }

            val audioCode = when (probe.audioCodec.lowercase(Locale.ROOT)) {
                "aac" -> {
                    val p = probe.audioProfile?.lowercase(Locale.ROOT).orEmpty()
                    when {
                        p.contains("he-aacv2") -> "mp4a.40.29"
                        p.contains("he-aac") -> "mp4a.40.5"
                        else -> "mp4a.40.2"
                    }
                }

                "mp3" -> "mp4a.40.34"
                "opus" -> "opus"
                else -> "mp4a.40.2"
            }
            return "$videoCode,$audioCode"
        }
    }
}
