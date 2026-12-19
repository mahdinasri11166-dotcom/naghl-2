package com.offlineshare.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class SimpleUriAdapter(private val context: Context) :
    RecyclerView.Adapter<SimpleUriAdapter.VH>() {

    private val items = mutableListOf<Uri>()

    fun submit(list: List<Uri>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val tv = TextView(parent.context).apply {
            textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
            textDirection = android.view.View.TEXT_DIRECTION_LOCALE
            setPadding(24, 24, 24, 24)
            textSize = 15f
        }
        return VH(tv)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val uri = items[position]
        holder.text.text = getName(uri) ?: uri.toString()
    }

    override fun getItemCount() = items.size

    private fun getName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    class VH(val text: TextView) : RecyclerView.ViewHolder(text)
}
