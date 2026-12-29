package com.local.hlsstudio.media

import android.content.Context
import android.net.Uri
import com.local.hlsstudio.data.model.ExportedFileInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

sealed class PreparedPreviewSource {
    data class HlsLocal(
        val previewDir: File,
        val masterPlaylist: File,
        val title: String,
    ) : PreparedPreviewSource()

    data class Mp4Uri(
        val uri: Uri,
        val title: String,
    ) : PreparedPreviewSource()
}

/**
 * Prepares exported HLS `.zip` packages for 100% offline Media3 ExoPlayer playback
 * by streaming them into `cacheDir/hls_preview/<id>/` with Zip-Slip protection
 * (no local HTTP socket and ZERO `INTERNET` permission required).
 */
object HlsPreviewHelper {
    private const val PREVIEW_DIR_NAME = "hls_preview"

    fun previewRootDir(cacheDir: File): File = File(cacheDir, PREVIEW_DIR_NAME)

    suspend fun preparePreview(
        context: Context,
        file: ExportedFileInfo,
        onProgress: (status: String) -> Unit = {},
    ): PreparedPreviewSource = withContext(Dispatchers.IO) {
        val uriStr = file.uriString?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("File location is unavailable.")
        val parsedUri = Uri.parse(uriStr)

        if (file.fileName.endsWith(".mp4", ignoreCase = true) || file.mimeType.startsWith("video/")) {
            return@withContext PreparedPreviewSource.Mp4Uri(
                uri = parsedUri,
                title = file.fileName,
            )
        }

        if (!file.fileName.endsWith(".zip", ignoreCase = true)) {
            throw IllegalStateException("Preview is supported for HLS .zip packages and .mp4 videos.")
        }

        onProgress("Extracting stream preview...")
        val previewDir = File(previewRootDir(context.cacheDir), UUID.randomUUID().toString().take(10))
        previewDir.mkdirs()
        val canonicalRoot = previewDir.canonicalPath
        val buffer = ByteArray(StorageUtils.BUFFER_SIZE)

        try {
            val stream = context.contentResolver.openInputStream(parsedUri)
                ?: throw IllegalStateException("Could not open ${file.fileName}. It may have been moved or deleted.")

            var entryCount = 0
            stream.use { raw ->
                ZipInputStream(BufferedInputStream(raw, StorageUtils.BUFFER_SIZE)).use { zis ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) {
                            zis.closeEntry()
                            continue
                        }
                        val destFile = File(previewDir, entry.name)
                        val canonicalDest = destFile.canonicalPath
                        // Prevent Zip-Slip path traversal
                        if (!canonicalDest.startsWith(canonicalRoot + File.separator)) {
                            zis.closeEntry()
                            throw IllegalStateException("Invalid archive entry path blocked.")
                        }
                        destFile.parentFile?.mkdirs()
                        FileOutputStream(destFile).use { fos ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                fos.write(buffer, 0, read)
                            }
                        }
                        entryCount++
                        zis.closeEntry()
                    }
                }
            }

            if (entryCount == 0) {
                throw IllegalStateException("This ZIP package is empty.")
            }

            val master = File(previewDir, "master.m3u8").takeIf { it.isFile }
                ?: previewDir.walkTopDown().firstOrNull { it.isFile && it.extension.equals("m3u8", ignoreCase = true) }
                ?: throw IllegalStateException("No .m3u8 playlist found inside ${file.fileName}.")

            PreparedPreviewSource.HlsLocal(
                previewDir = previewDir,
                masterPlaylist = master,
                title = file.fileName,
            )
        } catch (t: Throwable) {
            runCatching { previewDir.deleteRecursively() }
            throw t
        }
    }

    fun deletePreviewDir(source: PreparedPreviewSource?) {
        if (source is PreparedPreviewSource.HlsLocal) {
            runCatching {
                if (source.previewDir.exists()) source.previewDir.deleteRecursively()
            }
        }
    }

    fun clearAllPreviewCache(cacheDir: File) {
        runCatching {
            val root = previewRootDir(cacheDir)
            if (root.exists()) root.deleteRecursively()
        }
    }
}
