package com.local.hlsstudio.media

import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.EncoderEngine
import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.MergeCompatibility
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.data.model.VideoQuality
import java.util.Locale
import kotlin.math.roundToLong

data class OutputSizeRange(
    val minBytes: Long,
    val maxBytes: Long,
) {
    val midpointBytes: Long
        get() = (minBytes + maxBytes) / 2L

    val isZero: Boolean
        get() = maxBytes <= 0L

    fun formatCompact(): String {
        if (isZero) return "0 B"
        val min = minBytes.coerceAtLeast(1024L)
        val max = maxBytes.coerceAtLeast(min)
        if (max >= 1024L * 1024L * 1024L) {
            val minGb = min / (1024.0 * 1024.0 * 1024.0)
            val maxGb = max / (1024.0 * 1024.0 * 1024.0)
            return if (kotlin.math.abs(maxGb - minGb) < 0.05) {
                String.format(Locale.US, "~%.2f GB", maxGb)
            } else {
                String.format(Locale.US, "~%.2f–%.2f GB", minGb, maxGb)
            }
        }
        if (max >= 1024L * 1024L) {
            val minMb = min / (1024.0 * 1024.0)
            val maxMb = max / (1024.0 * 1024.0)
            return when {
                maxMb < 10.0 -> String.format(Locale.US, "~%.1f–%.1f MB", minMb, maxMb)
                kotlin.math.abs(maxMb - minMb) < 1.0 -> String.format(Locale.US, "~%.0f MB", maxMb)
                else -> String.format(Locale.US, "~%.0f–%.0f MB", minMb, maxMb)
            }
        }
        val minKb = min / 1024.0
        val maxKb = max / 1024.0
        return String.format(Locale.US, "~%.0f–%.0f KB", minKb, maxKb)
    }

    operator fun plus(other: OutputSizeRange): OutputSizeRange =
        OutputSizeRange(minBytes + other.minBytes, maxBytes + other.maxBytes)

    companion object {
        val ZERO = OutputSizeRange(0L, 0L)
    }
}

data class OutputSizeEstimate(
    val perQuality: Map<VideoQuality, OutputSizeRange>,
    val mp4Total: OutputSizeRange,
    val hlsZip: OutputSizeRange,
    val grandTotal: OutputSizeRange,
)

/**
 * Pure Kotlin bitrate-and-container estimator predicting realistic min..max output size ranges
 * for individual MP4 tiers, flat uncompressed HLS ZIP archives, and merged videos.
 */
object OutputSizeEstimator {
    private const val HLS_TS_OVERHEAD_MIN = 1.05
    private const val HLS_TS_OVERHEAD_MAX = 1.10

    fun estimateTier(
        probe: VideoProbeResult,
        quality: VideoQuality,
        encodePreset: EncodePreset,
        encoderEngine: EncoderEngine,
        forceAlignedKeyframesOnSource: Boolean,
    ): OutputSizeRange {
        if (FfmpegCommandBuilder.canStreamCopyTier(probe, quality, forceAlignedKeyframesOnSource)) {
            val min = (probe.fileSizeBytes * 0.98).roundToLong().coerceAtLeast(1L)
            val max = (probe.fileSizeBytes * 1.04).roundToLong().coerceAtLeast(min)
            return OutputSizeRange(min, max)
        }

        val durationSec = probe.durationSeconds
        val audioKbps = if (probe.hasAudio) quality.audioBitrateKbps.toDouble() else 0.0

        val (minVideoKbps, maxVideoKbps) = if (encoderEngine == EncoderEngine.HARDWARE) {
            val target = quality.hwTargetBitrateKbps.toDouble()
            (target * 0.78) to (target * 1.12).coerceAtMost(quality.maxRateKbps.toDouble())
        } else {
            val presetScale = when (encodePreset) {
                EncodePreset.ULTRAFAST -> 1.22
                EncodePreset.VERYFAST -> 1.00
                EncodePreset.FAST -> 0.86
            }
            val crfFactorLow = when {
                quality.crf >= 26 -> 0.38
                quality.crf == 25 -> 0.36
                quality.crf == 24 -> 0.34
                else -> 0.32
            }
            val crfFactorHigh = when {
                quality.crf >= 26 -> 0.62
                quality.crf == 25 -> 0.60
                quality.crf == 24 -> 0.57
                else -> 0.54
            }
            val maxRate = quality.maxRateKbps.toDouble()
            val rawLow = (maxRate * crfFactorLow * presetScale).coerceAtMost(maxRate * 0.90)
            val rawHigh = (maxRate * crfFactorHigh * presetScale).coerceAtMost(maxRate)
            rawLow to rawHigh
        }

        // Anchor softly against source bitrate so low-bitrate slides/screencasts aren't wildly overestimated.
        val sourceTotalKbps = ((probe.fileSizeBytes * 8.0) / 1000.0) / durationSec
        val sourceVideoKbps = (sourceTotalKbps - audioKbps).coerceAtLeast(100.0)
        val areaRatio = run {
            val srcPixels = (probe.displayWidth.toLong() * probe.displayHeight.toLong()).coerceAtLeast(1L).toDouble()
            val targetPixels = (quality.landscapeTargetWidth.toLong() * quality.landscapeTargetHeight.toLong()).toDouble()
            (targetPixels / srcPixels).coerceIn(0.08, 1.0)
        }
        val sourceGuidedCap = (sourceVideoKbps * kotlin.math.sqrt(areaRatio) * 1.35)
            .coerceAtLeast(minVideoKbps * 0.55)

        val clampedLow = minOf(minVideoKbps, sourceGuidedCap * 0.72).coerceAtLeast(120.0)
        val clampedHigh = minOf(maxVideoKbps, sourceGuidedCap * 1.08).coerceAtLeast(clampedLow * 1.15)

        val minBytes = (((clampedLow + audioKbps) * 1000.0 / 8.0) * durationSec * 1.02).roundToLong()
        val maxBytes = (((clampedHigh + audioKbps) * 1000.0 / 8.0) * durationSec * 1.03).roundToLong()
        return OutputSizeRange(minBytes.coerceAtLeast(1024L), maxBytes.coerceAtLeast(minBytes))
    }

