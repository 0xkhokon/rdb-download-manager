package com.khokon.downloadmanager.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.khokon.downloadmanager.R
import com.khokon.downloadmanager.network.VideoResolver
import com.khokon.downloadmanager.service.DownloadService

/**
 * Opened when the user Shares a link to this app from Chrome, YouTube,
 * Facebook or any other app (ACTION_SEND, text/plain).
 * Video links get a quality choice; anything else downloads directly.
 */
class AddDownloadActivity : AppCompatActivity() {

    private var sharedUrl: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_download)

        sharedUrl = extractUrl(intent?.getStringExtra(Intent.EXTRA_TEXT) ?: "")
        val tvUrl: TextView = findViewById(R.id.tvSharedUrl)
        tvUrl.text = sharedUrl ?: "No link found / কোনো লিংক পাওয়া যায়নি"

        findViewById<Button>(R.id.btnDownloadNow).setOnClickListener { downloadNow() }
        findViewById<Button>(R.id.btnOpenApp).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    private fun extractUrl(text: String): String? {
        val match = Regex("https?://\\S+").find(text) ?: return null
        return match.value.trimEnd('.', ',', ')')
    }

    private fun downloadNow() {
        val url = sharedUrl
        if (url.isNullOrEmpty()) {
            Toast.makeText(this, "No link found", Toast.LENGTH_SHORT).show()
            return
        }
        if (VideoResolver.isVideoSite(url)) {
            askVideoQuality(url)
        } else {
            DownloadService.enqueue(this, url)
            Toast.makeText(this, "Download started / ডাউনলোড শুরু হয়েছে", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    private fun askVideoQuality(url: String) {
        val loading = AlertDialog.Builder(this)
            .setTitle("Reading video... / ভিডিও পড়া হচ্ছে...")
            .setMessage("Please wait a moment.")
            .setCancelable(false)
            .create()
        loading.show()
        Thread {
            val formats = VideoResolver.resolve(url)
            runOnUiThread {
                loading.dismiss()
                if (formats.isEmpty()) {
                    AlertDialog.Builder(this)
                        .setTitle("Could not read this video")
                        .setMessage(
                            "This video could not be read on the phone. It may need a " +
                                "login, or YouTube/Facebook may have changed their page.\n\n" +
                                "Try the PC version or the website, where yt-dlp reads it " +
                                "properly. You can also paste a direct video file link (.mp4)."
                        )
                        .setPositiveButton("OK") { _, _ -> finish() }
                        .show()
                    return@runOnUiThread
                }
                val labels = formats.map { it.label }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("Choose quality / কোয়ালিটি বেছে নিন")
                    .setItems(labels) { _, which ->
                        val format = formats[which]
                        val filename = "video_${System.currentTimeMillis()}.${format.ext}"
                        DownloadService.enqueue(this, format.url, filename)
                        Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    }
                    .setNegativeButton("Cancel") { _, _ -> finish() }
                    .show()
            }
        }.start()
    }
}
