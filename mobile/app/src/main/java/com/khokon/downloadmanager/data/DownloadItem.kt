package com.khokon.downloadmanager.data

/** One download, stored in SQLite and shown in the list. */
data class DownloadItem(
    val id: Long = 0,
    val url: String,
    var filename: String,
    var category: String,
    var totalBytes: Long = -1,
    var downloadedBytes: Long = 0,
    var status: String = STATUS_QUEUED,
    var filePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    var error: String? = null
) {
    val progress: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f

    companion object {
        const val STATUS_QUEUED = "Queued"
        const val STATUS_DOWNLOADING = "Downloading"
        const val STATUS_PAUSED = "Paused"
        const val STATUS_COMPLETED = "Completed"
        const val STATUS_ERROR = "Error"
        const val STATUS_CANCELLED = "Cancelled"
    }
}
