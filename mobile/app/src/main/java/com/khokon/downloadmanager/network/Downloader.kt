package com.khokon.downloadmanager.network

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.khokon.downloadmanager.data.DownloadItem
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Downloads one file with OkHttp, streaming to a .part file so a download
 * can be paused and resumed (HTTP Range) when the server supports it.
 *
 * On completion the finished file is moved into the public Downloads folder
 * (Downloads/DownloadManager/<Category>/) using MediaStore on Android 10+,
 * or a plain file copy on older Android. The .part file lives in the app's
 * private cache, so no storage permission is needed on modern Android.
 */
class Downloader(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Volatile
    var paused = AtomicBoolean(false)

    @Volatile
    var cancelled = AtomicBoolean(false)

    /** Bytes downloaded in the last second, for the speed display. */
    @Volatile
    var currentSpeedBytesPerSec: Long = 0
        private set

    fun partFileFor(item: DownloadItem): File =
        File(context.cacheDir, "dl_${item.id}.part")

    /**
     * Runs on a worker thread. Returns the final public path on success,
     * null when paused/cancelled. Throws on error.
     * [onProgress] is called about twice a second with (downloaded, total).
     */
    fun download(item: DownloadItem, onProgress: (Long, Long) -> Unit): String? {
        paused.set(false)
        cancelled.set(false)
        currentSpeedBytesPerSec = 0

        val part = partFileFor(item)
        var downloaded = if (part.exists()) part.length() else 0L

        val requestBuilder = Request.Builder()
            .url(item.url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
            )
        if (downloaded > 0) {
            requestBuilder.header("Range", "bytes=$downloaded-")
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Server returned ${response.code}")
            }
            val body = response.body ?: throw IllegalStateException("Empty response")
            val contentLength = body.contentLength()

            // Server ignored our Range request: start from scratch.
            if (response.code == 200 && downloaded > 0) {
                downloaded = 0
                part.delete()
            }
            val total = if (contentLength >= 0) {
                if (response.code == 206) downloaded + contentLength else contentLength
            } else {
                item.totalBytes
            }

            var lastReport = System.currentTimeMillis()
            var bytesSinceReport = 0L
            var windowStart = System.currentTimeMillis()
            var bytesInWindow = 0L

            RandomAccessFile(part, "rw").use { out ->
                out.seek(downloaded)
                body.byteStream().use { input ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        if (cancelled.get()) {
                            part.delete()
                            return null
                        }
                        if (paused.get()) return null
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        bytesSinceReport += read
                        bytesInWindow += read

                        val now = System.currentTimeMillis()
                        if (now - windowStart >= 1000) {
                            currentSpeedBytesPerSec = bytesInWindow * 1000 / (now - windowStart)
                            windowStart = now
                            bytesInWindow = 0
                        }
                        if (now - lastReport >= 500) {
                            onProgress(downloaded, total)
                            lastReport = now
                        }
                    }
                }
            }
            onProgress(downloaded, total)
            return moveToPublicDownloads(item, part)
        }
    }

    private fun moveToPublicDownloads(item: DownloadItem, part: File): String {
        val subfolder = "DownloadManager/${item.category}"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, item.filename)
                put(MediaStore.Downloads.MIME_TYPE, guessMimeType(item.filename))
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subfolder")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads")
            resolver.openOutputStream(uri)?.use { out ->
                part.inputStream().use { input -> input.copyTo(out) }
            }
            part.delete()
            uri.toString()
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                subfolder
            )
            if (!dir.exists()) dir.mkdirs()
            val dest = uniqueFile(dir, item.filename)
            part.inputStream().use { input -> dest.outputStream().use { out -> input.copyTo(out) } }
            part.delete()
            dest.absolutePath
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val stem = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($i).${ext}".trimEnd('.'))
            i++
        }
        return candidate
    }

    private fun guessMimeType(filename: String): String {
        return when (CategoryUtilExt(filename)) {
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "pdf" -> "application/pdf"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
    }

    private fun CategoryUtilExt(filename: String): String =
        filename.substringAfterLast('.', "").lowercase()
}
