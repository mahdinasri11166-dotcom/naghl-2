package com.offlineshare.ui

import android.os.Bundle
import android.os.Environment
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.network.UdpTransfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class UdpReceiveActivity : BaseActivity() {
    private lateinit var tv: MaterialTextView
    private lateinit var bar: ProgressBar
    private var receiver: UdpTransfer.Receiver? = null
    private var listening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.udp_recv_title)
            setBackgroundColor(0xFF00695C.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.udp_recv_hint, UdpTransfer.PORT)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setTextColor(0xFF64748B.toInt())
        })
        root.addView(btn(getString(R.string.udp_listen)) { toggle() })
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = android.view.View.GONE
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(dp(16), dp(8), dp(16), 0)
        })
        tv = MaterialTextView(this).apply {
            setPadding(dp(16), dp(12), dp(16), dp(16))
            textSize = 14f
            text = getString(R.string.udp_idle)
        }
        root.addView(tv)
        setContentView(root)
    }

    private fun toggle() {
        if (listening) {
            receiver?.stop()
            receiver = null
            listening = false
            tv.text = getString(R.string.udp_idle)
            return
        }
        val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
        listening = true
        bar.visibility = android.view.View.VISIBLE
        tv.text = getString(R.string.udp_listening, UdpTransfer.PORT)
        receiver = UdpTransfer.Receiver(
            destDir = File(dir, "udp"),
            onFile = { f ->
                runOnUiThread {
                    tv.text = getString(R.string.udp_saved, f.absolutePath)
                    bar.progress = 100
                }
            },
            onProgress = { p ->
                runOnUiThread { bar.progress = p.percent }
            },
            onError = { msg ->
                runOnUiThread { tv.text = getString(R.string.udp_error, msg) }
            }
        )
        receiver?.start()
    }

    override fun onDestroy() {
        receiver?.stop()
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun btn(text: String, onClick: () -> Unit) = MaterialButton(this).apply {
        this.text = text
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(dp(16), dp(8), dp(16), dp(4))
        }
    }
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
