package com.khokon.downloadmanager.network

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** One video quality the user can choose before downloading. */
data class VideoFormat(
    val label: String,
    val url: String,
    val height: Int = 0,
    val ext: String = "mp4"
)

/**
 * Best-effort extraction of a direct video file from a YouTube or Facebook
 * page, by reading the page's public HTML and looking for the stream URLs
 * the site itself embeds there.
 *
 * HONEST LIMIT, v1: this is fragile by design. YouTube and Facebook change
 * their pages often, many videos need a login, and some are DRM-protected
 * and can never be downloaded this way. When extraction fails the app says
 * so plainly and points the user at the PC version / website, where yt-dlp
 * does the same job properly. yt-dlp itself cannot run on Android: it is a
 * Python program, and Android phones do not ship a Python runtime.
 * Nothing here is faked: an empty result means "could not read this video".
 */
object VideoResolver {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    fun isVideoSite(url: String): Boolean {
        val lower = url.lowercase()
        return "youtube.com/watch" in lower || "youtu.be/" in lower ||
            "facebook.com" in lower || "fb.watch" in lower
    }

    fun isYouTube(url: String): Boolean {
        val lower = url.lowercase()
        return "youtube.com" in lower || "youtu.be" in lower
    }

    fun isFacebook(url: String): Boolean {
        val lower = url.lowercase()
        return "facebook.com" in lower || "fb.watch" in lower
    }

    /** Returns the available formats, or an empty list when nothing could be read. */
    fun resolve(url: String): List<VideoFormat> {
        return try {
            val html = fetchPage(url) ?: return emptyList()
            when {
                isYouTube(url) -> resolveYouTube(html)
                isFacebook(url) -> resolveFacebook(html)
                else -> emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchPage(url: String): String? {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }

    private fun resolveYouTube(html: String): List<VideoFormat> {
        // The player response embeds itag + qualityLabel pairs, e.g.
        // "itag":22,"qualityLabel":"720p" ... "url":"https://...googlevideo.com/..."
        val found = LinkedHashMap<String, VideoFormat>()
        val itagPattern = Regex(""""itag":(\d+)[^}]{0,400}?"qualityLabel":"(\d+)p"""")
        val urlPattern = Regex(""""url":"(https://[^"]*googlevideo\.com[^"]*)"""")
        val urls = urlPattern.findAll(html).map { unescapeJson(it.groupValues[1]) }.toList()
        val labels = itagPattern.findAll(html).map {
            it.groupValues[1] to it.groupValues[2].toIntOrNull()
        }.toList()
        // Pair them in order; when the page does not expose labels, fall back
        // to numbered entries so the user still sees what was found.
        urls.forEachIndexed { index, videoUrl ->
            val label = labels.getOrNull(index)?.second?.let { "${it}p" }
                ?: "Video ${index + 1}"
            val height = labels.getOrNull(index)?.second ?: 0
            found.putIfAbsent(videoUrl, VideoFormat(label, videoUrl, height))
        }
        return found.values.sortedByDescending { it.height }
    }

    private fun resolveFacebook(html: String): List<VideoFormat> {
        val found = ArrayList<VideoFormat>()
        // Facebook embeds playable_url (SD) and playable_url_quality_hd (HD).
        val hd = Regex(""""playable_url_quality_hd":"(https://[^"]+)"""").find(html)
            ?.groupValues?.get(1)?.let { unescapeJson(it) }
        val sd = Regex(""""playable_url":"(https://[^"]+)"""").find(html)
            ?.groupValues?.get(1)?.let { unescapeJson(it) }
        if (hd != null) found.add(VideoFormat("HD", hd, 720))
        if (sd != null && sd != hd) found.add(VideoFormat("SD", sd, 360))
        return found
    }

    private fun unescapeJson(value: String): String =
        value.replace("\\/", "/").replace("\\u0026", "&").replace("\\u003d", "=")
}
