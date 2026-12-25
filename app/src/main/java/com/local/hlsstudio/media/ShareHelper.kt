package com.local.hlsstudio.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.local.hlsstudio.data.model.ExportedFileInfo
import java.io.File
import java.net.URI

/**
 * Safely shares exported MediaStore content:// URIs (API 29+) or FileProvider-wrapped
 * file:// URIs (API 26-28) via the Android share sheet.
 */
object ShareHelper {

    fun shareFile(context: Context, file: ExportedFileInfo) {
        val uriString = file.uriString
        if (uriString.isNullOrBlank()) {
            Toast.makeText(context, "File location is unavailable.", Toast.LENGTH_SHORT).show()
            return
        }
        val shareUri = resolveShareUri(context, uriString)
        if (shareUri == null) {
            Toast.makeText(context, "Could not find ${file.fileName} to share.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = file.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_TITLE, file.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(intent, "Share ${file.fileName}").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.onFailure {
            Toast.makeText(context, "No app available to share this file.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun resolveShareUri(context: Context, uriString: String): Uri? {
        return runCatching {
            val parsed = Uri.parse(uriString)
            when (parsed.scheme) {
                "content" -> parsed
                "file" -> {
                    val file = File(URI(uriString))
                    if (!file.exists()) return null
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                }
                else -> null
            }
        }.getOrNull()
    }
}
