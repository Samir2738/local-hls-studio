package com.local.hlsstudio.media

import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.QualityPreset
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoProbeResult
import java.io.File
import kotlin.math.roundToInt

/**
 * Pure, unit-testable builder for Step A (MP4 ladder) and Step B (flat zero-reencode HLS slicing).
 */
object FfmpegCommandBuilder {

    fun canStreamCopy720p(
        probe: VideoProbeResult,
        forceAlignedKeyframes720p: Boolean,
    ): Boolean {
        if (forceAlignedKeyframes720p) return false
        return probe.canStreamCopy720pDefault
    }

    fun isUpscaleBlocked(probe: VideoProbeResult, quality: QualityPreset): Boolean {
        return quality != QualityPreset.P720 && probe.shortEdge < quality.shortEdge
    }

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

    fun computeGopFrames(frameRate: Double): Int {
        val safeFps = frameRate.takeIf { it.isFinite() && it > 0.0 } ?: 30.0
        return (safeFps * 2.0).roundToInt().coerceIn(24, 240)
    }

    fun chooseAudioSampleRate(sourceSampleRate: Int?): Int {
        return if (sourceSampleRate == 44100 || sourceSampleRate == 48000) {
            sourceSampleRate
        } else {
            48000
        }
    }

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
                // Bound thread count to keep peak RAM modest on 4 GB devices.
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
     * Formats the flat segment filename pattern inside [hlsRootDir]:
     *   zeroPad = true  -> segment-1-%03d.ts (segment-1-001.ts, segment-1-002.ts, ...)
     *   zeroPad = false -> segment-1-%d.ts   (segment-1-1.ts, segment-1-2.ts, ...)
     */
    fun buildFlatSegmentPattern(
        hlsRootDir: File,
        playlistIndex: Int,
        zeroPadSegments: Boolean,
    ): String {
        val format = if (zeroPadSegments) "%03d" else "%d"
        return File(hlsRootDir, "segment-$playlistIndex-$format.ts").absolutePath
    }

    /**
     * Builds Step B FFmpeg arguments to slice a Step A MP4 directly into the flat HLS root:
     *   playlist-<playlistIndex>.m3u8
     *   segment-<playlistIndex>-001.ts (starts at 1, zero re-encoding)
     *
     * Set [includeAudio] = false for silent videos OR video-only renditions in Demuxed Audio mode.
     */
    fun buildHlsSliceCommand(
        inputMp4Path: String,
        hlsRootDir: File,
        playlistIndex: Int,
        segmentDuration: SegmentDuration,
        includeAudio: Boolean,
        zeroPadSegments: Boolean = true,
    ): List<String> {
        val segmentPattern = buildFlatSegmentPattern(hlsRootDir, playlistIndex, zeroPadSegments)
        val playlistPath = File(hlsRootDir, "playlist-$playlistIndex.m3u8").absolutePath

        val args = mutableListOf(
            "-y",
            "-nostdin",
            "-hide_banner",
            "-i", inputMp4Path,
            "-map", "0:v:0",
        )

        if (includeAudio) {
            args.addAll(listOf("-map", "0:a:0", "-c:v", "copy", "-c:a", "copy"))
        } else {
            args.addAll(listOf("-c:v", "copy", "-an"))
        }

        args.addAll(
            listOf(
                "-f", "hls",
                "-start_number", "1",
                "-hls_time", segmentDuration.seconds.toString(),
                "-hls_playlist_type", "vod",
                "-hls_flags", "independent_segments",
                "-hls_segment_filename", segmentPattern,
                playlistPath,
            ),
        )
        return args
    }

    /**
     * Builds Step B FFmpeg arguments for the optional Demuxed Audio track (playlist-1.m3u8)
     * reusing the already-encoded AAC stream from a Step A MP4 with zero re-encoding.
     */
    fun buildHlsAudioOnlySliceCommand(
        inputMp4Path: String,
        hlsRootDir: File,
        playlistIndex: Int = 1,
        segmentDuration: SegmentDuration,
        zeroPadSegments: Boolean = true,
    ): List<String> {
        val segmentPattern = buildFlatSegmentPattern(hlsRootDir, playlistIndex, zeroPadSegments)
        val playlistPath = File(hlsRootDir, "playlist-$playlistIndex.m3u8").absolutePath

        return listOf(
            "-y",
            "-nostdin",
            "-hide_banner",
            "-i", inputMp4Path,
            "-map", "0:a:0",
            "-vn",
            "-c:a", "copy",
            "-f", "hls",
            "-start_number", "1",
            "-hls_time", segmentDuration.seconds.toString(),
            "-hls_playlist_type", "vod",
            "-hls_flags", "independent_segments",
            "-hls_segment_filename", segmentPattern,
            playlistPath,
        )
    }
}
