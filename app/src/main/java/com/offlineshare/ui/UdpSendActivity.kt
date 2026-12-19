package com.offlineshare.ui

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.network.UdpTransfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Send a single file over the NAGU UDP protocol to a peer IP.
 */
class UdpSendActivity : BaseActivity() {

    private lateinit var etIp: TextInputEditText
    private lateinit var bar: ProgressBar
    private lateinit var tv: MaterialTextView
    private var uri: Uri? = null

    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        uri = u
        tv.text = if (u != null) {
            getString(R.string.udp_file_picked)
        } else {
            getString(R.string.udp_need_ip_file)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.tool_udp_send)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })

        val til = TextInputLayout(this).apply {
            hint = getString(R.string.udp_peer_ip)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(12), dp(16), dp(4))
            }
        }
        etIp = TextInputEditText(this)
        til.addView(etIp)
        root.addView(til)

        root.addView(btn(getString(R.string.udp_pick_file)) {
            pick.launch(arrayOf("*/*"))
        })
        root.addView(btn(getString(R.string.udp_send)) { send() })

        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(8), dp(16), dp(4))
            }
        }
        root.addView(bar)

        tv = MaterialTextView(this).apply {
            setPadding(dp(16), dp(12), dp(16), dp(16))
            textSize = 14f
            setTextColor(0xFF334155.toInt())
        }
        root.addView(tv)
        setContentView(root)
    }

    private fun send() {
        val ip = etIp.text?.toString()?.trim().orEmpty()
        val fileUri = uri
        if (ip.isEmpty() || fileUri == null) {
            Toast.makeText(this, R.string.udp_need_ip_file, Toast.LENGTH_SHORT).show()
            return
        }
        bar.visibility = View.VISIBLE
        bar.progress = 0
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    UdpTransfer.sendFile(
                        context = this@UdpSendActivity,
                        uri = fileUri,
                        targetIp = ip,
                        onProgress = { progress ->
                            runOnUiThread {
                                bar.progress = progress.percent
                                tv.text = getString(
                                    R.string.udp_progress,
                                    progress.percent,
                                    progress.done / 1024
                                )
                            }
                        }
                    )
                }
                tv.text = getString(R.string.udp_send_done)
            } catch (e: Exception) {
                tv.text = getString(R.string.udp_error, e.message ?: "")
            }
        }
    }

    private fun btn(text: String, onClick: () -> Unit): MaterialButton {
        return MaterialButton(this).apply {
            this.text = text
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(8), dp(16), dp(4))
            }
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
