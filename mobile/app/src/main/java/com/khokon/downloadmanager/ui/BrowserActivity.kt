package com.khokon.downloadmanager.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.khokon.downloadmanager.R
import com.khokon.downloadmanager.service.DownloadService

/**
 * In-app browser. This is the Android answer to IDM's auto-detect:
 * open YouTube or Facebook here, and when you tap a direct file or video
 * link the app catches it and offers to download it. The "Detect video"
 * button scans the open page for <video> sources and offers those too.
 *
 * Note: a video that only plays inside YouTube/Facebook's own player and
 * never exposes a direct file link cannot be caught here. Share that link
 * to the app instead, or use the PC version / website.
 */
class BrowserActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var addressBar: EditText

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browser)

        webView = findViewById(R.id.webView)
        addressBar = findViewById(R.id.etAddress)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (isDownloadableLink(url)) {
                    askToDownload(url)
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                addressBar.setText(url)
            }
        }

        findViewById<Button>(R.id.btnGo).setOnClickListener {
            var url = addressBar.text.toString().trim()
            if (url.isEmpty()) return@setOnClickListener
            if (!url.startsWith("http")) url = "https://$url"
            webView.loadUrl(url)
        }
        findViewById<Button>(R.id.btnYouTube).setOnClickListener {
            webView.loadUrl("https://m.youtube.com")
        }
        findViewById<Button>(R.id.btnFacebook).setOnClickListener {
            webView.loadUrl("https://m.facebook.com")
        }
        findViewById<Button>(R.id.btnDetectVideo).setOnClickListener { detectVideoOnPage() }

        NavHelper.setup(this, NavHelper.TAB_BROWSER)
        webView.loadUrl("https://m.youtube.com")
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    private fun isDownloadableLink(url: String): Boolean {
        val lower = url.lowercase().substringBefore('?')
        val exts = listOf(
            ".mp4", ".mkv", ".webm", ".mp3", ".wav", ".m4a", ".flac",
            ".pdf", ".zip", ".rar", ".7z", ".apk", ".exe",
            ".jpg", ".jpeg", ".png", ".gif", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx"
        )
        return exts.any { lower.endsWith(it) } && URLUtil.isNetworkUrl(url)
    }

    private fun askToDownload(url: String) {
        AlertDialog.Builder(this)
            .setTitle("Download this file?")
            .setMessage(url)
            .setPositiveButton("Download") { _, _ ->
                DownloadService.enqueue(this, url)
                Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun detectVideoOnPage() {
        val js = "(function(){var out=[];" +
            "document.querySelectorAll('video').forEach(function(v){" +
            "if(v.currentSrc) out.push(v.currentSrc);" +
            "v.querySelectorAll('source').forEach(function(s){if(s.src) out.push(s.src);});});" +
            "return JSON.stringify(out);})()"
        webView.evaluateJavascript(js) { result ->
            try {
                val clean = result?.trim('"')?.replace("\\\"", "\"") ?: "[]"
                val urls = Regex("\"(https?://[^\"]+)\"").findAll(clean)
                    .map { it.groupValues[1] }.distinct().toList()
                if (urls.isEmpty()) {
                    Toast.makeText(
                        this,
                        "No direct video found on this page. Try Share to the app instead.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@evaluateJavascript
                }
                val labels = urls.mapIndexed { i, u -> "Video ${i + 1} (${u.takeLast(30)})" }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("Videos found on this page")
                    .setItems(labels) { _, which ->
                        DownloadService.enqueue(this, urls[which])
                        Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not read this page", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
