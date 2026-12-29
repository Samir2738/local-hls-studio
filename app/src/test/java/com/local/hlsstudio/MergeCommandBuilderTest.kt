package com.local.hlsstudio

import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.MergeClipInput
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.media.FfmpegCommandBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeCommandBuilderTest {

    private fun clip(
        id: String,
        width: Int = 1280,
        height: Int = 720,
        fps: Double = 30.0,
        hasAudio: Boolean = true,
        codec: String = "h264",
    ) = MergeClipInput(
        id = id,
        filePath = "/cache/work/merge/$id.mp4",
        displayName = "$id.mp4",
        probe = VideoProbeResult(
            filePath = "/cache/work/merge/$id.mp4",
            fileSizeBytes = 10L * 1024L * 1024L,
            durationMs = 15_000L,
            storedWidth = width,
            storedHeight = height,
            rotationDegrees = 0,
            frameRate = fps,
            videoCodec = codec,
            videoProfile = "High",
            videoLevel = 31,
            pixelFormat = "yuv420p",
            videoBitrateBps = null,
            hasAudio = hasAudio,
            audioCodec = if (hasAudio) "aac" else null,
            audioProfile = "LC",
            audioSampleRate = if (hasAudio) 48000 else null,
            audioChannels = if (hasAudio) 2 else null,
            audioBitrateBps = null,
        ),
    )

    @Test
    fun identicalClipsUseFastJoinStreamCopy() {
        val compat = FfmpegCommandBuilder.analyzeMergeCompatibility(listOf(clip("a"), clip("b")))
        assertTrue(compat.canStreamCopy)
        assertEquals(30_000L, compat.totalDurationMs)
        val cmd = FfmpegCommandBuilder.buildMergeFastCopyCommand("/tmp/concat.txt", "/tmp/out.mp4")
        assertTrue(cmd.contains("concat"))
        assertTrue(cmd.contains("copy"))
    }

    @Test
    fun mismatchedResolutionOrSilentClipTriggersNormalizedReencode() {
        val clips = listOf(clip("a", 1280, 720, hasAudio = true), clip("b", 1920, 1080, hasAudio = false))
        val compat = FfmpegCommandBuilder.analyzeMergeCompatibility(clips)
        assertFalse(compat.canStreamCopy)
        assertTrue(compat.includeAudio)
        assertEquals(1920, compat.targetWidth)
        assertEquals(1080, compat.targetHeight)

        val cmd = FfmpegCommandBuilder.buildMergeReencodeCommand(
            clips = clips,
            compatibility = compat,
            outputPath = "/tmp/merged.mp4",
            encodePreset = EncodePreset.ULTRAFAST,
        )
        val fcIdx = cmd.indexOf("-filter_complex")
        assertTrue(fcIdx >= 0)
        val fc = cmd[fcIdx + 1]
        assertTrue(fc.contains("anullsrc"))
        assertTrue(fc.contains("concat=n=2:v=1:a=1"))
    }

    @Test
    fun concatListEscapesSingleQuotesSafely() {
        val txt = FfmpegCommandBuilder.buildConcatListContent(listOf("/data/user/it's a clip.mp4"))
        assertEquals("file '/data/user/it'\\''s a clip.mp4'\n", txt)
    }
}
