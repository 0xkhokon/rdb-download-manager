package com.khokon.downloadmanager.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.khokon.downloadmanager.R
import com.khokon.downloadmanager.data.CategoryUtil
import com.khokon.downloadmanager.data.DownloadDbHelper
import com.khokon.downloadmanager.data.DownloadItem
import com.khokon.downloadmanager.network.VideoResolver
import com.khokon.downloadmanager.service.DownloadService

/**
 * Home screen: paste a link, download, and see the download list.
 * The list refreshes from SQLite once a second while this screen is open,
 * so progress and speed stay live without any server.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var db: DownloadDbHelper
    private lateinit var adapter: DownloadAdapter
    private lateinit var urlInput: EditText
    private val handler = Handler(Looper.getMainLooper())
    private var filter = "All"

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshList()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        db = DownloadDbHelper(this)
        urlInput = findViewById(R.id.etUrl)

        findViewById<Button>(R.id.btnPaste).setOnClickListener { pasteFromClipboard() }
        findViewById<Button>(R.id.btnDownload).setOnClickListener { addFromInput() }
        setupFilterChips()

        adapter = DownloadAdapter(
            emptyList(),
            onPause = { DownloadService.pause(this, it.id) },
            onResume = { DownloadService.resume(this, it.id) },
            onCancel = { confirmDelete(it) },
            onOpen = { FileOpener.open(this, it) }
        )
        findViewById<RecyclerView>(R.id.recyclerDownloads).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }

        NavHelper.setup(this, NavHelper.TAB_DOWNLOADS)
        requestNotificationPermission()
        handleSharedText(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleSharedText(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshList()
        handler.post(refreshRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refreshRunnable)
    }

    private fun handleSharedText(intent: Intent?) {
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val url = extractUrl(text)
        if (url != null) urlInput.setText(url)
    }

    private fun extractUrl(text: String): String? {
        val match = Regex("https?://\\S+").find(text) ?: return null
        return match.value.trimEnd('.', ',', ')')
    }

    private fun pasteFromClipboard() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
        if (text.isNullOrEmpty()) {
            Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
        } else {
            urlInput.setText(text)
        }
    }

    private fun addFromInput() {
        val url = urlInput.text.toString().trim()
        if (url.isEmpty()) {
            Toast.makeText(this, "Paste a link first / আগে একটা লিংক দিন", Toast.LENGTH_SHORT).show()
            return
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(this, "Link must start with http:// or https://", Toast.LENGTH_SHORT).show()
            return
        }
        if (VideoResolver.isVideoSite(url)) {
            askVideoQuality(url)
        } else {
            DownloadService.enqueue(this, url)
            urlInput.text.clear()
            Toast.makeText(this, "Download started / ডাউনলোড শুরু হয়েছে", Toast.LENGTH_SHORT).show()
        }
        refreshList()
    }

    /** YouTube / Facebook link: try to read the available qualities first. */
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
                            "This video could not be read on the phone. " +
                                "It may need a login, or YouTube/Facebook may have changed " +
                                "their page.\n\nTry the PC version or the website, where " +
                                "yt-dlp reads it properly. You can also paste a direct " +
                                "video file link (.mp4) instead."
                        )
                        .setPositiveButton("OK", null)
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
                        urlInput.text.clear()
                        Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }.start()
    }

    private fun setupFilterChips() {
        val container = findViewById<android.widget.LinearLayout>(R.id.chipRow)
        container.removeAllViews()
        for (name in CategoryUtil.all) {
            val chip = Button(this).apply {
                text = name
                setOnClickListener {
                    filter = name
                    refreshList()
                }
            }
            container.addView(chip)
        }
    }

    private fun refreshList() {
        val all = db.getAll()
        val shown = if (filter == "All") all else all.filter { it.category == filter }
        adapter.update(shown)
    }

    private fun confirmDelete(item: DownloadItem) {
        AlertDialog.Builder(this)
            .setTitle("Delete download?")
            .setMessage(item.filename)
            .setPositiveButton("Delete") { _, _ ->
                if (item.status == DownloadItem.STATUS_DOWNLOADING ||
                    item.status == DownloadItem.STATUS_QUEUED ||
                    item.status == DownloadItem.STATUS_PAUSED
                ) {
                    DownloadService.cancel(this, item.id)
                } else {
                    db.delete(item.id)
                }
                refreshList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 100
                )
            }
        }
    }

    companion object {
        fun launch(context: Context) {
            context.startActivity(Intent(context, MainActivity::class.java))
        }
    }
}
