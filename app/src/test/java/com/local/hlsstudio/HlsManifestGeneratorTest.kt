package com.local.hlsstudio

import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.data.model.VideoQuality
import com.local.hlsstudio.media.HlsManifestGenerator
import com.local.hlsstudio.media.HlsRenditionSpec
import com.local.hlsstudio.media.VideoProbeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsManifestGeneratorTest {

    private fun probe(
        w: Int,
        h: Int,
        hasAudio: Boolean,
        fps: Double = 30.0,
        profile: String = "High",
        level: Int? = null,
    ) = VideoProbeResult(
        filePath = "/tmp/x.mp4",
        fileSizeBytes = 5_000_000L,
        durationMs = 100_000L,
        storedWidth = w,
        storedHeight = h,
        rotationDegrees = 0,
        frameRate = fps,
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
    fun emitsAccurateRfc6381CodecLevelsUpTo4k60() {
        assertEquals("avc1.64001e,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(640, 360, true), VideoQuality.SD_360))
        assertEquals("avc1.64001e,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(854, 480, true), VideoQuality.SD_480))
        assertEquals("avc1.64001f,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(1280, 720, true, 30.0), VideoQuality.HD_720))
        assertEquals("avc1.640020,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(1280, 720, true, 60.0), VideoQuality.HD_720))
        assertEquals("avc1.640029,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(1920, 1080, true, 30.0), VideoQuality.FHD_1080))
        assertEquals("avc1.64002a,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(1920, 1080, true, 60.0), VideoQuality.FHD_1080))
        assertEquals("avc1.640032,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(2560, 1440, true, 30.0), VideoQuality.QHD_1440))
        assertEquals("avc1.640033,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(3840, 2160, true, 30.0), VideoQuality.UHD_4K))
        assertEquals("avc1.640034,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(probe(3840, 2160, true, 60.0), VideoQuality.UHD_4K))
    }

    @Test
    fun generatesFlat4kMasterPlaylistOrderedHighestToLowest() {
        val manifest = HlsManifestGenerator.buildMasterPlaylist(
            listOf(
                HlsRenditionSpec(VideoQuality.UHD_4K, 1, "playlist-1.m3u8", 120_000_000L, probe(3840, 2160, true, 60.0)),
                HlsRenditionSpec(VideoQuality.QHD_1440, 2, "playlist-2.m3u8", 75_000_000L, probe(2560, 1440, true, 30.0)),
                HlsRenditionSpec(VideoQuality.FHD_1080, 3, "playlist-3.m3u8", 40_000_000L, probe(1920, 1080, true, 30.0)),
                HlsRenditionSpec(VideoQuality.HD_720, 4, "playlist-4.m3u8", 22_000_000L, probe(1280, 720, true, 30.0)),
            ),
        )
        assertTrue(manifest.startsWith("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-INDEPENDENT-SEGMENTS"))
        assertTrue(manifest.contains("CODECS=\"avc1.640034,mp4a.40.2\""))
        assertTrue(manifest.contains("CODECS=\"avc1.640032,mp4a.40.2\""))
        assertTrue(manifest.contains("CODECS=\"avc1.640029,mp4a.40.2\""))
        assertTrue(manifest.contains("CODECS=\"avc1.64001f,mp4a.40.2\""))
        assertTrue(manifest.indexOf("playlist-1.m3u8") < manifest.indexOf("playlist-4.m3u8"))
        assertFalse(manifest.contains("/"))
    }

    @Test
    fun generatesDemuxedMasterPlaylistWithAudioMediaGroup() {
        val manifest = HlsManifestGenerator.buildMasterPlaylist(
            renditions = listOf(
                HlsRenditionSpec(VideoQuality.UHD_4K, 2, "playlist-2.m3u8", 110_000_000L, probe(3840, 2160, false, 30.0)),
            ),
            demuxedAudioPlaylistFileName = "playlist-1.m3u8",
            demuxedAudioCodecCode = "mp4a.40.2",
        )
        assertTrue(manifest.contains("URI=\"playlist-1.m3u8\""))
        assertTrue(manifest.contains("CODECS=\"avc1.640033,mp4a.40.2\",AUDIO=\"audio\""))
    }

    @Test
    fun buildsDynamicZipPreviewTreeUpTo4k() {
        val tree = HlsManifestGenerator.buildZipPreviewLines(
            outputId = "vid-4k",
            selectedQualities = setOf(VideoQuality.SD_360, VideoQuality.FHD_1080, VideoQuality.UHD_4K),
            hasAudio = true,
            audioMode = HlsAudioMode.MUXED,
            zeroPadSegments = true,
        )
        assertEquals("vid-4k_hls.zip", tree.first())
        assertTrue(tree.any { it.contains("playlist-1.m3u8") && it.contains("4K muxed") })
        assertTrue(tree.any { it.contains("playlist-2.m3u8") && it.contains("1080p muxed") })
        assertTrue(tree.any { it.contains("playlist-3.m3u8") && it.contains("360p muxed") })
    }
}
