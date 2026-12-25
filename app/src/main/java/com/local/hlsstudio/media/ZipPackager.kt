package com.local.hlsstudio.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packages the flat HLS directory into an uncompressed ZIP archive (`Deflater.NO_COMPRESSION`)
 * with zero nested folders, real current timestamps on every entry, and deterministic order:
 *   master.m3u8 -> playlist-1..N.m3u8 -> segment-1-001.ts..
 */
object ZipPackager {

    private val playlistRegex = Regex("^playlist-(\\d+)\\.m3u8$")
    private val segmentRegex = Regex("^segment-(\\d+)-(\\d+)\\.ts$")

    suspend fun zipDirectoryFlat(
        sourceDir: File,
        outputZipFile: File,
        entryTimestampMs: Long = System.currentTimeMillis(),
        onProgress: (bytesWritten: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        require(sourceDir.isDirectory) { "HLS source directory does not exist: ${sourceDir.path}" }

        val files = sourceDir.listFiles { f -> f.isFile }?.toList().orEmpty()
            .sortedWith(entryComparator)
        require(files.isNotEmpty()) { "No HLS files found to package in ${sourceDir.path}" }

        val totalBytes = files.sumOf { it.length() }.coerceAtLeast(1L)
        var bytesWritten = 0L
        val buffer = ByteArray(StorageUtils.BUFFER_SIZE)

        outputZipFile.parentFile?.mkdirs()

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outputZipFile), StorageUtils.BUFFER_SIZE)).use { zos ->
                zos.setLevel(Deflater.NO_COMPRESSION)

                for (file in files) {
                    currentCoroutineContext().ensureActive()
                    val entry = ZipEntry(file.name).apply {
                        // Set real timestamp so extracted files never show 1979/1980 epoch dates.
                        time = entryTimestampMs
                    }
                    zos.putNextEntry(entry)
                    FileInputStream(file).use { fis ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = fis.read(buffer)
                            if (read <= 0) break
                            zos.write(buffer, 0, read)
                            bytesWritten += read
                            onProgress(bytesWritten, totalBytes)
                        }
                    }
                    zos.closeEntry()
                }
            }
            onProgress(totalBytes, totalBytes)
            outputZipFile
        } catch (t: Throwable) {
            outputZipFile.delete()
            throw t
        }
    }

    internal val entryComparator: Comparator<File> = Comparator { a, b ->
        compareEntryNames(a.name, b.name)
    }

    internal fun compareEntryNames(nameA: String, nameB: String): Int {
        val rankA = entrySortKey(nameA)
        val rankB = entrySortKey(nameB)
        if (rankA.group != rankB.group) return rankA.group - rankB.group
        if (rankA.primary != rankB.primary) return rankA.primary - rankB.primary
        if (rankA.secondary != rankB.secondary) return rankA.secondary - rankB.secondary
        return nameA.compareTo(nameB)
    }

    private data class SortKey(val group: Int, val primary: Int, val secondary: Int)

    private fun entrySortKey(name: String): SortKey {
        if (name == "master.m3u8") return SortKey(0, 0, 0)
        playlistRegex.matchEntire(name)?.let { m ->
            return SortKey(1, m.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE, 0)
        }
        segmentRegex.matchEntire(name)?.let { m ->
            return SortKey(
                2,
                m.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE,
                m.groupValues[2].toIntOrNull() ?: Int.MAX_VALUE,
            )
        }
        return SortKey(3, 0, 0)
    }
}
