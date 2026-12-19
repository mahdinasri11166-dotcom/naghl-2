package com.offlineshare.ui

import android.net.wifi.p2p.WifiP2pDevice
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class PeerAdapter(
    private val onClick: (WifiP2pDevice) -> Unit
) : RecyclerView.Adapter<PeerAdapter.VH>() {

    private val items = mutableListOf<WifiP2pDevice>()

    fun submit(list: List<WifiP2pDevice>) {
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
        val d = items[position]
        val status = when (d.status) {
            WifiP2pDevice.AVAILABLE -> "آماده"
            WifiP2pDevice.CONNECTED -> "متصل"
            WifiP2pDevice.INVITED -> "دعوت‌شده"
            WifiP2pDevice.FAILED -> "ناموفق"
            else -> ""
        }
        holder.text.text = "${d.deviceName}  ($status)"
        holder.text.setOnClickListener { onClick(d) }
    }

    override fun getItemCount() = items.size

    class VH(val text: TextView) : RecyclerView.ViewHolder(text)
}
