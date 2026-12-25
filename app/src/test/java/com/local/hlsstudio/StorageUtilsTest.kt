package com.local.hlsstudio

import com.local.hlsstudio.media.StorageUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class StorageUtilsTest {

    @Test
    fun sanitizesOutputIdStrictlyToAlnumDashUnderscore() {
        assertEquals(
            "My-Lecture-1-Intro-Final",
            StorageUtils.sanitizeBaseName("My Lecture #1: Intro (Final!).mp4"),
        )
        assertEquals(
            "Cafe-Resume-2026",
            StorageUtils.sanitizeBaseName("Café Résumé 2026.MP4"),
        )
        assertEquals(
            "vid-1-demo",
            StorageUtils.sanitizeOutputId("vid-1 🎬 demo!!!"),
        )
        assertEquals(
            "video",
            StorageUtils.sanitizeBaseName("///...???.mp4"),
        )
    }

    @Test
    fun formatsDurationsAndSizes() {
        assertEquals("02:05", StorageUtils.formatDuration(125_000L))
        assertEquals("1:01:01", StorageUtils.formatDuration(3_661_000L))
        assertEquals("1m 42s", StorageUtils.formatDurationHuman(102_000L))
        assertEquals("1.5 MB", StorageUtils.formatBytes((1.5 * 1024 * 1024).toLong()))
    }
}
