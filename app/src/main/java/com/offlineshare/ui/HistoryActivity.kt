package com.offlineshare.ui

import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.NetworkUtils
import com.offlineshare.utils.Prefs

class HistoryActivity : BaseActivity() {
    private lateinit var list: RecyclerView
    private lateinit var tvEmpty: MaterialTextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF3F6FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.history)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        root.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.history_clear)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(12), dp(16), dp(8))
            }
            setOnClickListener {
                Prefs.clearHistory(this@HistoryActivity)
                reload()
                Toast.makeText(this@HistoryActivity, R.string.history_cleared, Toast.LENGTH_SHORT).show()
            }
        })
        tvEmpty = MaterialTextView(this).apply {
            text = getString(R.string.history_empty)
            setTextColor(0xFF64748B.toInt())
            setPadding(dp(20), dp(24), dp(20), dp(8))
            visibility = android.view.View.GONE
        }
        root.addView(tvEmpty)
        list = RecyclerView(this).apply { layoutManager = LinearLayoutManager(this@HistoryActivity) }
        root.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        reload()
    }

    private fun reload() {
        val items = Prefs.getHistory(this)
        tvEmpty.visibility = if (items.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        list.adapter = object : RecyclerView.Adapter<VH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
                val card = MaterialCardView(parent.context).apply {
                    radius = dp(16).toFloat()
                    cardElevation = 3f
                    layoutParams = ViewGroup.MarginLayoutParams(MATCH, WRAP).apply {
                        setMargins(dp(12), dp(6), dp(12), dp(6))
                    }
                    setContentPadding(dp(14), dp(12), dp(14), dp(12))
                }
                val tv = MaterialTextView(parent.context).apply {
                    setTextColor(0xFF0F172A.toInt())
                    textSize = 14f
                }
                card.addView(tv)
                return VH(card, tv)
            }
            override fun getItemCount() = items.size
            override fun onBindViewHolder(h: VH, pos: Int) {
                val it = items[pos]
                val whenStr = if (it.time > 0) {
                    java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.SHORT, java.text.DateFormat.SHORT
                    ).format(java.util.Date(it.time))
                } else ""
                val dirLabel = when (it.direction) {
                    "received" -> getString(R.string.history_received)
                    "sent" -> getString(R.string.history_sent)
                    else -> it.direction
                }
                h.tv.text = "${it.name}\n$dirLabel · ${NetworkUtils.formatSize(it.bytes)}\n$whenStr"
            }
        }
    }

    private class VH(card: MaterialCardView, val tv: MaterialTextView) : RecyclerView.ViewHolder(card)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
