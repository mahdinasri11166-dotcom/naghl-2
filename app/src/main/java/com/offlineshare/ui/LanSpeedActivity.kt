package com.offlineshare.ui

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.system.measureTimeMillis

/**
 * Simple LAN speed probe against a running Naghl Now HTTP server (/info then /list).
 */
class LanSpeedActivity : BaseActivity() {
    private lateinit var et: TextInputEditText
    private lateinit var tv: MaterialTextView
    private lateinit var bar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.tool_speed)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.speed_hint)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setTextColor(0xFF64748B.toInt())
        })
        val til = TextInputLayout(this).apply {
            hint = getString(R.string.server_address_hint)
            setPadding(dp(16), 0, dp(16), 0)
        }
        et = TextInputEditText(this)
        til.addView(et)
        root.addView(til)
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.speed_run)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(12), dp(16), dp(8))
            }
            setOnClickListener { runTest() }
        })
        bar = ProgressBar(this).apply { isIndeterminate = true; visibility = android.view.View.GONE }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(dp(16), 0, dp(16), 0)
        })
        tv = MaterialTextView(this).apply {
            setPadding(dp(16), dp(12), dp(16), dp(16))
            textSize = 15f
            setTextColor(0xFF0F172A.toInt())
        }
        root.addView(tv)
        setContentView(root)
    }

    private fun runTest() {
        var host = et.text?.toString()?.trim().orEmpty()
        if (host.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_address, Toast.LENGTH_SHORT).show()
            return
        }
        if (!host.startsWith("http")) host = "http://$host"
        host = host.trimEnd('/')
        bar.visibility = android.view.View.VISIBLE
        tv.text = getString(R.string.speed_running)
        lifecycleScope.launch {
            try {
                val (avg, minL, bps, totalBytes) = withContext(Dispatchers.IO) { probe(host) }
                tv.text = buildString {
                    appendLine(getString(R.string.speed_latency, avg.toInt(), minL.toInt()))
                    appendLine(getString(R.string.speed_throughput, NetworkUtils.formatSpeed(bps), totalBytes))
                    appendLine(getString(R.string.speed_note))
                }
            } catch (e: Exception) {
                tv.text = getString(R.string.toast_error, e.message ?: "")
            } finally {
                bar.visibility = android.view.View.GONE
            }
        }
    }

    private fun probe(base: String): Quad {
        val latencies = mutableListOf<Long>()
        repeat(5) {
            val ms = measureTimeMillis {
                val c = open("$base/info")
                c.inputStream.readBytes()
                c.disconnect()
            }
            latencies.add(ms)
        }
        var totalBytes = 0L
        val dlMs = measureTimeMillis {
            repeat(8) {
                val c = open("$base/list")
                totalBytes += c.inputStream.readBytes().size
                c.disconnect()
            }
        }.coerceAtLeast(1)
        val avgLat = latencies.average()
        val minLat = (latencies.minOrNull() ?: 0).toLong()
        val bps = (totalBytes * 1000L) / dlMs
        return Quad(avgLat, minLat, bps, totalBytes)
    }

    private data class Quad(val avg: Double, val min: Long, val bps: Long, val total: Long)

    private fun open(url: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 8000
            requestMethod = "GET"
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
