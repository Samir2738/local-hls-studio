package com.local.hlsstudio

import com.local.hlsstudio.media.ZipPackager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

class ZipPackagerTest {

    @Test
    fun zipsFlatHlsWithNumericOrderAndRealTimestamps() = runBlocking {
        val tempRoot = Files.createTempDirectory("hls_flat_zip_test").toFile()
        try {
            val hlsDir = File(tempRoot, "hls").apply { mkdirs() }
            val names = listOf(
                "segment-2-10.ts",
                "segment-1-2.ts",
                "playlist-2.m3u8",
                "segment-1-10.ts",
                "master.m3u8",
                "segment-1-1.ts",
                "playlist-1.m3u8",
            )
            names.forEach { File(hlsDir, it).writeBytes(ByteArray(256) { 1 }) }

            val fixedTime = 1_766_680_000_000L // Dec 2025+
            val zipOut = File(tempRoot, "vid-1_hls.zip")
            ZipPackager.zipDirectoryFlat(hlsDir, zipOut, entryTimestampMs = fixedTime)

            ZipFile(zipOut).use { zf ->
                val entries = zf.entries().toList()
                val entryNames = entries.map { it.name }
                assertEquals(
                    listOf(
                        "master.m3u8",
                        "playlist-1.m3u8",
                        "playlist-2.m3u8",
                        "segment-1-1.ts",
                        "segment-1-2.ts",
                        "segment-1-10.ts",
                        "segment-2-10.ts",
                    ),
                    entryNames,
                )
                assertTrue(entryNames.none { it.contains('/') })
                // Confirm non-epoch real timestamps (within DOS 2-second rounding tolerance).
                assertTrue(entries.all { kotlin.math.abs(it.time - fixedTime) <= 2000L })
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
