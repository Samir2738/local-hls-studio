package com.local.hlsstudio.media

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer
import java.util.Locale

object StorageUtils {
    const val BUFFER_SIZE = 64 * 1024 // 64 KB streaming buffer
    const val WORK_DIR_NAME = "work"
    private const val MAX_OUTPUT_ID_LENGTH = 64

    fun workRootDir(cacheDir: File): File = File(cacheDir, WORK_DIR_NAME)

    fun jobWorkDir(cacheDir: File, jobId: String): File = File(workRootDir(cacheDir), jobId)

    /**
     * Strictly sanitizes user-entered Output IDs or raw filenames (spaces, emojis, accents,
     * dots, slashes, symbols) to `[a-zA-Z0-9_-]` for MediaStore, URLs, and cloud buckets.
     */
    fun sanitizeOutputId(raw: String?): String {
        val trimmed = raw.orEmpty().trim()
        val withoutExt = if (trimmed.lowercase(Locale.ROOT).endsWith(".mp4")) {
            trimmed.dropLast(4)
        } else {
            trimmed
        }
        val normalized = Normalizer.normalize(withoutExt, Normalizer.Form.NFKD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val replaced = normalized
            .replace(Regex("[^A-Za-z0-9_-]+"), "-")
            .replace(Regex("-{2,}"), "-")
            .replace(Regex("_{2,}"), "_")
            .trim('-', '_')
            .take(MAX_OUTPUT_ID_LENGTH)
            .trim('-', '_')
        return replaced.ifEmpty { "video" }
    }

    /** Backwards-compatible helper delegating to [sanitizeOutputId] after stripping file extension. */
    fun sanitizeBaseName(rawDisplayName: String?): String {
        val trimmed = rawDisplayName.orEmpty().trim()
        val dot = trimmed.lastIndexOf('.')
        val stem = if (dot > 0) trimmed.substring(0, dot) else trimmed
        return sanitizeOutputId(stem)
    }

    fun getDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "video.mp4"
    }

    fun getContentSizeBytes(context: Context, uri: Uri): Long {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) {
                    return cursor.getLong(idx).coerceAtLeast(0L)
                }
            }
        }
        return 0L
    }

    fun getFreeInternalBytes(dir: File): Long {
        return runCatching {
            if (!dir.exists()) dir.mkdirs()
            StatFs(dir.absolutePath).availableBytes
        }.getOrDefault(0L)
    }

    fun hasRecommendedFreeSpace(cacheDir: File, inputFileSizeBytes: Long): Boolean {
        if (inputFileSizeBytes <= 0L) return true
        return getFreeInternalBytes(cacheDir) >= inputFileSizeBytes * 3L
    }

    suspend fun copyUriToFile(
        context: Context,
        uri: Uri,
        destFile: File,
        expectedBytes: Long = 0L,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Long = withContext(Dispatchers.IO) {
        destFile.parentFile?.mkdirs()
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open selected video URI.")
        val buffer = ByteArray(BUFFER_SIZE)
        var copied = 0L
        try {
            inputStream.use { src ->
                FileOutputStream(destFile).use { dest ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = src.read(buffer)
                        if (read <= 0) break
                        dest.write(buffer, 0, read)
                        copied += read
                        onProgress(copied, expectedBytes)
                    }
                    dest.flush()
                }
            }
            copied
        } catch (t: Throwable) {
            destFile.delete()
            throw t
        }
    }

    fun deleteJobWorkDir(cacheDir: File, jobId: String) {
        runCatching {
            val dir = jobWorkDir(cacheDir, jobId)
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    fun clearWorkCache(cacheDir: File): Long {
        val root = workRootDir(cacheDir)
        if (!root.exists()) return 0L
        val freed = getDirectorySizeBytes(root)
        runCatching { root.deleteRecursively() }
        return freed
    }

    fun getDirectorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDurationHuman(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return when {
            hours > 0 -> "${hours}h ${minutes}m ${seconds}s"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }
}
