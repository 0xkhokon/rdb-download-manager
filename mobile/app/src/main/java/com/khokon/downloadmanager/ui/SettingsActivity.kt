package com.khokon.downloadmanager.ui

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.khokon.downloadmanager.R
import com.khokon.downloadmanager.data.DownloadDbHelper
import com.khokon.downloadmanager.service.DownloadService

/** Settings: simultaneous downloads, storage info, clear data, about. */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val prefs = getSharedPreferences(DownloadService.PREFS, Context.MODE_PRIVATE)
        val seekBar: SeekBar = findViewById(R.id.seekMaxConcurrent)
        val tvValue: TextView = findViewById(R.id.tvMaxConcurrent)
        seekBar.max = 4 // 1..5
        seekBar.progress = prefs.getInt(DownloadService.KEY_MAX_CONCURRENT, 3) - 1
        tvValue.text = "Max simultaneous downloads: ${seekBar.progress + 1}"
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvValue.text = "Max simultaneous downloads: ${progress + 1}"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                prefs.edit()
                    .putInt(DownloadService.KEY_MAX_CONCURRENT, (seekBar?.progress ?: 2) + 1)
                    .apply()
            }
        })

        findViewById<TextView>(R.id.tvStorageInfo).text =
            "Files are saved in Downloads / DownloadManager / <Category> " +
                "(Video, Audio, App, Document, Image, Other).\n\n" +
                "YouTube and Facebook videos: share the video link to this app, " +
                "or open the video in the in-app Browser. Some videos need a " +
                "login or are protected, and cannot be downloaded on a phone. " +
                "Those work on the PC version and the website, where yt-dlp " +
                "reads them properly."

        findViewById<Button>(R.id.btnClearHistory).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Clear all history and downloads?")
                .setMessage("This removes every entry from the list. Files already saved stay on the phone.")
                .setPositiveButton("Clear") { _, _ ->
                    DownloadDbHelper(this).clearAll()
                    Toast.makeText(this, "Cleared", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        findViewById<TextView>(R.id.tvAbout).text =
            "Download Manager v1.0 (Android)\n" +
                "No ads. No account. No data leaves your phone."

        NavHelper.setup(this, NavHelper.TAB_SETTINGS)
    }
}
