package com.khokon.downloadmanager.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.khokon.downloadmanager.R
import com.khokon.downloadmanager.data.CategoryUtil
import com.khokon.downloadmanager.data.DownloadDbHelper
import com.khokon.downloadmanager.data.DownloadItem
import com.khokon.downloadmanager.network.Downloader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Foreground service that runs downloads on worker threads.
 * The queue lives in SQLite, so a download survives the app being closed
 * and can be resumed later. At most [maxConcurrent] downloads run at once;
 * the rest stay Queued and start automatically when a slot frees up.
 */
class DownloadService : Service() {

    private lateinit var db: DownloadDbHelper
    private val executor = Executors.newCachedThreadPool()
    private val active = ConcurrentHashMap<Long, Downloader>()
    private val dispatcher = Executors.newSingleThreadExecutor()

    @Volatile
    private var running = false

    override fun onCreate() {
        super.onCreate()
        db = DownloadDbHelper(applicationContext)
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Download Manager is ready"))
        running = true
        dispatcher.execute { dispatchLoop() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> intent.getLongExtra(EXTRA_ID, -1).takeIf { it >= 0 }?.let { pause(it) }
            ACTION_CANCEL -> intent.getLongExtra(EXTRA_ID, -1).takeIf { it >= 0 }?.let { cancel(it) }
            ACTION_RESUME -> intent.getLongExtra(EXTRA_ID, -1).takeIf { it >= 0 }?.let { resume(it) }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        executor.shutdownNow()
        dispatcher.shutdownNow()
        super.onDestroy()
    }

    private fun maxConcurrent(): Int =
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_MAX_CONCURRENT, 3)
            .coerceIn(1, 5)

    private fun dispatchLoop() {
        while (running) {
            try {
                val activeCount = active.size
                if (activeCount < maxConcurrent()) {
                    val next = db.getAll()
                        .firstOrNull { it.status == DownloadItem.STATUS_QUEUED }
                    if (next != null) startJob(next)
                }
                updateNotification()
                if (active.isEmpty() &&
                    db.getAll().none {
                        it.status == DownloadItem.STATUS_QUEUED ||
                            it.status == DownloadItem.STATUS_DOWNLOADING
                    }
                ) {
                    // Idle: stop the service; a new download restarts it.
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return
                }
                Thread.sleep(1000)
            } catch (_: InterruptedException) {
                return
            } catch (_: Exception) {
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    return
                }
            }
        }
    }

    private fun startJob(item: DownloadItem) {
        val downloader = Downloader(applicationContext)
        active[item.id] = downloader
        db.updateProgress(item.id, item.downloadedBytes, item.totalBytes, DownloadItem.STATUS_DOWNLOADING)
        executor.execute {
            try {
                val finalPath = downloader.download(item) { downloaded, total ->
                    db.updateProgress(item.id, downloaded, total, DownloadItem.STATUS_DOWNLOADING)
                }
                active.remove(item.id)
                when {
                    downloader.cancelled.get() -> {
                        db.delete(item.id)
                    }
                    downloader.paused.get() -> {
                        val current = db.get(item.id)
                        if (current != null) {
                            db.updateProgress(item.id, current.downloadedBytes, current.totalBytes, DownloadItem.STATUS_PAUSED)
                        }
                    }
                    finalPath != null -> {
                        val done = db.get(item.id)
                        if (done != null) {
                            done.status = DownloadItem.STATUS_COMPLETED
                            done.filePath = finalPath
                            done.downloadedBytes = done.totalBytes.takeIf { it > 0 } ?: done.downloadedBytes
                            db.update(done)
                        }
                    }
                    else -> {
                        // Finished with no file and not paused/cancelled: treat as error.
                        val current = db.get(item.id)
                        if (current != null) {
                            current.status = DownloadItem.STATUS_ERROR
                            current.error = "Download ended unexpectedly"
                            db.update(current)
                        }
                    }
                }
            } catch (e: Exception) {
                active.remove(item.id)
                if (!downloader.cancelled.get()) {
                    val current = db.get(item.id)
                    if (current != null) {
                        current.status = DownloadItem.STATUS_ERROR
                        current.error = e.message ?: "Download failed"
                        db.update(current)
                    }
                } else {
                    db.delete(item.id)
                }
            }
        }
    }

    private fun pause(id: Long) {
        active[id]?.paused?.set(true)
    }

    private fun cancel(id: Long) {
        val dl = active[id]
        if (dl != null) {
            dl.cancelled.set(true)
        } else {
            db.delete(id)
        }
    }

    private fun resume(id: Long) {
        val item = db.get(id) ?: return
        if (item.status == DownloadItem.STATUS_PAUSED || item.status == DownloadItem.STATUS_ERROR) {
            db.updateProgress(id, item.downloadedBytes, item.totalBytes, DownloadItem.STATUS_QUEUED)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Download Manager")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_download)
            .setOngoing(true)
            .build()

    private fun updateNotification() {
        val downloading = db.getAll().count { it.status == DownloadItem.STATUS_DOWNLOADING }
        val queued = db.getAll().count { it.status == DownloadItem.STATUS_QUEUED }
        val text = when {
            downloading > 0 -> "Downloading $downloading file(s), $queued queued"
            queued > 0 -> "$queued download(s) queued"
            else -> "Download Manager is ready"
        }
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val CHANNEL_ID = "download_channel"
        const val NOTIFICATION_ID = 1
        const val PREFS = "download_manager_prefs"
        const val KEY_MAX_CONCURRENT = "max_concurrent"

        const val ACTION_PAUSE = "com.khokon.downloadmanager.PAUSE"
        const val ACTION_RESUME = "com.khokon.downloadmanager.RESUME"
        const val ACTION_CANCEL = "com.khokon.downloadmanager.CANCEL"
        const val EXTRA_ID = "download_id"

        /** Insert a new download and make sure the service is running. */
        fun enqueue(context: Context, url: String, filename: String? = null): Long {
            val db = DownloadDbHelper(context)
            val name = filename?.takeIf { it.isNotBlank() }
                ?: CategoryUtil.filenameFromUrl(url)
            val item = DownloadItem(
                url = url,
                filename = name,
                category = CategoryUtil.categoryFor(name)
            )
            val id = db.insert(item)
            val serviceIntent = Intent(context, DownloadService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
            return id
        }

        fun pause(context: Context, id: Long) {
            context.startService(
                Intent(context, DownloadService::class.java)
                    .setAction(ACTION_PAUSE).putExtra(EXTRA_ID, id)
            )
        }

        fun resume(context: Context, id: Long) {
            context.startService(
                Intent(context, DownloadService::class.java)
                    .setAction(ACTION_RESUME).putExtra(EXTRA_ID, id)
            )
        }

        fun cancel(context: Context, id: Long) {
            context.startService(
                Intent(context, DownloadService::class.java)
                    .setAction(ACTION_CANCEL).putExtra(EXTRA_ID, id)
            )
        }
    }
}