    fun estimateJob(
        probe: VideoProbeResult,
        availableQualities: List<VideoQuality>,
        mp4Qualities: Set<VideoQuality>,
        exportHlsZip: Boolean,
        hlsQualities: Set<VideoQuality>,
        encodePreset: EncodePreset,
        encoderEngine: EncoderEngine,
        audioMode: HlsAudioMode,
        forceAlignedKeyframesOnSource: Boolean,
    ): OutputSizeEstimate {
        val allowed = availableQualities.toSet()
        val perQuality = availableQualities.associateWith { q ->
            estimateTier(probe, q, encodePreset, encoderEngine, forceAlignedKeyframesOnSource)
        }

        val activeMp4 = mp4Qualities.intersect(allowed)
        val mp4Total = activeMp4.fold(OutputSizeRange.ZERO) { acc, q ->
            acc + (perQuality[q] ?: OutputSizeRange.ZERO)
        }

        val activeHls = if (exportHlsZip) hlsQualities.intersect(allowed) else emptySet()
        val hlsZip = if (activeHls.isEmpty()) {
            OutputSizeRange.ZERO
        } else {
            val useDemuxed = audioMode == HlsAudioMode.DEMUXED && probe.hasAudio
            val durationSec = probe.durationSeconds
            val rawVideoAndAudio = if (useDemuxed) {
                var sumMin = 0L
                var sumMax = 0L
                var maxAudioKbps = 64.0
                for (q in activeHls) {
                    val range = perQuality[q] ?: continue
                    val audioBytes = ((q.audioBitrateKbps * 1000.0 / 8.0) * durationSec).roundToLong()
                    sumMin += (range.minBytes - audioBytes).coerceAtLeast(range.minBytes / 2L)
                    sumMax += (range.maxBytes - audioBytes).coerceAtLeast(range.maxBytes / 2L)
                    maxAudioKbps = maxOf(maxAudioKbps, q.audioBitrateKbps.toDouble())
                }
                val sharedAudioBytes = ((maxAudioKbps * 1000.0 / 8.0) * durationSec).roundToLong()
                OutputSizeRange(sumMin + sharedAudioBytes, sumMax + sharedAudioBytes)
            } else {
                activeHls.fold(OutputSizeRange.ZERO) { acc, q ->
                    acc + (perQuality[q] ?: OutputSizeRange.ZERO)
                }
            }
            OutputSizeRange(
                minBytes = (rawVideoAndAudio.minBytes * HLS_TS_OVERHEAD_MIN).roundToLong(),
                maxBytes = (rawVideoAndAudio.maxBytes * HLS_TS_OVERHEAD_MAX).roundToLong(),
            )
        }

        return OutputSizeEstimate(
            perQuality = perQuality,
            mp4Total = mp4Total,
            hlsZip = hlsZip,
            grandTotal = mp4Total + hlsZip,
        )
    }

    fun estimateMergedSize(
        compatibility: MergeCompatibility,
        encodePreset: EncodePreset,
        encoderEngine: EncoderEngine,
    ): OutputSizeRange {
        if (compatibility.canStreamCopy) {
            val min = (compatibility.totalInputBytes * 0.98).roundToLong().coerceAtLeast(1024L)
            val max = (compatibility.totalInputBytes * 1.03).roundToLong().coerceAtLeast(min)
            return OutputSizeRange(min, max)
        }
        val tier = VideoProbeResult.classifyTier(compatibility.targetWidth, compatibility.targetHeight)
        val durationSec = (compatibility.totalDurationMs / 1000.0).coerceAtLeast(0.001)
        val dummyProbe = VideoProbeResult(
            filePath = "",
            fileSizeBytes = compatibility.totalInputBytes,
            durationMs = compatibility.totalDurationMs,
            storedWidth = compatibility.targetWidth,
            storedHeight = compatibility.targetHeight,
            rotationDegrees = 0,
            frameRate = compatibility.targetFps.toDouble(),
            videoCodec = "hevc", // Force re-encode branch
            videoProfile = null,
            videoLevel = null,
            pixelFormat = "yuv420p",
            videoBitrateBps = null,
            hasAudio = compatibility.includeAudio,
            audioCodec = if (compatibility.includeAudio) "aac" else null,
            audioProfile = null,
            audioSampleRate = 48000,
            audioChannels = 2,
            audioBitrateBps = null,
            detectedTier = tier,
        )
        return estimateTier(
            probe = dummyProbe,
            quality = tier,
            encodePreset = encodePreset,
            encoderEngine = encoderEngine,
            forceAlignedKeyframesOnSource = true,
        )
    }
}
