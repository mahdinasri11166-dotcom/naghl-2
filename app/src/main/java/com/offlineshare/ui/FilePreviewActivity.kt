package com.offlineshare.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import java.io.BufferedReader
import java.io.InputStreamReader

class FilePreviewActivity : BaseActivity() {
    private lateinit var tv: MaterialTextView
    private lateinit var img: ImageView
    private lateinit var btnPrev: MaterialButton
    private lateinit var btnNext: MaterialButton
    private var pdfRenderer: PdfRenderer? = null
    private var pdfPfd: ParcelFileDescriptor? = null
    private var pageIndex = 0

    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) open(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.preview_title)
            setBackgroundColor(0xFF37474F.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.preview_pick)
            setOnClickListener {
                pick.launch(
                    arrayOf(
                        "text/*", "image/*", "application/pdf",
                        "application/msword",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.ms-excel",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/vnd.ms-powerpoint",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        "*/*"
                    )
                )
            }
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(8), dp(16), dp(4))
            }
        })
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnPrev = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "◀"
            isEnabled = false
            setOnClickListener { showPdfPage(pageIndex - 1) }
        }
        btnNext = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "▶"
            isEnabled = false
            setOnClickListener { showPdfPage(pageIndex + 1) }
        }
        nav.addView(btnPrev, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(16), 0, dp(4), 0) })
        nav.addView(btnNext, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(4), 0, dp(16), 0) })
        root.addView(nav)
        img = ImageView(this).apply { adjustViewBounds = true }
        root.addView(img, LinearLayout.LayoutParams(MATCH, WRAP))
        val scroll = ScrollView(this)
        tv = MaterialTextView(this).apply {
            setPadding(dp(16), dp(12), dp(16), dp(16))
            textSize = 14f
            setTextIsSelectable(true)
            text = getString(R.string.preview_hint)
        }
        scroll.addView(tv)
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
    }

    private fun closePdf() {
        try { pdfRenderer?.close() } catch (_: Exception) {}
        try { pdfPfd?.close() } catch (_: Exception) {}
        pdfRenderer = null
        pdfPfd = null
        btnPrev.isEnabled = false
        btnNext.isEnabled = false
    }

    private fun open(uri: Uri) {
        closePdf()
        img.setImageDrawable(null)
        val type = contentResolver.getType(uri)?.lowercase().orEmpty()
        val name = uri.lastPathSegment.orEmpty().lowercase()
        try {
            when {
                type.startsWith("image/") || name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp") -> {
                    contentResolver.openInputStream(uri)?.use {
                        img.setImageBitmap(BitmapFactory.decodeStream(it))
                        tv.text = name
                    }
                }
                type == "application/pdf" || name.endsWith(".pdf") -> {
                    pdfPfd = contentResolver.openFileDescriptor(uri, "r")
                    pdfRenderer = PdfRenderer(pdfPfd!!)
                    pageIndex = 0
                    showPdfPage(0)
                }
                type.startsWith("text/") || name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".csv") || name.endsWith(".log") -> {
                    contentResolver.openInputStream(uri)?.use { input ->
                        tv.text = BufferedReader(InputStreamReader(input)).readText().take(80_000)
                    }
                }
                else -> {
                    try {
                        startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, type.ifEmpty { "*/*" })
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        })
                        tv.text = getString(R.string.preview_external)
                    } catch (_: Exception) {
                        tv.text = getString(R.string.preview_unsupported)
                    }
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun showPdfPage(index: Int) {
        val renderer = pdfRenderer ?: return
        if (index < 0 || index >= renderer.pageCount) return
        pageIndex = index
        val page = renderer.openPage(index)
        val bmp = Bitmap.createBitmap(
            page.width.coerceAtLeast(1),
            page.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        page.close()
        img.setImageBitmap(bmp)
        tv.text = getString(R.string.preview_pdf_pages, renderer.pageCount) + " · ${index + 1}/${renderer.pageCount}"
        btnPrev.isEnabled = index > 0
        btnNext.isEnabled = index < renderer.pageCount - 1
    }

    override fun onDestroy() {
        closePdf()
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
