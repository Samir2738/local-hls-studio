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
        videoProfile = "High",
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
            outputPath = "/cache/vid-1_720p.mp4",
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
            outputPath = "/cache/vid-1_720p.mp4",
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
        assertTrue(cmd.contains("60"))
        assertFalse(cmd.contains("-vf"))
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
    fun flatHlsSlice_muxedUsesStartNumber1AndZeroPadding() {
        val root = File("/cache/hls")
        val cmd = FfmpegCommandBuilder.buildHlsSliceCommand(
            inputMp4Path = "/cache/vid-1_720p.mp4",
            hlsRootDir = root,
            playlistIndex = 1,
            segmentDuration = SegmentDuration.SIX,
            includeAudio = true,
            zeroPadSegments = true,
        )
        assertTrue(cmd.contains("-start_number"))
        assertTrue(cmd.contains("1"))
        assertTrue(cmd.contains("0:a:0"))
        assertTrue(cmd.contains("copy"))
        assertTrue(cmd.last().endsWith("/playlist-1.m3u8"))
        assertTrue(cmd.any { it.endsWith("/segment-1-%03d.ts") })
    }

    @Test
    fun flatHlsSlice_unpaddedAndAudioOnlyDemuxedCommands() {
        val root = File("/cache/hls")
        val videoOnlyCmd = FfmpegCommandBuilder.buildHlsSliceCommand(
            inputMp4Path = "/cache/vid-1_480p.mp4",
            hlsRootDir = root,
            playlistIndex = 3,
            segmentDuration = SegmentDuration.FOUR,
            includeAudio = false,
            zeroPadSegments = false,
        )
        assertFalse(videoOnlyCmd.contains("0:a:0"))
        assertTrue(videoOnlyCmd.contains("-an"))
        assertTrue(videoOnlyCmd.last().endsWith("/playlist-3.m3u8"))
        assertTrue(videoOnlyCmd.any { it.endsWith("/segment-3-%d.ts") })

        val audioCmd = FfmpegCommandBuilder.buildHlsAudioOnlySliceCommand(
            inputMp4Path = "/cache/vid-1_720p.mp4",
            hlsRootDir = root,
            playlistIndex = 1,
            segmentDuration = SegmentDuration.SIX,
            zeroPadSegments = true,
        )
        assertTrue(audioCmd.contains("0:a:0"))
        assertTrue(audioCmd.contains("-vn"))
        assertTrue(audioCmd.contains("-start_number"))
        assertTrue(audioCmd.last().endsWith("/playlist-1.m3u8"))
        assertTrue(audioCmd.any { it.endsWith("/segment-1-%03d.ts") })
    }

    @Test
    fun smallerThan480pInput_blocksUpscaleAndOmitsScaleFilter() {
        val probe = baseProbe(storedWidth = 640, storedHeight = 360)
        assertTrue(FfmpegCommandBuilder.isUpscaleBlocked(probe, QualityPreset.P480))
        assertFalse(FfmpegCommandBuilder.isUpscaleBlocked(probe, QualityPreset.P360))
        assertFalse(FfmpegCommandBuilder.isUpscaleBlocked(probe, QualityPreset.P720))
        assertNull(FfmpegCommandBuilder.buildScaleFilter(probe, QualityPreset.P720))
    }
}
