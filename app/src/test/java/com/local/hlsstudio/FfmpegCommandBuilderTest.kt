package com.local.hlsstudio

import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.data.model.VideoQuality
import com.local.hlsstudio.media.FfmpegCommandBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FfmpegCommandBuilderTest {

    private fun baseProbe(
        storedWidth: Int = 1280,
        storedHeight: Int = 720,
        rotation: Int = 0,
        fps: Double = 30.0,
        videoCodec: String = "h264",
        pixFmt: String = "yuv420p",
        hasAudio: Boolean = true,
        audioCodec: String? = "aac",
        audioSampleRate: Int? = 48000,
    ) = VideoProbeResult(
        filePath = "/cache/input.mp4",
        fileSizeBytes = 10_000_000L,
        durationMs = 60_000L,
        storedWidth = storedWidth,
        storedHeight = storedHeight,
        rotationDegrees = rotation,
        frameRate = fps,
        videoCodec = videoCodec,
        videoProfile = "High",
        videoLevel = null,
        pixelFormat = pixFmt,
        videoBitrateBps = 2_000_000L,
        hasAudio = hasAudio,
        audioCodec = audioCodec,
        audioProfile = if (hasAudio) "LC" else null,
        audioSampleRate = audioSampleRate,
        audioChannels = if (hasAudio) 2 else null,
        audioBitrateBps = if (hasAudio) 128_000L else null,
    )

    @Test
    fun classifiesLandscapePortraitUltrawideAndDci4kAccurately() {
        assertEquals(VideoQuality.UHD_4K, VideoProbeResult.classifyTier(3840, 2160))
        assertEquals(VideoQuality.UHD_4K, VideoProbeResult.classifyTier(4096, 2160))
        assertEquals(VideoQuality.QHD_1440, VideoProbeResult.classifyTier(2560, 1440))
        assertEquals(VideoQuality.FHD_1080, VideoProbeResult.classifyTier(1080, 1920))
        assertEquals(VideoQuality.FHD_1080, VideoProbeResult.classifyTier(1920, 800))
        assertEquals(VideoQuality.HD_720, VideoProbeResult.classifyTier(1280, 720))
        assertEquals(VideoQuality.SD_480, VideoProbeResult.classifyTier(854, 480))
        assertEquals(VideoQuality.SD_360, VideoProbeResult.classifyTier(640, 360))
        assertEquals(VideoQuality.SD_240, VideoProbeResult.classifyTier(400, 240))
    }

    @Test
    fun filtersAvailableQualitiesAndSmartDefaults() {
        assertEquals(
            listOf(VideoQuality.SD_360, VideoQuality.SD_480, VideoQuality.HD_720, VideoQuality.FHD_1080, VideoQuality.QHD_1440, VideoQuality.UHD_4K),
            VideoQuality.availableFor(VideoQuality.UHD_4K),
        )
        assertEquals(
            setOf(VideoQuality.UHD_4K, VideoQuality.FHD_1080, VideoQuality.HD_720, VideoQuality.SD_480, VideoQuality.SD_360),
            VideoQuality.defaultSelectionFor(VideoQuality.UHD_4K),
        )
        assertEquals(
            listOf(VideoQuality.SD_360, VideoQuality.SD_480, VideoQuality.HD_720, VideoQuality.FHD_1080),
            VideoQuality.availableFor(VideoQuality.FHD_1080),
        )
        assertEquals(
            listOf(VideoQuality.SD_360, VideoQuality.SD_480),
            VideoQuality.availableFor(VideoQuality.SD_480),
        )
        assertEquals(
            listOf(VideoQuality.SD_240),
            VideoQuality.availableFor(VideoQuality.SD_240),
        )
    }

    @Test
    fun dynamicTopTierStreamCopyWorksFor4k1080pAnd480p() {
        val p4k = baseProbe(storedWidth = 3840, storedHeight = 2160)
        assertTrue(FfmpegCommandBuilder.canStreamCopyTier(p4k, VideoQuality.UHD_4K, false))
        assertFalse(FfmpegCommandBuilder.canStreamCopyTier(p4k, VideoQuality.FHD_1080, false))
        assertFalse(FfmpegCommandBuilder.canStreamCopyTier(p4k, VideoQuality.UHD_4K, true))

        val p480 = baseProbe(storedWidth = 854, storedHeight = 480)
        assertTrue(FfmpegCommandBuilder.canStreamCopyTier(p480, VideoQuality.SD_480, false))
        val cmd = FfmpegCommandBuilder.buildMp4Command(
            "/cache/in.mp4", "/cache/out.mp4", p480, VideoQuality.SD_480, EncodePreset.ULTRAFAST, false,
        )
        assertTrue(cmd.contains("-c") && cmd.contains("copy"))
        assertFalse(cmd.contains("libx264"))
    }

    @Test
    fun highResSoftwareEncodingApplies4gbRamCapsAndLevels() {
        val p4k60 = baseProbe(storedWidth = 3840, storedHeight = 2160, fps = 60.0, videoCodec = "hevc", pixFmt = "yuv420p10le")
        val cmd4k = FfmpegCommandBuilder.buildMp4Command(
            "/cache/in.mp4", "/cache/out_2160p.mp4", p4k60, VideoQuality.UHD_4K, EncodePreset.VERYFAST, false,
        )
        assertTrue(cmd4k.contains("libx264"))
        assertTrue(cmd4k.contains("5.2"))
        assertTrue(cmd4k.contains("14000k"))
        assertTrue(cmd4k.contains("20000k"))
        assertTrue(cmd4k.contains("192k"))
        assertTrue(cmd4k.contains("yuv420p"))
        assertTrue(cmd4k.contains("-threads") && cmd4k.contains("2"))
        assertTrue(cmd4k.contains("rc-lookahead=10:ref=2"))

        val cmd1080 = FfmpegCommandBuilder.buildMp4Command(
            "/cache/in.mp4", "/cache/out_1080p.mp4", p4k60, VideoQuality.FHD_1080, EncodePreset.VERYFAST, false,
        )
        assertTrue(cmd1080.contains("4.2"))
        assertTrue(cmd1080.contains("-threads") && cmd1080.contains("4"))
        assertTrue(cmd1080.contains("rc-lookahead=15"))
    }

    @Test
    fun buildsNoUpscaleFilterForLandscapeAndPortraitAndOriginal() {
        val land = baseProbe(storedWidth = 1920, storedHeight = 1080)
        assertEquals(
            "scale='min(iw,1280)':'min(ih,720)':force_original_aspect_ratio=decrease:force_divisible_by=2",
            FfmpegCommandBuilder.buildScaleFilter(land, VideoQuality.HD_720),
        )
        val port = baseProbe(storedWidth = 1920, storedHeight = 1080, rotation = 90)
        assertEquals(
            "scale='min(iw,720)':'min(ih,1280)':force_original_aspect_ratio=decrease:force_divisible_by=2",
            FfmpegCommandBuilder.buildScaleFilter(port, VideoQuality.HD_720),
        )
        assertNull(FfmpegCommandBuilder.buildScaleFilter(land, VideoQuality.SD_240))
    }

    @Test
    fun buildsHardwareMediaCodecCommandAndDynamicStorageCheck() {
        val p4k = baseProbe(storedWidth = 3840, storedHeight = 2160, videoCodec = "hevc")
        val hwCmd = FfmpegCommandBuilder.buildMp4Command(
            "/cache/in.mp4", "/cache/out.mp4", p4k, VideoQuality.UHD_4K, EncodePreset.ULTRAFAST, false, useHardwareEncoder = true,
        )
        assertTrue(hwCmd.contains("h264_mediacodec"))
        assertFalse(hwCmd.contains("-crf"))
        assertTrue(hwCmd.contains("9800k"))

        // 4K HEVC re-encode -> 4x storage; 1080p only -> 3x storage
        assertEquals(
            40_000_000L,
            FfmpegCommandBuilder.computeRequiredStorageBytes(p4k, listOf(VideoQuality.UHD_4K, VideoQuality.FHD_1080), false),
        )
        assertEquals(
            30_000_000L,
            FfmpegCommandBuilder.computeRequiredStorageBytes(p4k, listOf(VideoQuality.FHD_1080, VideoQuality.HD_720), false),
        )
    }

    @Test
    fun flatHlsSlice_muxedAndDemuxedCommandsStartAt1() {
        val root = File("/cache/hls")
        val muxed = FfmpegCommandBuilder.buildHlsSliceCommand(
            "/cache/vid_2160p.mp4", root, 1, SegmentDuration.SIX, includeAudio = true, zeroPadSegments = true,
        )
        assertTrue(muxed.contains("-start_number") && muxed.contains("1"))
        assertTrue(muxed.last().endsWith("/playlist-1.m3u8"))
        assertTrue(muxed.any { it.endsWith("/segment-1-%03d.ts") })

        val audio = FfmpegCommandBuilder.buildHlsAudioOnlySliceCommand(
            "/cache/vid_2160p.mp4", root, 1, SegmentDuration.SIX, zeroPadSegments = false,
        )
        assertTrue(audio.contains("-vn"))
        assertTrue(audio.any { it.endsWith("/segment-1-%d.ts") })
    }
}
