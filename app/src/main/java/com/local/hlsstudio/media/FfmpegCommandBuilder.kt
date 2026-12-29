package com.local.hlsstudio.media

import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.data.model.VideoQuality
import java.io.File
import kotlin.math.roundToInt

/**
 * Pure, unit-testable builder for Step A (multi-res MP4 ladder up to 4K) and Step B (flat HLS slicing).
 */
object FfmpegCommandBuilder {

    /**
     * Dynamic top-tier stream-copy rule:
     * Whichever quality matches the source video's [VideoProbeResult.detectedTier] can stream-copy
     * without re-encoding when input is H.264 + yuv420p + AAC (or silent) and aligned keyframes are OFF.
     */
    fun canStreamCopyTier(
        probe: VideoProbeResult,
        quality: VideoQuality,
        forceAlignedKeyframesOnSource: Boolean,
    ): Boolean {
        if (forceAlignedKeyframesOnSource) return false
        if (quality != probe.detectedTier) return false
        return probe.canStreamCopySource
    }

    /**
     * Returns true if [quality] exceeds the detected source tier and must not be offered/encoded.
     */
    fun isUpscaleBlocked(probe: VideoProbeResult, quality: VideoQuality): Boolean {
        return quality !in VideoQuality.availableFor(probe.detectedTier)
    }

    /**
     * Computes dynamic required free storage multiplier:
     * 4x input size when any 2K/4K tier will be re-encoded; 3x otherwise.
     */
    fun computeRequiredStorageBytes(
        probe: VideoProbeResult,
        selectedStepAQualities: Collection<VideoQuality>,
        forceAlignedKeyframesOnSource: Boolean,
    ): Long {
        val hasHighResReencode = selectedStepAQualities.any { q ->
            q.isHighResolution && !canStreamCopyTier(probe, q, forceAlignedKeyframesOnSource)
        }
        val multiplier = if (hasHighResReencode) 4L else 3L
        return probe.fileSizeBytes * multiplier
    }

