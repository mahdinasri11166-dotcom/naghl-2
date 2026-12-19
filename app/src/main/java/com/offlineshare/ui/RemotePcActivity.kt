package com.offlineshare.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Remote control client for Naghl Now PC Agent (Windows 7–11).
 * Shows live screen and maps touch → mouse, software keys → keyboard.
 */
class RemotePcActivity : BaseActivity() {
    private lateinit var img: ImageView
    private lateinit var tvInfo: MaterialTextView
    private lateinit var etHost: TextInputEditText
    private var streamJob: Job? = null
    private var screenW = 1920
    private var screenH = 1080
    private var frameW = 960
    private var frameH = 540
    private var connected = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B1220.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.remote_pc_title)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        tvInfo = MaterialTextView(this).apply {
            text = getString(R.string.remote_pc_hint)
            setTextColor(0xFFCBD5E1.toInt())
            setPadding(dp(14), dp(10), dp(14), dp(6))
            textSize = 13f
        }
        root.addView(tvInfo)
        val til = TextInputLayout(this).apply {
            hint = getString(R.string.remote_pc_host)
            setPadding(dp(14), 0, dp(14), 0)
            boxBackgroundColor = 0xFF1E293B.toInt()
        }
        etHost = TextInputEditText(this).apply {
            setText("192.168.1.1:8765")
            setTextColor(0xFFFFFFFF.toInt())
        }
        til.addView(etHost)
        root.addView(til)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(14), dp(8), dp(14), dp(4))
        }
        row.addView(MaterialButton(this).apply {
            text = getString(R.string.remote_pc_connect)
            setOnClickListener { startStream() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.remote_pc_stop)
            setOnClickListener { stopStream() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
        })
        root.addView(row)
        img = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(0xFF000000.toInt())
            isClickable = true
            setOnTouchListener { v, e -> handleTouch(v, e); true }
        }
        root.addView(img, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val keys = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(6), dp(8), dp(10))
        }
        listOf(
            "Esc" to { sendKey("escape") },
            "Tab" to { sendKey("tab") },
            "Enter" to { sendKey("enter") },
            "⌫" to { sendKey("backspace") },
            "⌨" to { promptText() }
        ).forEach { (label, action) ->
            keys.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = label
                textSize = 12f
                setOnClickListener { action() }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(4)
                }
            })
        }
        root.addView(keys)
        setContentView(root)
    }

    private fun baseUrl(): String {
        var h = etHost.text?.toString()?.trim().orEmpty()
        if (h.isEmpty()) return ""
        if (!h.contains("://")) h = "http://$h"
        return h.trimEnd('/')
    }

    private fun startStream() {
        val base = baseUrl()
        if (base.isEmpty()) {
            Toast.makeText(this, R.string.remote_pc_host, Toast.LENGTH_SHORT).show()
            return
        }
        stopStream()
        connected = true
        tvInfo.text = getString(R.string.remote_pc_connecting)
        streamJob = lifecycleScope.launch {
            // info
            withContext(Dispatchers.IO) {
                try {
                    val conn = open("$base/info")
                    val body = conn.inputStream.bufferedReader().readText()
                    val j = JSONObject(body)
                    screenW = j.optInt("w", screenW)
                    screenH = j.optInt("h", screenH)
                    withContext(Dispatchers.Main) {
                        tvInfo.text = getString(
                            R.string.remote_pc_connected,
                            j.optString("name", "PC"),
                            screenW, screenH
                        )
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        tvInfo.text = getString(R.string.remote_pc_error, e.message ?: "")
                        connected = false
                    }
                    return@withContext
                }
            }
            while (isActive && connected) {
                try {
                    val bmp = withContext(Dispatchers.IO) { fetchFrame(base) }
                    if (bmp != null) {
                        img.setImageBitmap(bmp)
                    }
                } catch (e: Exception) {
                    tvInfo.text = getString(R.string.remote_pc_error, e.message ?: "")
                }
                delay(120) // ~8 fps to keep LAN light
            }
        }
    }

    private fun stopStream() {
        connected = false
        streamJob?.cancel()
        streamJob = null
        tvInfo.text = getString(R.string.remote_pc_hint)
    }

    private fun open(url: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 8000
            setRequestProperty("Connection", "keep-alive")
        }
    }

    private fun fetchFrame(base: String): Bitmap? {
        val conn = open("$base/frame")
        if (conn.responseCode !in 200..299) return null
        screenW = conn.getHeaderField("X-Screen-Width")?.toIntOrNull() ?: screenW
        screenH = conn.getHeaderField("X-Screen-Height")?.toIntOrNull() ?: screenH
        frameW = conn.getHeaderField("X-Frame-Width")?.toIntOrNull() ?: frameW
        frameH = conn.getHeaderField("X-Frame-Height")?.toIntOrNull() ?: frameH
        return conn.inputStream.use { BitmapFactory.decodeStream(it) }
    }

    private fun handleTouch(v: View, e: MotionEvent) {
        if (!connected) return
        val drawable = img.drawable ?: return
        val vw = v.width.toFloat().coerceAtLeast(1f)
        val vh = v.height.toFloat().coerceAtLeast(1f)
        val dw = drawable.intrinsicWidth.toFloat().coerceAtLeast(1f)
        val dh = drawable.intrinsicHeight.toFloat().coerceAtLeast(1f)
        val scale = minOf(vw / dw, vh / dh)
        val shownW = dw * scale
        val shownH = dh * scale
        val offX = (vw - shownW) / 2f
        val offY = (vh - shownH) / 2f
        val lx = ((e.x - offX) / shownW).coerceIn(0f, 1f)
        val ly = ((e.y - offY) / shownH).coerceIn(0f, 1f)
        val sx = lx * screenW
        val sy = ly * screenH
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> postInput(JSONObject().put("type", "down").put("x", sx).put("y", sy).put("button", "left"))
            MotionEvent.ACTION_MOVE -> postInput(JSONObject().put("type", "move").put("x", sx).put("y", sy))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                postInput(JSONObject().put("type", "up").put("x", sx).put("y", sy).put("button", "left"))
        }
    }

    private fun sendKey(key: String) {
        if (!connected) return
        postInput(JSONObject().put("type", "key").put("key", key))
    }

    private fun promptText() {
        if (!connected) return
        val et = EditText(this).apply { hint = "Text" }
        AlertDialog.Builder(this)
            .setTitle(R.string.remote_pc_type)
            .setView(et)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val text = et.text?.toString().orEmpty()
                if (text.isNotEmpty()) postInput(JSONObject().put("type", "text").put("text", text))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun postInput(body: JSONObject) {
        val base = baseUrl()
        if (base.isEmpty()) return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val conn = open("$base/input").apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) {}
        }
    }

    override fun onDestroy() {
        stopStream()
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    }
}
