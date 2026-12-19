package com.offlineshare.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.NetworkUtils
import java.io.File

/**
 * Lightweight full-device file browser with media categories.
 */
class FileManagerActivity : BaseActivity() {
    private enum class Cat { IMAGES, VIDEO, AUDIO, APK, DOCS, DOWNLOADS }

    private lateinit var list: RecyclerView
    private lateinit var tvInfo: MaterialTextView
    private lateinit var etSearch: EditText
    private var cat = Cat.IMAGES
    private var items: List<Item> = emptyList()
    private var allItems: List<Item> = emptyList()

    data class Item(val name: String, val path: String, val size: Long, val mimeHint: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.file_manager_title)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        tvInfo = MaterialTextView(this).apply {
            setPadding(dp(16), dp(10), dp(16), dp(6))
            setTextColor(0xFF64748B.toInt())
            text = getString(R.string.file_manager_hint)
        }
        root.addView(tvInfo)
        val chips = ChipGroup(this).apply {
            isSingleSelection = true
            setPadding(dp(12), 0, dp(12), dp(8))
        }
        listOf(
            Cat.IMAGES to R.string.fm_images,
            Cat.VIDEO to R.string.fm_video,
            Cat.AUDIO to R.string.fm_audio,
            Cat.APK to R.string.fm_apk,
            Cat.DOCS to R.string.fm_docs,
            Cat.DOWNLOADS to R.string.fm_downloads
        ).forEach { (c, label) ->
            chips.addView(Chip(this).apply {
                text = getString(label)
                isCheckable = true
                isChecked = c == Cat.IMAGES
                setOnClickListener {
                    cat = c
                    reload()
                }
            })
        }
        root.addView(chips)
        etSearch = EditText(this).apply {
            hint = context.getString(R.string.fm_search)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(0xFFFFFFFF.toInt())
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { filterList() }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        root.addView(
            etSearch,
            LinearLayout.LayoutParams(MATCH, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(12), 0, dp(12), dp(8))
            }
        )
        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@FileManagerActivity)
        }
        root.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        reload()
    }

    private fun reload() {
        allItems = when (cat) {
            Cat.IMAGES -> queryMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            Cat.VIDEO -> queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            Cat.AUDIO -> queryMedia(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            Cat.APK -> scanExt(listOf("apk"))
            Cat.DOCS -> scanExt(listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt"))
            Cat.DOWNLOADS -> scanDir(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
        }
        filterList()
    }

    private fun filterList() {
        val q = if (::etSearch.isInitialized) etSearch.text?.toString()?.trim().orEmpty() else ""
        items = if (q.isEmpty()) {
            allItems
        } else {
            allItems.filter { entry ->
                entry.name.contains(q, ignoreCase = true) || entry.path.contains(q, ignoreCase = true)
            }
        }
        if (::tvInfo.isInitialized) {
            tvInfo.text = getString(R.string.file_manager_count, items.size)
        }
        if (!::list.isInitialized) return
        list.adapter = object : RecyclerView.Adapter<VH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
                val tv = MaterialTextView(parent.context).apply {
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    setBackgroundColor(0xFFFFFFFF.toInt())
                    setTextColor(0xFF0F172A.toInt())
                }
                return VH(tv)
            }
            override fun getItemCount() = items.size
            override fun onBindViewHolder(holder: VH, position: Int) {
                val entry = items[position]
                val tv = holder.itemView as MaterialTextView
                tv.text = entry.name + "\n" + NetworkUtils.formatSize(entry.size) + " · " + entry.path
                tv.setOnClickListener { openPath(entry.path) }
                tv.setOnLongClickListener {
                    sharePath(entry.path)
                    true
                }
            }
        }
    }

    private fun queryMedia(uri: Uri): List<Item> {
        val out = mutableListOf<Item>()
        val proj = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.SIZE
        )
        try {
            contentResolver.query(
                uri, proj, null, null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { c ->
                val iName = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val iData = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                val iSize = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                var n = 0
                while (c.moveToNext() && n < 500) {
                    val name = if (iName >= 0) c.getString(iName) ?: continue else continue
                    val path = if (iData >= 0) c.getString(iData) ?: continue else continue
                    val size = if (iSize >= 0) c.getLong(iSize) else 0L
                    out.add(Item(name, path, size, ""))
                    n++
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, e.message, Toast.LENGTH_SHORT).show()
        }
        return out
    }

    private fun scanExt(exts: List<String>): List<Item> {
        val roots = listOfNotNull(
            Environment.getExternalStorageDirectory(),
            getExternalFilesDir(null)?.parentFile?.parentFile
        )
        val out = mutableListOf<Item>()
        fun walk(dir: File, depth: Int) {
            if (depth > 4 || out.size > 400) return
            val files = dir.listFiles() ?: return
            for (f in files) {
                if (out.size > 400) return
                if (f.isDirectory) {
                    if (!f.name.startsWith(".")) walk(f, depth + 1)
                } else {
                    val e = f.extension.lowercase()
                    if (e in exts) out.add(Item(f.name, f.absolutePath, f.length(), e))
                }
            }
        }
        roots.forEach { walk(it, 0) }
        return out.sortedByDescending { it.size }
    }

    private fun scanDir(dir: File?): List<Item> {
        if (dir == null || !dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { f -> f.lastModified() }
            ?.map { f -> Item(f.name, f.absolutePath, f.length(), f.extension) }
            ?: emptyList()
    }

    private fun openPath(path: String) {
        try {
            val f = File(path)
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this, "$packageName.fileprovider", f
            )
            val mime = contentResolver.getType(uri) ?: "*/*"
            startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (e: Exception) {
            Toast.makeText(this, e.message ?: path, Toast.LENGTH_SHORT).show()
        }
    }

    private fun sharePath(path: String) {
        try {
            val f = File(path)
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this, "$packageName.fileprovider", f
            )
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND)
                        .setType("*/*")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    getString(R.string.share)
                )
            )
        } catch (e: Exception) {
            Toast.makeText(this, e.message, Toast.LENGTH_SHORT).show()
        }
    }

    private class VH(v: android.view.View) : RecyclerView.ViewHolder(v)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    }
}
