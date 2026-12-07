package com.khokon.downloadmanager.ui

import android.app.Activity
import android.content.Intent
import android.widget.Button
import com.khokon.downloadmanager.R

/** Wires the shared bottom navigation bar used by every screen. */
object NavHelper {

    const val TAB_DOWNLOADS = 0
    const val TAB_HISTORY = 1
    const val TAB_BROWSER = 2
    const val TAB_SETTINGS = 3

    fun setup(activity: Activity, currentTab: Int) {
        fun go(tab: Int, target: Class<*>) {
            if (tab == currentTab) return
            activity.startActivity(Intent(activity, target))
            activity.finish()
        }
        activity.findViewById<Button>(R.id.navDownloads)?.setOnClickListener {
            go(TAB_DOWNLOADS, MainActivity::class.java)
        }
        activity.findViewById<Button>(R.id.navHistory)?.setOnClickListener {
            go(TAB_HISTORY, HistoryActivity::class.java)
        }
        activity.findViewById<Button>(R.id.navBrowser)?.setOnClickListener {
            go(TAB_BROWSER, BrowserActivity::class.java)
        }
        activity.findViewById<Button>(R.id.navSettings)?.setOnClickListener {
            go(TAB_SETTINGS, SettingsActivity::class.java)
        }
    }
}
