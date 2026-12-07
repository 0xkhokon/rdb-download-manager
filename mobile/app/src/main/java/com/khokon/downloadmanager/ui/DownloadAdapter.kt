package com.khokon.downloadmanager.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.khokon.downloadmanager.R
import com.khokon.downloadmanager.data.DownloadItem
import com.khokon.downloadmanager.data.FormatUtils

class DownloadAdapter(
    private var items: List<DownloadItem>,
    private val onPause: (DownloadItem) -> Unit,
    private val onResume: (DownloadItem) -> Unit,
    private val onCancel: (DownloadItem) -> Unit,
    private val onOpen: (DownloadItem) -> Unit
) : RecyclerView.Adapter<DownloadAdapter.ViewHolder>() {

    fun update(newItems: List<DownloadItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_download, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val name: TextView = view.findViewById(R.id.tvFileName)
        private val details: TextView = view.findViewById(R.id.tvDetails)
        private val status: TextView = view.findViewById(R.id.tvStatus)
        private val progress: ProgressBar = view.findViewById(R.id.progressBar)
        private val btnPause: Button = view.findViewById(R.id.btnPause)
        private val btnResume: Button = view.findViewById(R.id.btnResume)
        private val btnDelete: Button = view.findViewById(R.id.btnDelete)
        private val btnOpen: Button = view.findViewById(R.id.btnOpen)

        fun bind(item: DownloadItem) {
            name.text = item.filename
            val sizeText = if (item.totalBytes > 0) {
                "${FormatUtils.formatSize(item.downloadedBytes)} / ${FormatUtils.formatSize(item.totalBytes)}"
            } else {
                FormatUtils.formatSize(item.downloadedBytes)
            }
            details.text = "${item.category}  •  $sizeText  •  ${FormatUtils.formatPercent(item.progress)}"
            val errorText = if (item.status == DownloadItem.STATUS_ERROR && !item.error.isNullOrBlank()) {
                " — ${item.error}"
            } else {
                ""
            }
            status.text = item.status + errorText
            progress.progress = (item.progress * 100).toInt()
            progress.visibility = if (item.status == DownloadItem.STATUS_COMPLETED) View.GONE else View.VISIBLE

            btnPause.visibility =
                if (item.status == DownloadItem.STATUS_DOWNLOADING) View.VISIBLE else View.GONE
            btnResume.visibility =
                if (item.status == DownloadItem.STATUS_PAUSED || item.status == DownloadItem.STATUS_ERROR) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
            btnOpen.visibility =
                if (item.status == DownloadItem.STATUS_COMPLETED) View.VISIBLE else View.GONE

            btnPause.setOnClickListener { onPause(item) }
            btnResume.setOnClickListener { onResume(item) }
            btnDelete.setOnClickListener { onCancel(item) }
            btnOpen.setOnClickListener { onOpen(item) }
        }
    }
}
