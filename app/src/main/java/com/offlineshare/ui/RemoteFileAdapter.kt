package com.offlineshare.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.offlineshare.network.FileClient

class RemoteFileAdapter(
    private val onClick: (String) -> Unit
) : RecyclerView.Adapter<RemoteFileAdapter.VH>() {

    private val items = mutableListOf<FileClient.RemoteFile>()

    fun submit(list: List<FileClient.RemoteFile>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val tv = TextView(parent.context).apply {
            textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
            textDirection = android.view.View.TEXT_DIRECTION_LOCALE
            setPadding(32, 28, 32, 28)
            textSize = 16f
            setBackgroundResource(android.R.drawable.list_selector_background)
        }
        return VH(tv)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val sizeStr = if (item.size > 0) {
            val mb = item.size / (1024.0 * 1024.0)
            if (mb >= 1) "%.1f MB".format(mb) else "${item.size / 1024} KB"
        } else "?"
        holder.text.text = "${item.name}  ($sizeStr)"
        holder.text.setOnClickListener { onClick(item.name) }
    }

    override fun getItemCount() = items.size

    class VH(val text: TextView) : RecyclerView.ViewHolder(text)
}
