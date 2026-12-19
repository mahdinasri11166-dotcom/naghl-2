package com.offlineshare.ui

import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.widget.LinearLayout
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Free space + clear app cache / temp transfer files. */
class StorageCleanerActivity : BaseActivity() {
    private lateinit var tv: MaterialTextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = column()
        root.addView(toolbar(getString(R.string.storage_title)))
        tv = MaterialTextView(this).apply {
            setPadding(dp(16), dp(16), dp(16), dp(8))
            textSize = 15f
            setTextColor(0xFF0F172A.toInt())
        }
        root.addView(tv)
        root.addView(btn(getString(R.string.storage_refresh)) { refresh() })
        root.addView(btn(getString(R.string.storage_clear_cache)) { clearCache() })
        root.addView(btn(getString(R.string.storage_clear_temp)) { clearTemp() })
        root.addView(btn(getString(R.string.storage_clear_strip)) { clearStrip() })
        setContentView(root)
        refresh()
    }

    private fun refresh() {
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                val path = Environment.getDataDirectory()
                val stat = StatFs(path.path)
                val free = stat.availableBlocksLong * stat.blockSizeLong
                val total = stat.blockCountLong * stat.blockSizeLong
                val cache = dirSize(cacheDir) + (externalCacheDir?.let { dirSize(it) } ?: 0)
                val temp = dirSize(File(getExternalFilesDir(null), "tmp")) +
                    dirSize(File(getExternalFilesDir(null), "strip_cache"))
                buildString {
                    append(getString(R.string.storage_free, format(free), format(total)))
                    append("\n")
                    append(getString(R.string.storage_cache, format(cache)))
                    append("\n")
                    append(getString(R.string.storage_temp, format(temp)))
                    append("\n\n")
                    append(getString(R.string.storage_hint))
                }
            }
            tv.text = text
        }
    }

    private fun clearCache() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                cacheDir.deleteRecursively()
                cacheDir.mkdirs()
                externalCacheDir?.deleteRecursively()
                externalCacheDir?.mkdirs()
            }
            Toast.makeText(this@StorageCleanerActivity, R.string.storage_done, Toast.LENGTH_SHORT).show()
            refresh()
        }
    }

    private fun clearStrip() {
        lifecycleScope.launch {
            val n = withContext(Dispatchers.IO) {
                var c = 0
                listOf("strip_cache", "tmp", "vin_").forEach { name ->
                    // no-op pattern
                }
                val dirs = listOfNotNull(
                    File(cacheDir, "strip_cache"),
                    File(getExternalFilesDir(null), "strip_cache"),
                    File(cacheDir, "tmp")
                )
                dirs.forEach { d ->
                    d.listFiles()?.forEach { f -> if (f.delete()) c++ }
                }
                // leftover compress inputs
                cacheDir.listFiles()?.forEach { f ->
                    if (f.name.startsWith("vin_") || f.name.startsWith("v_")) {
                        if (f.delete()) c++
                    }
                }
                c
            }
            Toast.makeText(this@StorageCleanerActivity, getString(R.string.storage_cleared_n, n), Toast.LENGTH_SHORT).show()
            refresh()
        }
    }

    private fun clearTemp() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                listOf("tmp", "strip_cache", "pdf", "locked").forEach {
                    File(getExternalFilesDir(null), it).deleteRecursively()
                }
            }
            Toast.makeText(this@StorageCleanerActivity, R.string.storage_done, Toast.LENGTH_SHORT).show()
            refresh()
        }
    }

    private fun dirSize(f: File?): Long {
        if (f == null || !f.exists()) return 0
        if (f.isFile) return f.length()
        return f.listFiles()?.sumOf { dirSize(it) } ?: 0
    }

    private fun format(b: Long): String {
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        return when {
            b >= gb -> "%.2f GB".format(b / gb)
            b >= mb -> "%.1f MB".format(b / mb)
            else -> "%.0f KB".format(b / kb)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(0xFFF5F7FB.toInt())
    }
    private fun toolbar(title: String) = MaterialToolbar(this).apply {
        this.title = title
        setBackgroundColor(0xFF1565C0.toInt())
        setTitleTextColor(0xFFFFFFFF.toInt())
        setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
        setNavigationIconTint(0xFFFFFFFF.toInt())
        setNavigationOnClickListener { finish() }
    }
    private fun btn(text: String, onClick: () -> Unit) = MaterialButton(this).apply {
        this.text = text
        setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(dp(16), dp(6), dp(16), dp(6))
        layoutParams = lp
    }
}
