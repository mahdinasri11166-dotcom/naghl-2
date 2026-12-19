package com.offlineshare.ui

import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.slider.Slider
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Compress video with FFmpeg (CRF-based H.264) without requiring internet.
 */
class VideoCompressActivity : BaseActivity() {
    private var uri: Uri? = null
    private lateinit var tv: MaterialTextView
    private lateinit var slider: Slider
    private var quality = 28 // CRF: lower = better quality / larger file

    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        uri = u
        tv.text = u?.lastPathSegment ?: getString(R.string.compress_pick)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.compress_title)
            setBackgroundColor(0xFFC62828.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.compress_hint)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setTextColor(0xFF64748B.toInt())
        })
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.compress_pick)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), 8, dp(16), 8)
            }
            setOnClickListener { pick.launch(arrayOf("video/*")) }
        })
        tv = MaterialTextView(this).apply {
            text = getString(R.string.compress_pick)
            setPadding(dp(16), 8, dp(16), 8)
        }
        root.addView(tv)
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.compress_quality)
            setPadding(dp(16), 8, dp(16), 0)
        })
        slider = Slider(this).apply {
            valueFrom = 18f
            valueTo = 36f
            value = 28f
            stepSize = 1f
            setPadding(dp(16), 0, dp(16), 0)
            addOnChangeListener { _, v, _ -> quality = v.toInt() }
        }
        root.addView(slider)
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.compress_run)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), 12, dp(16), 8)
            }
            setOnClickListener { runCompress() }
        })
        setContentView(root)
    }

    private fun runCompress() {
        val u = uri
        if (u == null) {
            Toast.makeText(this, R.string.compress_pick, Toast.LENGTH_SHORT).show()
            return
        }
        tv.text = getString(R.string.compress_running)
        lifecycleScope.launch {
            try {
                val out = withContext(Dispatchers.IO) { compress(u, quality) }
                if (out != null) {
                    tv.text = getString(
                        R.string.compress_done,
                        NetworkUtils.formatSize(out.length()),
                        out.name
                    )
                    Toast.makeText(this@VideoCompressActivity, out.absolutePath, Toast.LENGTH_LONG).show()
                } else {
                    tv.text = getString(R.string.compress_fail)
                }
            } catch (e: Exception) {
                tv.text = e.message
            }
        }
    }

    private fun compress(uri: Uri, crf: Int): File? {
        val cacheIn = File(cacheDir, "vin_${System.currentTimeMillis()}.mp4")
        contentResolver.openInputStream(uri)?.use { ins ->
            FileOutputStream(cacheIn).use { outs -> ins.copyTo(outs) }
        } ?: return null
        val out = File(
            getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: filesDir,
            "compressed_${System.currentTimeMillis()}.mp4"
        )
        out.parentFile?.mkdirs()
        val cmd = "-y -i \"${cacheIn.absolutePath}\" -c:v libx264 -preset veryfast -crf $crf -c:a aac -b:a 128k \"${out.absolutePath}\""
        val session = FFmpegKit.execute(cmd)
        cacheIn.delete()
        return if (ReturnCode.isSuccess(session.returnCode) && out.exists() && out.length() > 0) out else {
            out.delete()
            null
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
