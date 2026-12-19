package com.offlineshare.ui

import android.os.Bundle
import android.provider.MediaStore
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Find likely duplicate images by size + partial MD5 (first 64KB + last 64KB + size).
 */
class DuplicatePhotosActivity : BaseActivity() {
    private lateinit var list: RecyclerView
    private lateinit var tv: MaterialTextView
    private var groups: List<List<String>> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.dup_title)
            setBackgroundColor(0xFF6A1B9A.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        tv = MaterialTextView(this).apply {
            text = getString(R.string.dup_hint)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setTextColor(0xFF64748B.toInt())
        }
        root.addView(tv)
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.dup_scan)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(8), dp(16), dp(8))
            }
            setOnClickListener { scan() }
        })
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.dup_delete_extras)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), 0, dp(16), dp(8))
            }
            setOnClickListener { deleteExtras() }
        })
        list = RecyclerView(this).apply { layoutManager = LinearLayoutManager(this@DuplicatePhotosActivity) }
        root.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
    }

    private fun scan() {
        tv.text = getString(R.string.dup_scanning)
        lifecycleScope.launch {
            groups = withContext(Dispatchers.IO) { findDupes() }
            tv.text = getString(R.string.dup_result, groups.size, groups.sumOf { it.size - 1 })
            list.adapter = object : RecyclerView.Adapter<VH>() {
                override fun onCreateViewHolder(p: ViewGroup, v: Int) =
                    VH(MaterialTextView(p.context).apply {
                        setPadding(dp(16), dp(12), dp(16), dp(12))
                        setBackgroundColor(0xFFFFFFFF.toInt())
                    })
                override fun getItemCount() = groups.size
                override fun onBindViewHolder(h: VH, pos: Int) {
                    val g = groups[pos]
                    val sizes = g.map { File(it).length() }.sum()
                    (h.itemView as MaterialTextView).text =
                        getString(R.string.dup_group, g.size, NetworkUtils.formatSize(sizes)) +
                        "\n" + g.joinToString("\n") { File(it).name }
                }
            }
        }
    }

    private fun findDupes(): List<List<String>> {
        val paths = mutableListOf<String>()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        contentResolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE),
            null, null, null
        )?.use { c ->
            val iData = c.getColumnIndex(MediaStore.MediaColumns.DATA)
            val iSize = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
            var n = 0
            while (c.moveToNext() && n < 2000) {
                val path = if (iData >= 0) c.getString(iData) else null
                val size = if (iSize >= 0) c.getLong(iSize) else 0L
                if (path != null && size > 0 && File(path).exists()) paths.add(path)
                n++
            }
        }
        val map = linkedMapOf<String, MutableList<String>>()
        for (path in paths) {
            val f = File(path)
            val key = fingerprint(f)
            map.getOrPut(key) { mutableListOf() }.add(path)
        }
        return map.values.filter { it.size > 1 }.toList()
    }

    private fun fingerprint(f: File): String {
        val md = MessageDigest.getInstance("MD5")
        val size = f.length()
        md.update(size.toString().toByteArray())
        FileInputStream(f).use { ins ->
            val buf = ByteArray(65536)
            val n = ins.read(buf)
            if (n > 0) md.update(buf, 0, n)
            if (size > 131072) {
                ins.skip(size - 65536 - n.coerceAtLeast(0))
                val n2 = ins.read(buf)
                if (n2 > 0) md.update(buf, 0, n2)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun deleteExtras() {
        var deleted = 0
        for (g in groups) {
            // keep first, delete rest
            for (i in 1 until g.size) {
                if (File(g[i]).delete()) deleted++
            }
        }
        Toast.makeText(this, getString(R.string.dup_deleted, deleted), Toast.LENGTH_LONG).show()
        scan()
    }

    private class VH(v: android.view.View) : RecyclerView.ViewHolder(v)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
