package com.local.hlsstudio.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.local.hlsstudio.data.model.ExportedFileInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Exports completed MP4s and HLS zip into Downloads/LocalHLS/<sanitized_video_name>/
 * using MediaStore (API 29+) with zero legacy broad storage permissions, and a scoped
 * public-Downloads fallback on API 26–28.
 */
object MediaStoreExporter {

    suspend fun exportFile(
        context: Context,
        sourceFile: File,
        sanitizedFolderName: String,
        targetFileName: String,
        mimeType: String,
        onBytesCopied: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): ExportedFileInfo = withContext(Dispatchers.IO) {
        val relativeFolder = "${Environment.DIRECTORY_DOWNLOADS}/LocalHLS/$sanitizedFolderName"
        val totalBytes = sourceFile.length().coerceAtLeast(1L)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStoreQPlus(
                context = context,
                sourceFile = sourceFile,
                relativeFolder = relativeFolder,
                targetFileName = targetFileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                onBytesCopied = onBytesCopied,
            )
        } else {
            exportLegacyApi26To28(
                context = context,
                sourceFile = sourceFile,
                sanitizedFolderName = sanitizedFolderName,
                relativeFolder = relativeFolder,
                targetFileName = targetFileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                onBytesCopied = onBytesCopied,
            )
        }
    }

    private suspend fun exportViaMediaStoreQPlus(
        context: Context,
        sourceFile: File,
        relativeFolder: String,
        targetFileName: String,
        mimeType: String,
        totalBytes: Long,
        onBytesCopied: (Long, Long) -> Unit,
    ): ExportedFileInfo {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw IllegalStateException("MediaStore.Downloads requires API 29+")
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, targetFileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativeFolder)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Failed to create MediaStore entry for $targetFileName")

        try {
            val outStream = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("Failed to open output stream for $targetFileName")
            val copied = outStream.use { dest ->
                FileInputStream(sourceFile).use { src ->
                    copyStreamBuffered(src, dest, totalBytes, onBytesCopied)
                }
            }
            val commitValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(uri, commitValues, null, null)
            return ExportedFileInfo(
                fileName = targetFileName,
                relativeFolder = relativeFolder,
                sizeBytes = copied,
                mimeType = mimeType,
                uriString = uri.toString(),
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun exportLegacyApi26To28(
        context: Context,
        sourceFile: File,
        sanitizedFolderName: String,
        relativeFolder: String,
        targetFileName: String,
        mimeType: String,
        totalBytes: Long,
        onBytesCopied: (Long, Long) -> Unit,
    ): ExportedFileInfo {
        val publicBase = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val publicDir = File(publicBase, "LocalHLS/$sanitizedFolderName")
        val targetDir = if (publicDir.mkdirs() || publicDir.canWrite()) {
            publicDir
        } else {
            // If legacy WRITE_EXTERNAL_STORAGE was denied on API 26-28, fall back safely to app-scoped Downloads.
            val appBase = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            File(appBase, "LocalHLS/$sanitizedFolderName").apply { mkdirs() }
        }
        val destFile = resolveUniqueFile(targetDir, targetFileName)
        try {
            val copied = FileOutputStream(destFile).use { dest ->
                FileInputStream(sourceFile).use { src ->
                    copyStreamBuffered(src, dest, totalBytes, onBytesCopied)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf(mimeType),
                null,
            )
            val displayedFolder = if (targetDir == publicDir) relativeFolder else targetDir.absolutePath
            return ExportedFileInfo(
                fileName = destFile.name,
                relativeFolder = displayedFolder,
                sizeBytes = copied,
                mimeType = mimeType,
                uriString = destFile.toURI().toString(),
            )
        } catch (t: Throwable) {
            destFile.delete()
            throw t
        }
    }

    private suspend fun copyStreamBuffered(
        src: FileInputStream,
        dest: java.io.OutputStream,
        totalBytes: Long,
        onBytesCopied: (Long, Long) -> Unit,
    ): Long {
        val buffer = ByteArray(StorageUtils.BUFFER_SIZE)
        var copied = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = src.read(buffer)
            if (read <= 0) break
            dest.write(buffer, 0, read)
            copied += read
            onBytesCopied(copied, totalBytes)
        }
        dest.flush()
        return copied
    }

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_($index)$ext")
            index++
        }
        return candidate
    }
}
