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
    fun zipsHlsFolderWithFlatRootAndNoOuterWrapper() = runBlocking {
        val tempRoot = Files.createTempDirectory("hls_zip_test").toFile()
        try {
            val hlsDir = File(tempRoot, "hls").apply { mkdirs() }
            File(hlsDir, "master.m3u8").writeText("#EXTM3U\n")
            val dir360 = File(hlsDir, "360p").apply { mkdirs() }
            File(dir360, "index.m3u8").writeText("#EXTM3U\n")
            File(dir360, "seg_000.ts").writeBytes(ByteArray(1024) { it.toByte() })

            val zipOut = File(tempRoot, "video_hls.zip")
            ZipPackager.zipDirectoryFlat(hlsDir, zipOut)

            ZipFile(zipOut).use { zf ->
                val entries = zf.entries().toList().map { it.name }
                assertEquals(listOf("master.m3u8", "360p/index.m3u8", "360p/seg_000.ts"), entries)
                assertTrue(entries.none { it.startsWith("hls/") })
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
