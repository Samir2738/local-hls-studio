package com.local.hlsstudio

import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.QualityPreset
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.media.HlsManifestGenerator
import com.local.hlsstudio.media.HlsRenditionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsManifestGeneratorTest {

    private fun probe(w: Int, h: Int, hasAudio: Boolean, profile: String = "High", level: Int = 31) =
        VideoProbeResult(
            filePath = "/tmp/x.mp4",
            fileSizeBytes = 5_000_000L,
            durationMs = 100_000L,
            storedWidth = w,
            storedHeight = h,
            rotationDegrees = 0,
            frameRate = 30.0,
            videoCodec = "h264",
            videoProfile = profile,
            videoLevel = level,
            pixelFormat = "yuv420p",
            videoBitrateBps = null,
            hasAudio = hasAudio,
            audioCodec = if (hasAudio) "aac" else null,
            audioProfile = if (hasAudio) "LC" else null,
            audioSampleRate = if (hasAudio) 48000 else null,
            audioChannels = if (hasAudio) 2 else null,
            audioBitrateBps = null,
        )

    @Test
    fun generatesFlatMuxedMasterPlaylistVersion3OrderedByPlaylistIndex() {
        val manifest = HlsManifestGenerator.buildMasterPlaylist(
            listOf(
                HlsRenditionSpec(QualityPreset.P720, 1, "playlist-1.m3u8", 22_000_000L, probe(1280, 720, true, "High", 31)),
                HlsRenditionSpec(QualityPreset.P480, 2, "playlist-2.m3u8", 11_000_000L, probe(854, 480, true, "Constrained Baseline", 31)),
                HlsRenditionSpec(QualityPreset.P360, 3, "playlist-3.m3u8", 5_500_000L, probe(640, 360, true, "Constrained Baseline", 30)),
            ),
        )
        assertTrue(manifest.startsWith("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-INDEPENDENT-SEGMENTS"))
        assertTrue(manifest.contains("playlist-1.m3u8"))
        assertTrue(manifest.contains("playlist-2.m3u8"))
        assertTrue(manifest.contains("playlist-3.m3u8"))
        assertFalse(manifest.contains("/"))
        assertTrue(manifest.indexOf("playlist-1.m3u8") < manifest.indexOf("playlist-2.m3u8"))
        assertTrue(manifest.indexOf("playlist-2.m3u8") < manifest.indexOf("playlist-3.m3u8"))
        assertTrue(manifest.contains("AVERAGE-BANDWIDTH=1760000"))
        assertTrue(manifest.contains("CODECS=\"avc1.64001f,mp4a.40.2\""))
        println("=== SAMPLE MUXED master.m3u8 ===\n$manifest")
    }

    @Test
    fun generatesDemuxedMasterPlaylistWithAudioMediaGroup() {
        val manifest = HlsManifestGenerator.buildMasterPlaylist(
            renditions = listOf(
                HlsRenditionSpec(QualityPreset.P720, 2, "playlist-2.m3u8", 20_000_000L, probe(1280, 720, false, "High", 31)),
                HlsRenditionSpec(QualityPreset.P480, 3, "playlist-3.m3u8", 10_000_000L, probe(854, 480, false, "Main", 31)),
            ),
            demuxedAudioPlaylistFileName = "playlist-1.m3u8",
            demuxedAudioCodecCode = "mp4a.40.2",
        )
        assertTrue(
            manifest.contains(
                "#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"audio\",NAME=\"Default\",DEFAULT=YES,AUTOSELECT=YES,URI=\"playlist-1.m3u8\"",
            ),
        )
        assertTrue(manifest.contains("CODECS=\"avc1.64001f,mp4a.40.2\",AUDIO=\"audio\""))
        assertTrue(manifest.contains("playlist-2.m3u8"))
        assertTrue(manifest.contains("playlist-3.m3u8"))
    }

    @Test
    fun normalizesMediaPlaylistHeaderAndStripsSubfolderPrefixes() {
        val raw = """
            #EXTM3U
            #EXT-X-VERSION:6
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:1
            #EXT-X-PLAYLIST-TYPE:VOD
            #EXT-X-INDEPENDENT-SEGMENTS
            #EXTINF:6.000000,
            /data/user/0/com.local.hlsstudio/cache/work/abc/hls/segment-1-001.ts
            #EXTINF:6.000000,
            segment-1-002.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        val normalized = HlsManifestGenerator.normalizeMediaPlaylistContent(raw)
        assertTrue(normalized.startsWith("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-INDEPENDENT-SEGMENTS\n"))
        assertFalse(normalized.contains("/data/user/"))
        assertTrue(normalized.contains("\nsegment-1-001.ts\n"))
        assertEquals(1, Regex("#EXT-X-VERSION:").findAll(normalized).count())
        println("=== SAMPLE NORMALIZED playlist-1.m3u8 ===\n$normalized")
    }

    @Test
    fun buildsDynamicZipPreviewTreeForMuxedAndDemuxedModes() {
        val muxed = HlsManifestGenerator.buildZipPreviewLines(
            outputId = "vid-1",
            selectedQualities = setOf(QualityPreset.P360, QualityPreset.P720),
            hasAudio = true,
            audioMode = HlsAudioMode.MUXED,
            zeroPadSegments = true,
        )
        assertTrue(muxed.first() == "vid-1_hls.zip")
        assertTrue(muxed.any { it.contains("playlist-1.m3u8") && it.contains("720p muxed") })
        assertTrue(muxed.any { it.contains("playlist-2.m3u8") && it.contains("360p muxed") })
        assertTrue(muxed.any { it.contains("segment-1-001.ts") })

        val demuxed = HlsManifestGenerator.buildZipPreviewLines(
            outputId = "vid-1",
            selectedQualities = setOf(QualityPreset.P720),
            hasAudio = true,
            audioMode = HlsAudioMode.DEMUXED,
            zeroPadSegments = false,
        )
        assertTrue(demuxed.any { it.contains("playlist-1.m3u8") && it.contains("audio track") })
        assertTrue(demuxed.any { it.contains("playlist-2.m3u8") && it.contains("720p video-only") })
        assertTrue(demuxed.any { it.contains("segment-2-1.ts") })
    }
}
