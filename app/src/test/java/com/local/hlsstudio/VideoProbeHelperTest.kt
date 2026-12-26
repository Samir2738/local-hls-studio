package com.local.hlsstudio

import com.local.hlsstudio.data.model.VideoQuality
import com.local.hlsstudio.media.VideoProbeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoProbeHelperTest {

    @Test
    fun parsesDisplayMatrixRotationSkipsAttachedPicAndDetects1080pPortrait() {
        val json = """
            {
              "streams": [
                {
                  "codec_type": "video",
                  "codec_name": "mjpeg",
                  "width": 500,
                  "height": 500,
                  "disposition": { "attached_pic": 1 }
                },
                {
                  "codec_type": "video",
                  "codec_name": "h264",
                  "profile": "High",
                  "level": 41,
                  "pix_fmt": "yuv420p",
                  "width": 1920,
                  "height": 1080,
                  "avg_frame_rate": "30000/1001",
                  "side_data_list": [
                    { "side_data_type": "Display Matrix", "rotation": -90 }
                  ]
                },
                {
                  "codec_type": "audio",
                  "codec_name": "aac",
                  "profile": "LC",
                  "sample_rate": "44100",
                  "channels": 2
                }
              ],
              "format": {
                "duration": "125.432"
              }
            }
        """.trimIndent()

        val result = VideoProbeHelper.parseProbeJson(json, "/tmp/test.mp4", 42_000_000L)
        assertEquals("h264", result.videoCodec)
        assertEquals(270, result.rotationDegrees)
        assertEquals(1080, result.displayWidth)
        assertEquals(1920, result.displayHeight)
        assertTrue(result.isPortrait)
        assertEquals(VideoQuality.FHD_1080, result.detectedTier)
        assertEquals(125_432L, result.durationMs)
        assertEquals(29.97, result.frameRate, 0.01)
        assertTrue(result.hasAudio)
        assertEquals(44100, result.audioSampleRate)
        assertEquals("avc1.640029,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(result))
    }

    @Test
    fun parsesDci4kAndSilentVideo() {
        val json = """
            {
              "streams": [
                {
                  "codec_type": "video",
                  "codec_name": "h264",
                  "profile": "High",
                  "level": 51,
                  "pix_fmt": "yuv420p",
                  "width": 4096,
                  "height": 2160,
                  "r_frame_rate": "24/1"
                }
              ],
              "format": { "duration": "12.0" }
            }
        """.trimIndent()

        val result = VideoProbeHelper.parseProbeJson(json, "/tmp/dci4k.mp4", 100_000_000L)
        assertEquals(VideoQuality.UHD_4K, result.detectedTier)
        assertFalse(result.hasAudio)
        assertEquals("avc1.640033", VideoProbeHelper.buildRfc6381Codecs(result))
        assertTrue(result.canStreamCopySource)
    }
}
