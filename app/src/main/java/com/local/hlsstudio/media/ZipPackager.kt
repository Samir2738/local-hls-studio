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
 * Packages the HLS directory into an uncompressed (.ts segments are already H.264/AAC compressed)
 * ZIP archive using 64 KB streaming buffers and no outer wrapper folder.
 */
object ZipPackager {

    suspend fun zipDirectoryFlat(
        sourceDir: File,
        outputZipFile: File,
        onProgress: (bytesWritten: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        require(sourceDir.isDirectory) { "HLS source directory does not exist: ${sourceDir.path}" }

        val rootPath = sourceDir.canonicalFile.toPath()
        val files = sourceDir.walkTopDown()
            .filter { it.isFile }
            .sortedBy { file ->
                val rel = rootPath.relativize(file.canonicalFile.toPath()).toString().replace('\\', '/')
                // Put master.m3u8 at the very start of the archive for fast inspection.
                if (rel == "master.m3u8") "0/$rel" else "1/$rel"
            }
            .toList()

        val totalBytes = files.sumOf { it.length() }.coerceAtLeast(1L)
        var bytesWritten = 0L
        val buffer = ByteArray(StorageUtils.BUFFER_SIZE)

        outputZipFile.parentFile?.mkdirs()

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outputZipFile), StorageUtils.BUFFER_SIZE)).use { zos ->
                zos.setLevel(Deflater.NO_COMPRESSION)

                for (file in files) {
                    currentCoroutineContext().ensureActive()
                    val entryName = rootPath.relativize(file.canonicalFile.toPath())
                        .toString()
                        .replace('\\', '/')
                    val entry = ZipEntry(entryName).apply {
                        time = file.lastModified()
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
}
