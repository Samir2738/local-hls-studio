package com.local.hlsstudio

import com.local.hlsstudio.data.model.QualityPreset
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.media.HlsManifestGenerator
import com.local.hlsstudio.media.HlsRenditionSpec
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
    fun generatesRelativeMasterPlaylistSortedByBandwidth() {
        val manifest = HlsManifestGenerator.buildMasterPlaylist(
            listOf(
                HlsRenditionSpec(QualityPreset.P720, "720p", 20_000_000L, probe(1280, 720, true, "High", 31)),
                HlsRenditionSpec(QualityPreset.P360, "360p", 5_000_000L, probe(640, 360, true, "Constrained Baseline", 30)),
            ),
        )
        assertTrue(manifest.startsWith("#EXTM3U\n#EXT-X-VERSION:6\n#EXT-X-INDEPENDENT-SEGMENTS"))
        assertTrue(manifest.contains("RESOLUTION=640x360"))
        assertTrue(manifest.contains("RESOLUTION=1280x720"))
        assertTrue(manifest.contains("CODECS=\"avc1.42c01e,mp4a.40.2\""))
        assertTrue(manifest.contains("CODECS=\"avc1.64001f,mp4a.40.2\""))
        assertTrue(manifest.contains("AVERAGE-BANDWIDTH=400000")) // 5MB * 8 / 100s
        assertTrue(manifest.contains("AVERAGE-BANDWIDTH=1600000")) // 20MB * 8 / 100s
        assertTrue(manifest.indexOf("360p/index.m3u8") < manifest.indexOf("720p/index.m3u8"))
    }

    @Test
    fun omitsAudioCodecWhenNoAudioStream() {
        val manifest = HlsManifestGenerator.buildMasterPlaylist(
            listOf(
                HlsRenditionSpec(QualityPreset.P480, "480p", 10_000_000L, probe(854, 480, false, "Main", 31)),
            ),
        )
        assertTrue(manifest.contains("CODECS=\"avc1.4d401f\""))
        assertFalse(manifest.contains("mp4a"))
    }
}
