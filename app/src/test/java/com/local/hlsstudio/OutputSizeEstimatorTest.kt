package com.local.hlsstudio

import com.local.hlsstudio.ads.RewardedAdGate
import com.local.hlsstudio.data.model.EncodePreset
import com.local.hlsstudio.data.model.EncoderEngine
import com.local.hlsstudio.data.model.HlsAudioMode
import com.local.hlsstudio.data.model.VideoProbeResult
import com.local.hlsstudio.data.model.VideoQuality
import com.local.hlsstudio.media.OutputSizeEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputSizeEstimatorTest {

    private fun sampleProbe(
        width: Int = 1920,
        height: Int = 1080,
        sizeBytes: Long = 50L * 1024L * 1024L,
        durationMs: Long = 60_000L,
        hasAudio: Boolean = true,
        codec: String = "h264",
    ) = VideoProbeResult(
        filePath = "/tmp/sample.mp4",
        fileSizeBytes = sizeBytes,
        durationMs = durationMs,
        storedWidth = width,
        storedHeight = height,
        rotationDegrees = 0,
        frameRate = 30.0,
        videoCodec = codec,
        videoProfile = "High",
        videoLevel = 41,
        pixelFormat = "yuv420p",
        videoBitrateBps = null,
        hasAudio = hasAudio,
        audioCodec = if (hasAudio) "aac" else null,
        audioProfile = "LC",
        audioSampleRate = 48000,
        audioChannels = 2,
        audioBitrateBps = 128_000L,
    )

    @Test
    fun streamCopyTierTracksSourceSizeClosely() {
        val probe = sampleProbe(sizeBytes = 40L * 1024L * 1024L)
        val est = OutputSizeEstimator.estimateTier(
            probe = probe,
            quality = VideoQuality.FHD_1080,
            encodePreset = EncodePreset.ULTRAFAST,
            encoderEngine = EncoderEngine.SOFTWARE,
            forceAlignedKeyframesOnSource = false,
        )
        assertTrue(est.minBytes >= (probe.fileSizeBytes * 0.95).toLong())
        assertTrue(est.maxBytes <= (probe.fileSizeBytes * 1.06).toLong())
        assertTrue(est.formatCompact().contains("MB"))
    }

    @Test
    fun hlsZipIncludesOverheadOverSingleMp4Sum() {
        val probe = sampleProbe()
        val available = VideoQuality.availableFor(probe.detectedTier)
        val estimate = OutputSizeEstimator.estimateJob(
            probe = probe,
            availableQualities = available,
            mp4Qualities = setOf(VideoQuality.SD_360, VideoQuality.SD_480),
            exportHlsZip = true,
            hlsQualities = setOf(VideoQuality.SD_360, VideoQuality.SD_480),
            encodePreset = EncodePreset.VERYFAST,
            encoderEngine = EncoderEngine.SOFTWARE,
            audioMode = HlsAudioMode.MUXED,
            forceAlignedKeyframesOnSource = false,
        )
        assertTrue(estimate.hlsZip.minBytes > estimate.mp4Total.minBytes)
        assertEquals(
            estimate.mp4Total.maxBytes + estimate.hlsZip.maxBytes,
            estimate.grandTotal.maxBytes,
        )
    }

    @Test
    fun rewardedAdGateLocks720pAndAbove() {
        assertFalse(RewardedAdGate.requiresHdUnlock(VideoQuality.SD_240))
        assertFalse(RewardedAdGate.requiresHdUnlock(VideoQuality.SD_360))
        assertFalse(RewardedAdGate.requiresHdUnlock(VideoQuality.SD_480))
        assertTrue(RewardedAdGate.requiresHdUnlock(VideoQuality.HD_720))
        assertTrue(RewardedAdGate.requiresHdUnlock(VideoQuality.FHD_1080))
        assertTrue(RewardedAdGate.requiresHdUnlock(VideoQuality.QHD_1440))
        assertTrue(RewardedAdGate.requiresHdUnlock(VideoQuality.UHD_4K))
    }
}
