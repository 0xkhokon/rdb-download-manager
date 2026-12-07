package com.khokon.downloadmanager.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Local SQLite store for downloads and history.
 * History is simply the rows whose status is Completed, so nothing is lost
 * when the app is closed. No account, no server, everything stays on the phone.
 */
class DownloadDbHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_URL TEXT NOT NULL,
                $COL_FILENAME TEXT NOT NULL,
                $COL_CATEGORY TEXT NOT NULL,
                $COL_TOTAL INTEGER NOT NULL DEFAULT -1,
                $COL_DOWNLOADED INTEGER NOT NULL DEFAULT 0,
                $COL_STATUS TEXT NOT NULL,
                $COL_PATH TEXT,
                $COL_CREATED INTEGER NOT NULL,
                $COL_ERROR TEXT
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1: no migration needed yet.
    }

    fun insert(item: DownloadItem): Long {
        val values = ContentValues().apply {
            put(COL_URL, item.url)
            put(COL_FILENAME, item.filename)
            put(COL_CATEGORY, item.category)
            put(COL_TOTAL, item.totalBytes)
            put(COL_DOWNLOADED, item.downloadedBytes)
            put(COL_STATUS, item.status)
            put(COL_PATH, item.filePath)
            put(COL_CREATED, item.createdAt)
            put(COL_ERROR, item.error)
        }
        return writableDatabase.insert(TABLE, null, values)
    }

    fun update(item: DownloadItem) {
        val values = ContentValues().apply {
            put(COL_FILENAME, item.filename)
            put(COL_CATEGORY, item.category)
            put(COL_TOTAL, item.totalBytes)
            put(COL_DOWNLOADED, item.downloadedBytes)
            put(COL_STATUS, item.status)
            put(COL_PATH, item.filePath)
            put(COL_ERROR, item.error)
        }
        writableDatabase.update(TABLE, values, "$COL_ID = ?", arrayOf(item.id.toString()))
    }

    fun updateProgress(id: Long, downloaded: Long, total: Long, status: String) {
        val values = ContentValues().apply {
            put(COL_DOWNLOADED, downloaded)
            put(COL_TOTAL, total)
            put(COL_STATUS, status)
        }
        writableDatabase.update(TABLE, values, "$COL_ID = ?", arrayOf(id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete(TABLE, "$COL_ID = ?", arrayOf(id.toString()))
    }

    fun get(id: Long): DownloadItem? {
        readableDatabase.query(
            TABLE, null, "$COL_ID = ?", arrayOf(id.toString()), null, null, null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return fromCursor(cursor)
        }
    }

    fun getAll(): List<DownloadItem> {
        val list = ArrayList<DownloadItem>()
        readableDatabase.query(TABLE, null, null, null, null, null, "$COL_CREATED DESC")
            .use { cursor ->
                while (cursor.moveToNext()) list.add(fromCursor(cursor))
            }
        return list
    }

    fun getCompleted(query: String = ""): List<DownloadItem> {
        val selection: String?
        val args: Array<String>?
        if (query.isBlank()) {
            selection = "$COL_STATUS = ?"
            args = arrayOf(DownloadItem.STATUS_COMPLETED)
        } else {
            selection = "$COL_STATUS = ? AND $COL_FILENAME LIKE ?"
            args = arrayOf(DownloadItem.STATUS_COMPLETED, "%$query%")
        }
        val list = ArrayList<DownloadItem>()
        readableDatabase.query(TABLE, null, selection, args, null, null, "$COL_CREATED DESC")
            .use { cursor ->
                while (cursor.moveToNext()) list.add(fromCursor(cursor))
            }
        return list
    }

    fun clearCompleted() {
        writableDatabase.delete(TABLE, "$COL_STATUS = ?", arrayOf(DownloadItem.STATUS_COMPLETED))
    }

    fun clearAll() {
        writableDatabase.delete(TABLE, null, null)
    }

    private fun fromCursor(cursor: android.database.Cursor): DownloadItem {
        fun col(name: String) = cursor.getColumnIndexOrThrow(name)
        return DownloadItem(
            id = cursor.getLong(col(COL_ID)),
            url = cursor.getString(col(COL_URL)),
            filename = cursor.getString(col(COL_FILENAME)),
            category = cursor.getString(col(COL_CATEGORY)),
            totalBytes = cursor.getLong(col(COL_TOTAL)),
            downloadedBytes = cursor.getLong(col(COL_DOWNLOADED)),
            status = cursor.getString(col(COL_STATUS)),
            filePath = cursor.getString(col(COL_PATH)),
            createdAt = cursor.getLong(col(COL_CREATED)),
            error = cursor.getString(col(COL_ERROR))
        )
    }

    companion object {
        private const val DATABASE_NAME = "download_manager.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE = "downloads"
        private const val COL_ID = "id"
        private const val COL_URL = "url"
        private const val COL_FILENAME = "filename"
        private const val COL_CATEGORY = "category"
        private const val COL_TOTAL = "total_bytes"
        private const val COL_DOWNLOADED = "downloaded_bytes"
        private const val COL_STATUS = "status"
        private const val COL_PATH = "file_path"
        private const val COL_CREATED = "created_at"
        private const val COL_ERROR = "error"
    }
}
