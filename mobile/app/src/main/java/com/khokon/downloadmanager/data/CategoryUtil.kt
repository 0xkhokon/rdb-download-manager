package com.khokon.downloadmanager.data

import java.io.File

/** Same categories as the Windows app, so files are organised the same way. */
object CategoryUtil {

    private val categories = mapOf(
        "Video" to setOf("mp4", "mkv", "webm", "avi", "mov", "wmv", "flv", "m4v", "3gp"),
        "Audio" to setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "wma"),
        "App" to setOf("apk", "exe", "msi", "dmg", "iso", "zip", "rar", "7z", "tar", "gz"),
        "Document" to setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "epub"),
        "Image" to setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg")
    )

    val all: List<String> = listOf("All") + categories.keys + "Other"

    fun categoryFor(filename: String): String {
        val ext = filename.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return "Other"
        for ((name, exts) in categories) {
            if (ext in exts) return name
        }
        return "Other"
    }

    /** File extension, lower-cased, without the dot. Empty when there is none. */
    fun extensionOf(filename: String): String = filename.substringAfterLast('.', "").lowercase()

    fun isMediaFile(filename: String): Boolean {
        val ext = extensionOf(filename)
        return ext in (categories["Video"].orEmpty() + categories["Audio"].orEmpty())
    }

    fun filenameFromUrl(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#')
        val name = clean.substringAfterLast('/').trim()
        if (name.isEmpty()) return "download"
        return File(name).name.ifEmpty { "download" }
    }
}
