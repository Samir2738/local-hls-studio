package com.local.hlsstudio.media

import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.QualityPreset
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoProbeResult
import java.io.File
import kotlin.math.roundToInt

/**
 * Pure, unit-testable builder for Step A (MP4 ladder) and Step B (zero-reencode HLS slicing).
 */
object FfmpegCommandBuilder {

    /**
     * Returns true when 720p can be safely stream-copied without re-encoding.
     */
    fun canStreamCopy720p(
        probe: VideoProbeResult,
        forceAlignedKeyframes720p: Boolean,
    ): Boolean {
        if (forceAlignedKeyframes720p) return false
        return probe.canStreamCopy720pDefault
    }

    /**
     * Prevents offering or upscaling qualities whose target shorter dimension exceeds source.
     * Note: 720p remains allowed for smaller inputs because it stream-copies or re-encodes
     * at native resolution without upscaling.
     */
    fun isUpscaleBlocked(probe: VideoProbeResult, quality: QualityPreset): Boolean {
        return quality != QualityPreset.P720 && probe.shortEdge < quality.shortEdge
    }

    /**
     * Computes an aspect-ratio-preserving scale filter that always produces even dimensions
     * and never upscales smaller sources.
     */
    fun buildScaleFilter(probe: VideoProbeResult, quality: QualityPreset): String? {
        if (probe.shortEdge <= quality.shortEdge) {
            return null
        }
        return if (probe.isPortrait) {
            "scale=${quality.shortEdge}:-2"
        } else {
            "scale=-2:${quality.shortEdge}"
        }
    }

    /**
     * Locks GOP length to ~2-second intervals based on source frame rate for clean ABR switching.
     */
    fun computeGopFrames(frameRate: Double): Int {
        val safeFps = frameRate.takeIf { it.isFinite() && it > 0.0 } ?: 30.0
        return (safeFps * 2.0).roundToInt().coerceIn(24, 240)
    }

    /**
     * Keeps 44.1 kHz or 48 kHz source audio sample rates; resamples unusual rates to 48 kHz.
     */
    fun chooseAudioSampleRate(sourceSampleRate: Int?): Int {
        return if (sourceSampleRate == 44100 || sourceSampleRate == 48000) {
            sourceSampleRate
        } else {
            48000
        }
    }

    /**
     * Builds Step A FFmpeg arguments for a single MP4 output rendition.
     */
    fun buildMp4Command(
        inputPath: String,
        outputPath: String,
        probe: VideoProbeResult,
        quality: QualityPreset,
        encodePreset: EncodePreset,
        forceAlignedKeyframes720p: Boolean,
    ): List<String> {
        val args = mutableListOf(
            "-y",
            "-nostdin",
            "-hide_banner",
            "-i", inputPath,
            "-map", "0:v:0",
        )

        if (probe.hasAudio) {
            args.add("-map")
            args.add("0:a:0")
        }

        val shouldStreamCopy = quality == QualityPreset.P720 &&
            canStreamCopy720p(probe, forceAlignedKeyframes720p)

        if (shouldStreamCopy) {
            args.addAll(
                listOf(
                    "-c", "copy",
                    "-movflags", "+faststart",
                    outputPath,
                ),
            )
            return args
        }

        val scaleFilter = buildScaleFilter(probe, quality)
        if (scaleFilter != null) {
            args.add("-vf")
            args.add(scaleFilter)
        }

        val gop = computeGopFrames(probe.frameRate).toString()

        args.addAll(
            listOf(
                "-c:v", "libx264",
                "-preset", encodePreset.ffmpegName,
                "-crf", quality.crf.toString(),
                "-maxrate", "${quality.maxRateKbps}k",
                "-bufsize", "${quality.bufSizeKbps}k",
                "-pix_fmt", "yuv420p",
                "-g", gop,
                "-keyint_min", gop,
                "-sc_threshold", "0",
                // Bound encoder thread count to keep peak RAM modest on 4 GB devices.
                "-threads", "4",
            ),
        )

        if (probe.hasAudio) {
            val targetRate = chooseAudioSampleRate(probe.audioSampleRate)
            args.addAll(
                listOf(
                    "-c:a", "aac",
                    "-ac", "2",
                    "-ar", targetRate.toString(),
                    "-b:a", "${quality.audioBitrateKbps}k",
                ),
            )
        } else {
            args.add("-an")
        }

        args.addAll(
            listOf(
                "-max_muxing_queue_size", "1024",
                "-movflags", "+faststart",
                outputPath,
            ),
        )
        return args
    }

    /**
     * Builds Step B FFmpeg arguments to slice a Step A MP4 into HLS MPEG-TS segments
     * with ZERO re-encoding.
     */
    fun buildHlsSliceCommand(
        inputMp4Path: String,
        renditionDir: File,
        segmentDuration: SegmentDuration,
        hasAudio: Boolean,
    ): List<String> {
        val segmentPattern = File(renditionDir, "seg_%03d.ts").absolutePath
        val playlistPath = File(renditionDir, "index.m3u8").absolutePath

        val args = mutableListOf(
            "-y",
            "-nostdin",
            "-hide_banner",
            "-i", inputMp4Path,
            "-map", "0:v:0",
        )

        if (hasAudio) {
            args.addAll(listOf("-map", "0:a:0", "-c:v", "copy", "-c:a", "copy"))
        } else {
            args.addAll(listOf("-c:v", "copy", "-an"))
        }

        args.addAll(
            listOf(
                "-f", "hls",
                "-hls_time", segmentDuration.seconds.toString(),
                "-hls_playlist_type", "vod",
                "-hls_flags", "independent_segments",
                "-hls_segment_filename", segmentPattern,
                playlistPath,
            ),
        )
        return args
    }
}
