package com.local.hlsstudio.media

import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.data.model.VideoQuality
import java.io.File
import java.util.Locale
import kotlin.math.roundToLong

data class HlsRenditionSpec(
    val quality: VideoQuality,
    val playlistIndex: Int,
    val playlistFileName: String,
    val mp4SizeBytes: Long,
    val probedOutput: VideoProbeResult,
)

/**
 * Generates portable, strictly flat relative-path manifests (master.m3u8 and playlist-N.m3u8)
 * compatible with AndroidX Media3 ExoPlayer, Safari/iOS HLS, and hls.js.
 */
object HlsManifestGenerator {

    fun buildMasterPlaylist(
        renditions: List<HlsRenditionSpec>,
        demuxedAudioPlaylistFileName: String? = null,
        demuxedAudioCodecCode: String = "mp4a.40.2",
    ): String {
        require(renditions.isNotEmpty()) { "At least one HLS rendition is required." }

        val ordered = renditions.sortedBy { it.playlistIndex }

        return buildString {
            append("#EXTM3U\n")
            append("#EXT-X-VERSION:3\n")
            append("#EXT-X-INDEPENDENT-SEGMENTS\n")

            if (!demuxedAudioPlaylistFileName.isNullOrBlank()) {
                append('\n')
                append("#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"audio\",NAME=\"Default\",DEFAULT=YES,AUTOSELECT=YES,URI=\"")
                append(demuxedAudioPlaylistFileName)
                append("\"\n")
            }

            for (spec in ordered) {
                val probe = spec.probedOutput
                val durationSec = probe.durationSeconds
                val avgBandwidth = ((spec.mp4SizeBytes * 8.0) / durationSec)
                    .roundToLong()
                    .coerceAtLeast(64_000L)
                val configuredPeak = (spec.quality.maxRateKbps +
                    if (probe.hasAudio) spec.quality.audioBitrateKbps else 0) * 1000L
                val peakBandwidth = maxOf(avgBandwidth, configuredPeak)

                val rawCodecs = VideoProbeHelper.buildRfc6381Codecs(probe, fallbackQuality = spec.quality)
                val codecs = if (!demuxedAudioPlaylistFileName.isNullOrBlank() && !rawCodecs.contains(",")) {
                    "$rawCodecs,$demuxedAudioCodecCode"
                } else {
                    rawCodecs
                }

                val frameRateFormatted = String.format(Locale.US, "%.3f", probe.frameRate)
                    .trimEnd('0')
                    .trimEnd('.')
                    .ifEmpty { "30" }

                append('\n')
                append("#EXT-X-STREAM-INF:")
                append("BANDWIDTH=").append(peakBandwidth)
                append(",AVERAGE-BANDWIDTH=").append(avgBandwidth)
                append(",RESOLUTION=").append(probe.displayWidth).append('x').append(probe.displayHeight)
                append(",FRAME-RATE=").append(frameRateFormatted)
                append(",CODECS=\"").append(codecs).append('"')
                if (!demuxedAudioPlaylistFileName.isNullOrBlank()) {
                    append(",AUDIO=\"audio\"")
                }
                append('\n')
                append(spec.playlistFileName).append('\n')
            }
        }
    }

    fun writeMasterPlaylist(
        hlsRootDir: File,
        renditions: List<HlsRenditionSpec>,
        demuxedAudioPlaylistFileName: String? = null,
        demuxedAudioCodecCode: String = "mp4a.40.2",
    ): File {
        val content = buildMasterPlaylist(renditions, demuxedAudioPlaylistFileName, demuxedAudioCodecCode)
        val outFile = File(hlsRootDir, "master.m3u8")
        outFile.writeText(content, Charsets.UTF_8)
        return outFile
    }

    fun normalizeMediaPlaylistContent(rawContent: String): String {
        val lines = rawContent.replace("\r\n", "\n").replace("\r", "\n").lines()
        val bodyLines = mutableListOf<String>()
        var hasTargetDuration = false

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            when {
                trimmed.startsWith("#EXTM3U") -> Unit
                trimmed.startsWith("#EXT-X-VERSION:") -> Unit
                trimmed == "#EXT-X-INDEPENDENT-SEGMENTS" -> Unit
                trimmed.startsWith("#EXT-X-TARGETDURATION:") -> {
                    hasTargetDuration = true
                    bodyLines.add(trimmed)
                }
                trimmed.startsWith("#") -> bodyLines.add(trimmed)
                else -> {
                    val bareName = trimmed.substringAfterLast('/').substringAfterLast('\\')
                    bodyLines.add(bareName)
                }
            }
        }

        return buildString {
            append("#EXTM3U\n")
            append("#EXT-X-VERSION:3\n")
            append("#EXT-X-INDEPENDENT-SEGMENTS\n")
            if (!hasTargetDuration && bodyLines.none { it.startsWith("#EXT-X-TARGETDURATION:") }) {
                append("#EXT-X-TARGETDURATION:6\n")
            }
            for (b in bodyLines) {
                append(b).append('\n')
            }
        }
    }

    fun normalizeMediaPlaylistFile(playlistFile: File) {
        if (!playlistFile.exists()) return
        val normalized = normalizeMediaPlaylistContent(playlistFile.readText(Charsets.UTF_8))
        playlistFile.writeText(normalized, Charsets.UTF_8)
    }

    fun buildZipPreviewLines(
        outputId: String,
        selectedQualities: Set<VideoQuality>,
        hasAudio: Boolean,
        audioMode: HlsAudioMode,
        zeroPadSegments: Boolean,
    ): List<String> {
        val ordered = selectedQualities.sortedByDescending { it.rank }
        val useDemuxed = audioMode == HlsAudioMode.DEMUXED && hasAudio && ordered.isNotEmpty()
        val seg1 = if (zeroPadSegments) "001" else "1"
        val seg2 = if (zeroPadSegments) "002" else "2"

        val lines = mutableListOf<String>()
        lines.add("${outputId}_hls.zip")

        if (ordered.isEmpty()) {
            lines.add("└── (select at least one rendition)")
            return lines
        }

        val entries = mutableListOf<Pair<String, String>>()
        entries.add("master.m3u8" to "adaptive manifest")

        var nextIndex = 1
        if (useDemuxed) {
            entries.add("playlist-$nextIndex.m3u8" to "audio track (AAC)")
            nextIndex++
        }
        val videoStartIndex = nextIndex
        for (q in ordered) {
            val note = if (useDemuxed) "${q.label} video-only" else "${q.label} muxed"
            entries.add("playlist-$nextIndex.m3u8" to note)
            nextIndex++
        }

        if (useDemuxed) {
            entries.add("segment-1-$seg1.ts" to "audio chunk")
            entries.add("segment-1-$seg2.ts" to "...")
        }
        ordered.forEachIndexed { idx, q ->
            val pIdx = videoStartIndex + idx
            entries.add("segment-$pIdx-$seg1.ts" to "${q.label} chunk")
            entries.add("segment-$pIdx-$seg2.ts" to "...")
        }

        entries.forEachIndexed { idx, (name, note) ->
            val branch = if (idx == entries.lastIndex) "└──" else "├──"
            lines.add("$branch $name   ($note)")
        }
        return lines
    }
}
