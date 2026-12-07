package com.khokon.downloadmanager.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.khokon.downloadmanager.R
import com.khokon.downloadmanager.data.DownloadDbHelper
import com.khokon.downloadmanager.data.DownloadItem
import com.khokon.downloadmanager.data.FormatUtils
import java.io.File

/** Completed downloads, with search, open, share and delete. */
class HistoryActivity : AppCompatActivity() {

    private lateinit var db: DownloadDbHelper
    private lateinit var adapter: HistoryAdapter
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)
        db = DownloadDbHelper(this)

        adapter = HistoryAdapter(
            emptyList(),
            onOpen = { FileOpener.open(this, it) },
            onShare = { FileOpener.share(this, it) },
            onDelete = { item -> confirmDelete(item) }
        )
        findViewById<RecyclerView>(R.id.recyclerHistory).apply {
            layoutManager = LinearLayoutManager(this@HistoryActivity)
            adapter = this@HistoryActivity.adapter
        }

        findViewById<EditText>(R.id.etSearch).addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString().orEmpty()
                refresh()
            }

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        findViewById<Button>(R.id.btnClearHistory).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Clear history?")
                .setMessage("This removes the history entries. Files already downloaded stay on the phone.")
                .setPositiveButton("Clear") { _, _ ->
                    db.clearCompleted()
                    refresh()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        NavHelper.setup(this, NavHelper.TAB_HISTORY)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        adapter.update(db.getCompleted(query))
    }

    private fun confirmDelete(item: DownloadItem) {
        AlertDialog.Builder(this)
            .setTitle("Delete?")
            .setMessage("${item.filename}\n\nDelete the file from the phone too?")
            .setPositiveButton("Delete file + entry") { _, _ ->
                deleteFileIfLocal(item)
                db.delete(item.id)
                refresh()
            }
            .setNeutralButton("Entry only") { _, _ ->
                db.delete(item.id)
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteFileIfLocal(item: DownloadItem) {
        val path = item.filePath ?: return
        if (!path.startsWith("content://")) {
            try {
                File(path).delete()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not delete the file", Toast.LENGTH_SHORT).show()
            }
        }
        // Files saved through MediaStore (content://) cannot be deleted by
        // path; the user can remove them from the Downloads folder.
    }

    private class HistoryAdapter(
        private var items: List<DownloadItem>,
        private val onOpen: (DownloadItem) -> Unit,
        private val onShare: (DownloadItem) -> Unit,
        private val onDelete: (DownloadItem) -> Unit
    ) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

        fun update(newItems: List<DownloadItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_history, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val name: TextView = view.findViewById(R.id.tvFileName)
            private val details: TextView = view.findViewById(R.id.tvDetails)
            private val btnOpen: Button = view.findViewById(R.id.btnOpen)
            private val btnShare: Button = view.findViewById(R.id.btnShare)
            private val btnDelete: Button = view.findViewById(R.id.btnDelete)

            fun bind(item: DownloadItem) {
                name.text = item.filename
                details.text = "${item.category}  •  ${FormatUtils.formatSize(item.totalBytes)}"
                btnOpen.setOnClickListener { onOpen(item) }
                btnShare.setOnClickListener { onShare(item) }
                btnDelete.setOnClickListener { onDelete(item) }
            }
        }
    }
}
