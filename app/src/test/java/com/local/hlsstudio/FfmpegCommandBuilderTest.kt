package com.local.hlsstudio

import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.QualityPreset
import com.local.hlsstudio.data.model.SegmentDuration
import com.local.hlsstudio.data.model.VideoProbeResult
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
        videoProfile = "Main",
        videoLevel = 31,
        pixelFormat = pixFmt,
        videoBitrateBps = 1_200_000L,
        hasAudio = hasAudio,
        audioCodec = audioCodec,
        audioProfile = if (hasAudio) "LC" else null,
        audioSampleRate = audioSampleRate,
        audioChannels = if (hasAudio) 2 else null,
        audioBitrateBps = if (hasAudio) 128_000L else null,
    )

    @Test
    fun landscape720p_streamCopiesWhenToggleOff() {
        val probe = baseProbe()
        val cmd = FfmpegCommandBuilder.buildMp4Command(
            inputPath = "/cache/in.mp4",
            outputPath = "/cache/out_720p.mp4",
            probe = probe,
            quality = QualityPreset.P720,
            encodePreset = EncodePreset.ULTRAFAST,
            forceAlignedKeyframes720p = false,
        )
        assertTrue(cmd.contains("-c"))
        assertTrue(cmd.contains("copy"))
        assertTrue(cmd.contains("+faststart"))
        assertFalse(cmd.contains("libx264"))
    }

    @Test
    fun landscape720p_reencodesWhenAlignedKeyframesForced() {
        val probe = baseProbe(fps = 29.97)
        val cmd = FfmpegCommandBuilder.buildMp4Command(
            inputPath = "/cache/in.mp4",
            outputPath = "/cache/out_720p.mp4",
            probe = probe,
            quality = QualityPreset.P720,
            encodePreset = EncodePreset.VERYFAST,
            forceAlignedKeyframes720p = true,
        )
        assertTrue(cmd.contains("libx264"))
        assertTrue(cmd.contains("veryfast"))
        assertTrue(cmd.contains("24"))
        assertTrue(cmd.contains("3000k"))
        assertTrue(cmd.contains("4200k"))
        assertTrue(cmd.contains("60")) // 29.97 * 2 rounded
        assertTrue(cmd.contains("-sc_threshold"))
        assertFalse(cmd.contains("-vf")) // native 720p, no scale
    }

    @Test
    fun rotatedPortraitVideo_scalesWidthNotHeight() {
        val probe = baseProbe(storedWidth = 1280, storedHeight = 720, rotation = 90)
        assertTrue(probe.isPortrait)
        assertEquals(720, probe.displayWidth)
        assertEquals(1280, probe.displayHeight)
        assertEquals("scale=480:-2", FfmpegCommandBuilder.buildScaleFilter(probe, QualityPreset.P480))
        assertEquals("scale=360:-2", FfmpegCommandBuilder.buildScaleFilter(probe, QualityPreset.P360))
    }

    @Test
    fun landscapeVideo_scalesHeightNotWidth() {
        val probe = baseProbe(storedWidth = 1280, storedHeight = 720, rotation = 0)
        assertEquals("scale=-2:480", FfmpegCommandBuilder.buildScaleFilter(probe, QualityPreset.P480))
        assertEquals("scale=-2:360", FfmpegCommandBuilder.buildScaleFilter(probe, QualityPreset.P360))
    }

    @Test
    fun smallerThan480pInput_blocksUpscaleAndOmitsScaleFilter() {
        val probe = baseProbe(storedWidth = 640, storedHeight = 360)
        assertTrue(FfmpegCommandBuilder.isUpscaleBlocked(probe, QualityPreset.P480))
        assertFalse(FfmpegCommandBuilder.isUpscaleBlocked(probe, QualityPreset.P360))
        assertFalse(FfmpegCommandBuilder.isUpscaleBlocked(probe, QualityPreset.P720))
        assertNull(FfmpegCommandBuilder.buildScaleFilter(probe, QualityPreset.P720))
    }

    @Test
    fun videoWithoutAudio_omitsAudioEncodingAndUsesAn() {
        val probe = baseProbe(hasAudio = false, audioCodec = null, audioSampleRate = null)
        val mp4Cmd = FfmpegCommandBuilder.buildMp4Command(
            inputPath = "/cache/in.mp4",
            outputPath = "/cache/out_360p.mp4",
            probe = probe,
            quality = QualityPreset.P360,
            encodePreset = EncodePreset.ULTRAFAST,
            forceAlignedKeyframes720p = false,
        )
        assertFalse(mp4Cmd.contains("0:a:0"))
        assertFalse(mp4Cmd.contains("aac"))
        assertTrue(mp4Cmd.contains("-an"))

        val hlsCmd = FfmpegCommandBuilder.buildHlsSliceCommand(
            inputMp4Path = "/cache/out_360p.mp4",
            renditionDir = File("/cache/hls/360p"),
            segmentDuration = SegmentDuration.SIX,
            hasAudio = false,
        )
        assertFalse(hlsCmd.contains("0:a:0"))
        assertTrue(hlsCmd.contains("-an"))
        assertTrue(hlsCmd.contains("independent_segments"))
        assertTrue(hlsCmd.contains("6"))
    }
}
