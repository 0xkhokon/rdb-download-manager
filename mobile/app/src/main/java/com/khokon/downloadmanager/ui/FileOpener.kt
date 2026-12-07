package com.khokon.downloadmanager.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.khokon.downloadmanager.data.DownloadItem
import java.io.File

/** Shared helpers for opening / sharing a finished download. */
object FileOpener {

    fun open(context: Context, item: DownloadItem) {
        val path = item.filePath ?: run {
            Toast.makeText(context, "File not found", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri: Uri = if (path.startsWith("content://")) {
                Uri.parse(path)
            } else {
                FileProvider.getUriForFile(
                    context, "${context.packageName}.fileprovider", File(path)
                )
            }
            val mime = mimeFor(item.filename)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open with"))
        } catch (_: Exception) {
            Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
        }
    }

    fun share(context: Context, item: DownloadItem) {
        val path = item.filePath ?: return
        try {
            val uri: Uri = if (path.startsWith("content://")) {
                Uri.parse(path)
            } else {
                FileProvider.getUriForFile(
                    context, "${context.packageName}.fileprovider", File(path)
                )
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeFor(item.filename)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share file"))
        } catch (_: Exception) {
            Toast.makeText(context, "Could not share this file", Toast.LENGTH_SHORT).show()
        }
    }

    fun mimeFor(filename: String): String {
        return when (filename.substringAfterLast('.', "").lowercase()) {
            "mp4", "mkv", "webm" -> "video/*"
            "mp3", "wav", "m4a" -> "audio/*"
            "jpg", "jpeg", "png", "gif", "webp" -> "image/*"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            "txt" -> "text/plain"
            else -> "*/*"
        }
    }
}
