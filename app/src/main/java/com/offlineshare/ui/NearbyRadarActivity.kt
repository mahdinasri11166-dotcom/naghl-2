package com.offlineshare.ui

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.network.DiscoveredPeer
import com.offlineshare.network.LanScanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Continuous nearby discovery ("radar") — one tap connects to Receive screen.
 */
class NearbyRadarActivity : BaseActivity() {
    private lateinit var list: RecyclerView
    private lateinit var tv: MaterialTextView
    private lateinit var spinner: CircularProgressIndicator
    private var scanner: LanScanner? = null
    private var peers: List<DiscoveredPeer> = emptyList()
    private var rescanJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.radar_title)
            setBackgroundColor(0xFF00897B.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        tv = MaterialTextView(this).apply {
            text = getString(R.string.radar_hint)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setTextColor(0xFF64748B.toInt())
        }
        root.addView(tv)
        spinner = CircularProgressIndicator(this).apply {
            isIndeterminate = true
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                setMargins(dp(16), dp(8), dp(16), dp(8))
            }
        }
        root.addView(spinner)
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.radar_rescan)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), 0, dp(16), dp(8))
            }
            setOnClickListener { startScan() }
        })
        list = RecyclerView(this).apply { layoutManager = LinearLayoutManager(this@NearbyRadarActivity) }
        root.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        startScan()
        // auto-refresh every 4s
        rescanJob = lifecycleScope.launch {
            while (isActive) {
                delay(4000)
                // scanner already continuous; just refresh label
                tv.text = getString(R.string.radar_found, peers.size)
            }
        }
    }

    private fun startScan() {
        scanner?.stop()
        tv.text = getString(R.string.radar_scanning)
        spinner.visibility = android.view.View.VISIBLE
        scanner = LanScanner { found ->
            runOnUiThread {
                peers = found
                tv.text = getString(R.string.radar_found, found.size)
                spinner.visibility = if (found.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                list.adapter = object : RecyclerView.Adapter<VH>() {
                    override fun onCreateViewHolder(p: ViewGroup, v: Int) =
                        VH(MaterialButton(p.context).apply {
                            layoutParams = ViewGroup.LayoutParams(MATCH, WRAP)
                        })
                    override fun getItemCount() = peers.size
                    override fun onBindViewHolder(h: VH, pos: Int) {
                        val peer = peers[pos]
                        val b = h.itemView as MaterialButton
                        b.text = "${peer.name.ifBlank { peer.ip }} · ${peer.ip}:${peer.port}"
                        b.setOnClickListener {
                            val addr = "${peer.ip}:${peer.port}"
                            startActivity(Intent(this@NearbyRadarActivity, ReceiveActivity::class.java).apply {
                                putExtra(ReceiveActivity.EXTRA_ADDRESS, addr)
                            })
                            Toast.makeText(this@NearbyRadarActivity, addr, Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    }
                }
                // one peer → optional auto
                if (found.size == 1) {
                    // show only, user taps (safer than auto finish)
                }
            }
        }
        scanner?.start()
    }

    override fun onDestroy() {
        rescanJob?.cancel()
        scanner?.stop()
        super.onDestroy()
    }

    private class VH(v: android.view.View) : RecyclerView.ViewHolder(v)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
