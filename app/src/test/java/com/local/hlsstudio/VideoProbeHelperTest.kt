package com.local.hlsstudio

import com.local.hlsstudio.media.VideoProbeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoProbeHelperTest {

    @Test
    fun parsesDisplayMatrixRotationAndSkipsAttachedPic() {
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
                  "level": 31,
                  "pix_fmt": "yuv420p",
                  "width": 1280,
                  "height": 720,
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
        assertEquals(720, result.displayWidth)
        assertEquals(1280, result.displayHeight)
        assertTrue(result.isPortrait)
        assertEquals(125_432L, result.durationMs)
        assertEquals(29.97, result.frameRate, 0.01)
        assertTrue(result.hasAudio)
        assertEquals(44100, result.audioSampleRate)
        assertEquals("avc1.64001f,mp4a.40.2", VideoProbeHelper.buildRfc6381Codecs(result))
    }

    @Test
    fun parsesVideoWithoutAudioStream() {
        val json = """
            {
              "streams": [
                {
                  "codec_type": "video",
                  "codec_name": "h264",
                  "profile": "Constrained Baseline",
                  "level": 30,
                  "pix_fmt": "yuv420p",
                  "width": 640,
                  "height": 360,
                  "r_frame_rate": "25/1"
                }
              ],
              "format": { "duration": "12.0" }
            }
        """.trimIndent()

        val result = VideoProbeHelper.parseProbeJson(json, "/tmp/silent.mp4", 1_000_000L)
        assertFalse(result.hasAudio)
        assertEquals("avc1.42c01e", VideoProbeHelper.buildRfc6381Codecs(result))
        assertTrue(result.canStreamCopy720pDefault)
    }
}
