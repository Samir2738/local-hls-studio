package com.local.hlsstudio.media

import com.local.hlsstudio.data.model.QualityPreset
import com.local.hlsstudio.data.model.VideoProbeResult
import java.io.File
import java.util.Locale
import kotlin.math.roundToLong

data class HlsRenditionSpec(
    val quality: QualityPreset,
    val folderName: String,
    val mp4SizeBytes: Long,
    val probedOutput: VideoProbeResult,
)

/**
 * Generates a portable relative-path master.m3u8 suitable for CDNs, Cloudflare R2,
 * static web servers, Safari, hls.js, and AndroidX Media3 ExoPlayer.
 */
object HlsManifestGenerator {

    fun buildMasterPlaylist(renditions: List<HlsRenditionSpec>): String {
        require(renditions.isNotEmpty()) { "At least one HLS rendition is required." }

        val computed = renditions.map { spec ->
            val probe = spec.probedOutput
            val durationSec = probe.durationSeconds
            val avgBandwidth = ((spec.mp4SizeBytes * 8.0) / durationSec)
                .roundToLong()
                .coerceAtLeast(64_000L)
            val configuredPeak = (spec.quality.maxRateKbps +
                if (probe.hasAudio) spec.quality.audioBitrateKbps else 0) * 1000L
            // RFC 8216 requires BANDWIDTH >= AVERAGE-BANDWIDTH (especially if 720p was stream-copied).
            val peakBandwidth = maxOf(avgBandwidth, configuredPeak)
            val codecs = VideoProbeHelper.buildRfc6381Codecs(probe)
            val frameRateFormatted = String.format(Locale.US, "%.3f", probe.frameRate)
                .trimEnd('0')
                .trimEnd('.')
                .ifEmpty { "30" }

            ComputedVariant(
                spec = spec,
                avgBandwidth = avgBandwidth,
                peakBandwidth = peakBandwidth,
                resolution = "${probe.displayWidth}x${probe.displayHeight}",
                frameRate = frameRateFormatted,
                codecs = codecs,
            )
        }.sortedBy { it.avgBandwidth }

        return buildString {
            append("#EXTM3U\n")
            append("#EXT-X-VERSION:6\n")
            append("#EXT-X-INDEPENDENT-SEGMENTS\n")
            for (variant in computed) {
                append('\n')
                append("#EXT-X-STREAM-INF:")
                append("BANDWIDTH=").append(variant.peakBandwidth)
                append(",AVERAGE-BANDWIDTH=").append(variant.avgBandwidth)
                append(",RESOLUTION=").append(variant.resolution)
                append(",FRAME-RATE=").append(variant.frameRate)
                append(",CODECS=\"").append(variant.codecs).append('"')
                append('\n')
                append(variant.spec.folderName).append("/index.m3u8\n")
            }
        }
    }

    fun writeMasterPlaylist(hlsRootDir: File, renditions: List<HlsRenditionSpec>): File {
        val content = buildMasterPlaylist(renditions)
        val outFile = File(hlsRootDir, "master.m3u8")
        outFile.writeText(content, Charsets.UTF_8)
        return outFile
    }

    private data class ComputedVariant(
        val spec: HlsRenditionSpec,
        val avgBandwidth: Long,
        val peakBandwidth: Long,
        val resolution: String,
        val frameRate: String,
        val codecs: String,
    )
}
