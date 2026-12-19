package com.offlineshare.ui

import android.os.Bundle
import android.os.Environment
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class MediaDownloadActivity : BaseActivity() {
    private lateinit var et: TextInputEditText
    private lateinit var tv: MaterialTextView
    private lateinit var bar: ProgressBar
    private lateinit var btn: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.downloader_title)
            setBackgroundColor(0xFFE65100.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.downloader_hint)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setTextColor(0xFF64748B.toInt())
        })
        val til = TextInputLayout(this).apply {
            hint = getString(R.string.downloader_url)
            setPadding(dp(16), 0, dp(16), 0)
        }
        et = TextInputEditText(this)
        til.addView(et)
        root.addView(til)
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = false
            visibility = android.view.View.GONE
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(dp(16), dp(8), dp(16), 0)
        })
        btn = MaterialButton(this).apply {
            text = getString(R.string.downloader_go)
            setOnClickListener { download() }
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(12), dp(16), dp(8))
            }
        }
        root.addView(btn)
        tv = MaterialTextView(this).apply {
            setPadding(dp(16), dp(8), dp(16), dp(16))
            textSize = 14f
        }
        root.addView(tv)
        setContentView(root)
    }

    private fun download() {
        val urlStr = et.text?.toString()?.trim().orEmpty()
        if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) {
            Toast.makeText(this, R.string.downloader_bad_url, Toast.LENGTH_SHORT).show()
            return
        }
        btn.isEnabled = false
        bar.visibility = android.view.View.VISIBLE
        bar.progress = 0
        tv.text = getString(R.string.processing)
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 120000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "NaghlNow/2.8")
                        setRequestProperty("Accept-Encoding", "identity")
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) return@withContext "HTTP $code"
                    val total = conn.contentLengthLong
                    val nameGuess = urlStr.substringAfterLast('/').substringBefore('?').ifBlank { "download.bin" }
                    val safe = nameGuess.take(80).replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                    val out = File(dir, safe.ifBlank { "file_${System.currentTimeMillis()}" })
                    conn.inputStream.use { input ->
                        FileOutputStream(out).use { fos ->
                            val buf = ByteArray(256 * 1024)
                            var read: Int
                            var done = 0L
                            var lastUi = 0L
                            while (input.read(buf).also { read = it } != -1) {
                                fos.write(buf, 0, read)
                                done += read
                                val now = System.currentTimeMillis()
                                if (now - lastUi > 200) {
                                    lastUi = now
                                    val pct = if (total > 0) ((done * 100) / total).toInt() else -1
                                    launch(Dispatchers.Main) {
                                        if (pct >= 0) {
                                            bar.isIndeterminate = false
                                            bar.progress = pct
                                            tv.text = "$pct% · ${done / 1024} KB"
                                        } else {
                                            bar.isIndeterminate = true
                                            tv.text = "${done / 1024} KB"
                                        }
                                    }
                                }
                            }
                        }
                    }
                    getString(R.string.downloader_saved, out.absolutePath)
                } catch (e: Exception) {
                    getString(R.string.weather_error, e.message ?: "")
                }
            }
            bar.isIndeterminate = false
            bar.progress = 100
            btn.isEnabled = true
            tv.text = result
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