    /**
     * Builds a never-upscaling, aspect-ratio-preserving, even-dimension FFmpeg scale filter
     * handling both landscape and portrait orientations and non-16:9 / cropped sources.
     */
    fun buildScaleFilter(probe: VideoProbeResult, quality: VideoQuality): String? {
        if (quality == VideoQuality.SD_240) {
            return null
        }
        val maxW = if (probe.isPortrait) quality.landscapeTargetHeight else quality.landscapeTargetWidth
        val maxH = if (probe.isPortrait) quality.landscapeTargetWidth else quality.landscapeTargetHeight
        return "scale='min(iw,$maxW)':'min(ih,$maxH)':force_original_aspect_ratio=decrease:force_divisible_by=2"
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

    /**
     * Builds Step A FFmpeg arguments for a single MP4 rendition.
     * Supports both `libx264` (default, with RAM-safe thread & lookahead caps for 1080p/2K/4K)
     * and optional Android hardware `h264_mediacodec`.
     */
    fun buildMp4Command(
        inputPath: String,
        outputPath: String,
        probe: VideoProbeResult,
        quality: VideoQuality,
        encodePreset: EncodePreset,
        forceAlignedKeyframesOnSource: Boolean,
        useHardwareEncoder: Boolean = false,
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

        if (canStreamCopyTier(probe, quality, forceAlignedKeyframesOnSource)) {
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

        if (useHardwareEncoder) {
            args.addAll(
                listOf(
                    "-c:v", "h264_mediacodec",
                    "-b:v", "${quality.hwTargetBitrateKbps}k",
                    "-maxrate", "${quality.maxRateKbps}k",
                    "-bufsize", "${quality.bufSizeKbps}k",
                    "-pix_fmt", "yuv420p",
                    "-g", gop,
                ),
            )
        } else {
            args.addAll(
                listOf(
                    "-c:v", "libx264",
                    "-preset", encodePreset.ffmpegName,
                    "-crf", quality.crf.toString(),
                    "-maxrate", "${quality.maxRateKbps}k",
                    "-bufsize", "${quality.bufSizeKbps}k",
                    "-level:v", quality.h264LevelStringForFps(probe.frameRate),
                    "-pix_fmt", "yuv420p",
                    "-g", gop,
                    "-keyint_min", gop,
                    "-sc_threshold", "0",
                ),
            )

            // 4 GB RAM safeguards for high-resolution software encodes
            when (quality) {
                VideoQuality.UHD_4K, VideoQuality.QHD_1440 -> {
                    args.addAll(listOf("-threads", "2", "-x264-params", "rc-lookahead=10:ref=2"))
                }
                VideoQuality.FHD_1080 -> {
                    args.addAll(listOf("-threads", "4", "-x264-params", "rc-lookahead=15"))
                }
                else -> {
                    args.addAll(listOf("-threads", "4"))
                }
            }
        }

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

    fun buildFlatSegmentPattern(
        hlsRootDir: File,
        playlistIndex: Int,
        zeroPadSegments: Boolean,
    ): String {
        val format = if (zeroPadSegments) "%03d" else "%d"
        return File(hlsRootDir, "segment-$playlistIndex-$format.ts").absolutePath
    }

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

    /**
     * Checks whether all selected clips can be joined with instant `-f concat -c copy`
     * or require safe normalized re-encoding (mixed resolution, rotation, FPS, codec, or audio).
     */
    fun analyzeMergeCompatibility(clips: List<com.local.hlsstudio.data.model.MergeClipInput>): com.local.hlsstudio.data.model.MergeCompatibility {
        if (clips.isEmpty()) {
            return com.local.hlsstudio.data.model.MergeCompatibility(
                canStreamCopy = false,
                reason = "Add at least 2 videos to merge.",
                targetWidth = 1280,
                targetHeight = 720,
                targetFps = 30,
                includeAudio = true,
                totalDurationMs = 0L,
                totalInputBytes = 0L,
            )
        }
        val first = clips.first().probe
        val totalDuration = clips.sumOf { it.probe.durationMs.coerceAtLeast(0L) }
        val totalBytes = clips.sumOf { it.probe.fileSizeBytes.coerceAtLeast(0L) }
        val anyAudio = clips.any { it.probe.hasAudio }

        val maxW = clips.maxOf { it.probe.displayWidth }.let { if (it % 2 == 0) it else it + 1 }.coerceAtMost(3840)
        val maxH = clips.maxOf { it.probe.displayHeight }.let { if (it % 2 == 0) it else it + 1 }.coerceAtMost(2160)
        // If portrait overall (tallest clip exceeds widest), ensure aspect matches largest clip
        val largestClip = clips.maxBy { it.probe.displayWidth.toLong() * it.probe.displayHeight.toLong() }.probe
        val targetW = (if (largestClip.isPortrait) minOf(largestClip.displayWidth, 2160) else maxW)
            .let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)
        val targetH = (if (largestClip.isPortrait) minOf(largestClip.displayHeight, 3840) else maxH)
            .let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)

        val targetFps = clips
            .map { it.probe.frameRate.takeIf { f -> f.isFinite() && f > 0.0 } ?: 30.0 }
            .maxOrNull()?.roundToInt()?.coerceIn(15, 60) ?: 30

        val reason = when {
            clips.size < 2 -> "Add one more video to merge"
            clips.any { it.probe.displayWidth != first.displayWidth || it.probe.displayHeight != first.displayHeight } ->
                "Different resolutions — auto-matched to ${targetW}×${targetH}"
            clips.any { it.probe.rotationDegrees != first.rotationDegrees } ->
                "Different orientations — auto-matched safely"
            clips.any { !it.probe.videoCodec.equals(first.videoCodec, ignoreCase = true) || !it.probe.pixelFormat.equals(first.pixelFormat, ignoreCase = true) } ->
                "Different video formats — auto-matched safely"
            clips.any { it.probe.hasAudio != first.hasAudio } ->
                "Mixed audio tracks — silent clips padded smoothly"
            anyAudio && clips.any {
                !it.probe.audioCodec.equals(first.audioCodec, ignoreCase = true) ||
                    it.probe.audioSampleRate != first.audioSampleRate ||
                    it.probe.audioChannels != first.audioChannels
            } -> "Different audio formats — auto-matched safely"
            clips.any { kotlin.math.abs(it.probe.frameRate - first.frameRate) > 1.0 } ->
                "Different frame rates — auto-matched to ${targetFps} fps"
            else -> null
        }

        return com.local.hlsstudio.data.model.MergeCompatibility(
            canStreamCopy = clips.size >= 2 && reason == null,
            reason = reason ?: "All clips match — instant Fast Join (no re-encode)",
            targetWidth = if (reason == null) first.displayWidth else targetW,
            targetHeight = if (reason == null) first.displayHeight else targetH,
            targetFps = targetFps,
            includeAudio = anyAudio,
            totalDurationMs = totalDuration,
            totalInputBytes = totalBytes,
        )
    }

    /**
     * Escapes file paths cleanly for FFmpeg concat demuxer scripts (`'` -> `'\''`).
     */
    fun buildConcatListContent(filePaths: List<String>): String =
        filePaths.joinToString("\n") { path ->
            val escaped = path.replace("'", "'\\''")
            "file '$escaped'"
        } + "\n"

    fun buildMergeFastCopyCommand(
        concatListPath: String,
        outputPath: String,
    ): List<String> = listOf(
        "-y",
        "-nostdin",
        "-hide_banner",
        "-f", "concat",
        "-safe", "0",
        "-i", concatListPath,
        "-c", "copy",
        "-movflags", "+faststart",
        outputPath,
    )

    fun buildMergeReencodeCommand(
        clips: List<com.local.hlsstudio.data.model.MergeClipInput>,
        compatibility: com.local.hlsstudio.data.model.MergeCompatibility,
        outputPath: String,
        encodePreset: EncodePreset,
        useHardwareEncoder: Boolean = false,
    ): List<String> {
        val args = mutableListOf("-y", "-nostdin", "-hide_banner")
        clips.forEach { clip ->
            args.addAll(listOf("-i", clip.filePath))
        }

        val targetW = compatibility.targetWidth.let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)
        val targetH = compatibility.targetHeight.let { if (it % 2 == 0) it else it - 1 }.coerceAtLeast(2)
        val targetFps = compatibility.targetFps.coerceIn(15, 60)
        val targetTier = VideoProbeResult.classifyTier(targetW, targetH)
        val gop = computeGopFrames(targetFps.toDouble()).toString()

        val filterParts = mutableListOf<String>()
        val concatInputs = StringBuilder()

        clips.forEachIndexed { i, clip ->
            filterParts.add(
                "[$i:v:0]scale=$targetW:$targetH:force_original_aspect_ratio=decrease," +
                    "pad=$targetW:$targetH:(ow-iw)/2:(oh-ih)/2:black," +
                    "setsar=1,fps=$targetFps,format=yuv420p[v$i]",
            )
            if (compatibility.includeAudio) {
                if (clip.probe.hasAudio) {
                    filterParts.add(
                        "[$i:a:0]aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo[a$i]",
                    )
                } else {
                    val durSec = String.format(java.util.Locale.US, "%.3f", clip.probe.durationSeconds)
                    filterParts.add(
                        "anullsrc=channel_layout=stereo:sample_rate=48000,atrim=duration=$durSec[a$i]",
                    )
                }
                concatInputs.append("[v$i][a$i]")
            } else {
                concatInputs.append("[v$i]")
            }
        }

        val audioFlag = if (compatibility.includeAudio) "1" else "0"
        val concatOut = if (compatibility.includeAudio) "[vout][aout]" else "[vout]"
        filterParts.add("${concatInputs}concat=n=${clips.size}:v=1:a=$audioFlag$concatOut")

        args.addAll(
            listOf(
                "-filter_complex", filterParts.joinToString(";"),
                "-map", "[vout]",
            ),
        )
        if (compatibility.includeAudio) {
            args.addAll(listOf("-map", "[aout]"))
        }

        if (useHardwareEncoder) {
            args.addAll(
                listOf(
                    "-c:v", "h264_mediacodec",
                    "-b:v", "${targetTier.hwTargetBitrateKbps}k",
                    "-maxrate", "${targetTier.maxRateKbps}k",
                    "-bufsize", "${targetTier.bufSizeKbps}k",
                    "-pix_fmt", "yuv420p",
                    "-g", gop,
                ),
            )
        } else {
            args.addAll(
                listOf(
                    "-c:v", "libx264",
                    "-preset", encodePreset.ffmpegName,
                    "-crf", targetTier.crf.toString(),
                    "-maxrate", "${targetTier.maxRateKbps}k",
                    "-bufsize", "${targetTier.bufSizeKbps}k",
                    "-level:v", targetTier.h264LevelStringForFps(targetFps.toDouble()),
                    "-pix_fmt", "yuv420p",
                    "-g", gop,
                    "-keyint_min", gop,
                    "-sc_threshold", "0",
                ),
            )
            when (targetTier) {
                VideoQuality.UHD_4K, VideoQuality.QHD_1440 -> {
                    args.addAll(listOf("-threads", "2", "-x264-params", "rc-lookahead=10:ref=2"))
                }
                else -> args.addAll(listOf("-threads", "4"))
            }
        }

        if (compatibility.includeAudio) {
            args.addAll(
                listOf(
                    "-c:a", "aac",
                    "-ac", "2",
                    "-ar", "48000",
                    "-b:a", "${targetTier.audioBitrateKbps}k",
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
}
