package com.offlineshare.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textview.MaterialTextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import com.offlineshare.R
import com.offlineshare.utils.TessDataManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * PDF → editable Word with strong Persian/Arabic OCR via Tesseract (fas/ara)
 * and ML Kit for Latin. Outputs .doc (HTML Word) + .txt
 */
class PdfToWordActivity : BaseActivity() {
    private lateinit var tv: MaterialTextView
    private lateinit var bar: LinearProgressIndicator
    private var langMode = Lang.FA_AR

    private enum class Lang(val tess: String) {
        FA("fas"),
        AR("ara"),
        FA_AR("fas+ara"),
        EN("eng"),
        ALL("fas+ara+eng")
    }

    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) convert(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.pdf_to_word_title)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.pdf_to_word_ocr_hint_v2)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setTextColor(0xFF64748B.toInt())
        })
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.pdf_ocr_lang)
            setPadding(dp(16), dp(4), dp(16), dp(4))
            setTextColor(0xFF0F172A.toInt())
        })
        val chips = ChipGroup(this).apply {
            isSingleSelection = true
            setPadding(dp(12), 0, dp(12), dp(8))
        }
        fun addChip(label: String, mode: Lang, checked: Boolean = false) {
            chips.addView(Chip(this).apply {
                text = label
                isCheckable = true
                isChecked = checked
                setOnClickListener { langMode = mode }
            })
        }
        addChip(getString(R.string.pdf_lang_fa), Lang.FA)
        addChip(getString(R.string.pdf_lang_ar), Lang.AR)
        addChip(getString(R.string.pdf_lang_fa_ar), Lang.FA_AR, true)
        addChip(getString(R.string.pdf_lang_en), Lang.EN)
        addChip(getString(R.string.pdf_lang_all), Lang.ALL)
        root.addView(chips)
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.pdf_to_word_pick)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(8), dp(16), dp(8))
            }
            setOnClickListener { pick.launch(arrayOf("application/pdf")) }
        })
        bar = LinearProgressIndicator(this).apply {
            isIndeterminate = false
            max = 100
            progress = 0
            visibility = android.view.View.GONE
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(8), dp(16), dp(8))
            }
        }
        root.addView(bar)
        tv = MaterialTextView(this).apply {
            setPadding(dp(16), dp(8), dp(16), dp(16))
            setTextColor(0xFF0F172A.toInt())
        }
        root.addView(tv)
        setContentView(root)
    }

    private fun convert(uri: Uri) {
        bar.visibility = android.view.View.VISIBLE
        bar.progress = 0
        tv.text = getString(R.string.pdf_to_word_running)
        val emptyTpl = getString(R.string.pdf_to_word_empty_page)
        val headerTpl = getString(R.string.pdf_to_word_page_header)
        val mode = langMode
        lifecycleScope.launch {
            try {
                // 1) Ensure tessdata for RTL scripts
                val needTess = mode != Lang.EN
                if (needTess) {
                    val langs = mode.tess.split("+")
                    tv.text = getString(R.string.pdf_ocr_preparing)
                    val err = withContext(Dispatchers.IO) {
                        TessDataManager.ensure(this@PdfToWordActivity, langs) { }
                    }
                    if (err != null) {
                        tv.text = getString(R.string.pdf_ocr_model_fail, err)
                        Toast.makeText(this@PdfToWordActivity, R.string.pdf_ocr_need_net, Toast.LENGTH_LONG).show()
                        return@launch
                    }
                }

                val result = withContext(Dispatchers.IO) {
                    ocrPdf(uri, mode, emptyTpl, headerTpl) { page, total ->
                        runOnUiThread {
                            bar.progress = ((page * 100) / total.coerceAtLeast(1)).coerceIn(0, 100)
                            tv.text = getString(R.string.pdf_to_word_page_progress, page, total)
                        }
                    }
                }
                tv.text = getString(
                    R.string.pdf_to_word_ocr_done,
                    result.pages,
                    result.chars,
                    result.doc.absolutePath,
                    result.txt.absolutePath
                )
                Toast.makeText(this@PdfToWordActivity, result.doc.name, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                tv.text = getString(R.string.toast_error, e.message ?: "")
            } finally {
                bar.visibility = android.view.View.GONE
            }
        }
    }

    private data class OcrOut(val doc: File, val txt: File, val pages: Int, val chars: Int)

    private fun ocrPdf(
        uri: Uri,
        mode: Lang,
        emptyTpl: String,
        headerTpl: String,
        onProgress: (Int, Int) -> Unit
    ): OcrOut {
        val fd = contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("cannot open pdf")
        val renderer = PdfRenderer(fd)
        val pageTexts = mutableListOf<String>()
        val total = renderer.pageCount.coerceAtLeast(1)

        var tess: TessBaseAPI? = null
        val mlKit = if (mode == Lang.EN || mode == Lang.ALL) {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        } else null

        try {
            if (mode != Lang.EN) {
                tess = TessBaseAPI()
                // parent of tessdata/
                val dataPath = filesDir.absolutePath + "/"
                val ok = tess.init(dataPath, mode.tess)
                if (!ok) throw IllegalStateException("tess_init_failed")
                tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
                tess.setVariable(TessBaseAPI.VAR_CHAR_BLACKLIST, "")
            }

            for (i in 0 until renderer.pageCount) {
                onProgress(i + 1, total)
                val page = renderer.openPage(i)
                // High scale for RTL OCR accuracy
                val scale = 4
                val w = (page.width * scale).coerceIn(1, 4000)
                val h = (page.height * scale).coerceIn(1, 5000)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(bmp).drawColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()

                val enhanced = enhanceForOcr(bmp)
                if (enhanced !== bmp) bmp.recycle()

                val text = when (mode) {
                    Lang.EN -> ocrMlKit(mlKit, enhanced)
                    Lang.FA, Lang.AR, Lang.FA_AR -> ocrTess(tess, enhanced)
                    Lang.ALL -> {
                        val a = ocrTess(tess, enhanced)
                        val b = ocrMlKit(mlKit, enhanced)
                        mergeTexts(a, b)
                    }
                }
                enhanced.recycle()
                pageTexts.add(
                    if (text.isNotBlank()) text
                    else java.lang.String.format(emptyTpl, i + 1)
                )
            }
        } finally {
            try { tess?.recycle() } catch (_: Exception) {}
            try { mlKit?.close() } catch (_: Exception) {}
            try { renderer.close() } catch (_: Exception) {}
            try { fd.close() } catch (_: Exception) {}
        }

        val fullText = pageTexts.joinToString("\n\n")
        val dir = getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS) ?: filesDir
        dir.mkdirs()
        val stamp = System.currentTimeMillis()
        val txtFile = File(dir, "naghl_ocr_$stamp.txt")
        FileOutputStream(txtFile).use { it.write(fullText.toByteArray(Charsets.UTF_8)) }

        val docFile = File(dir, "naghl_ocr_$stamp.doc")
        val rtl = mode == Lang.FA || mode == Lang.AR || mode == Lang.FA_AR || mode == Lang.ALL
        val html = buildDocHtml(pageTexts, headerTpl, rtl)
        FileOutputStream(docFile).use { it.write(html.toByteArray(Charsets.UTF_8)) }
        return OcrOut(docFile, txtFile, pageTexts.size, fullText.length)
    }

    private fun ocrTess(api: TessBaseAPI?, bmp: Bitmap): String {
        if (api == null) return ""
        return try {
            api.setImage(bmp)
            val t = api.utF8Text?.trim().orEmpty()
            // normalize Arabic/Persian presentation forms lightly
            t.replace("\u200c", "\u200c") // keep ZWNJ
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex(" *\\n *"), "\n")
                .trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun ocrMlKit(client: com.google.mlkit.vision.text.TextRecognizer?, bmp: Bitmap): String {
        if (client == null) return ""
        return try {
            // Must run blocking — already on IO
            val task = client.process(InputImage.fromBitmap(bmp, 0))
            // Await without coroutine: use Tasks.await via blocking
            com.google.android.gms.tasks.Tasks.await(task).text?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun mergeTexts(a: String, b: String): String {
        if (a.isBlank()) return b
        if (b.isBlank()) return a
        // Prefer longer (usually more complete OCR)
        return if (a.length >= b.length) a else "$a\n\n$b"
    }

    /** Grayscale + mild contrast to help Tesseract on scans. */
    private fun enhanceForOcr(src: Bitmap): Bitmap {
        return try {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint()
            val cm = ColorMatrix()
            cm.setSaturation(0f)
            val contrast = 1.15f
            val translate = (-0.1f * contrast + 0.1f) * 255
            val scale = floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
            cm.postConcat(ColorMatrix(scale))
            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(src, 0f, 0f, paint)
            out
        } catch (_: Exception) {
            src
        }
    }

    private fun buildDocHtml(pages: List<String>, headerTpl: String, rtl: Boolean): String {
        val dir = if (rtl) "rtl" else "auto"
        val sb = StringBuilder()
        sb.append(
            """
            <html xmlns:o="urn:schemas-microsoft-com:office:office"
                  xmlns:w="urn:schemas-microsoft-com:office:word"
                  xmlns="http://www.w3.org/TR/REC-html40">
            <head><meta charset="utf-8"><title>NaghlNow OCR</title>
            <!--[if gte mso 9]><xml><w:WordDocument><w:View>Print</w:View>
            <w:DocVars></w:DocVars></w:WordDocument></xml><![endif]-->
            <style>
              body{font-family:Tahoma,'Segoe UI',Arial;font-size:14pt;line-height:1.9;margin:2cm;direction:$dir}
              h2{font-size:12pt;color:#555;border-bottom:1px solid #ddd}
              p{margin:0 0 12px 0;text-align:justify}
            </style></head><body>
            """.trimIndent()
        )
        pages.forEachIndexed { idx, text ->
            sb.append("<h2>").append(escape(java.lang.String.format(headerTpl, idx + 1))).append("</h2>\n")
            text.split(Regex("\\n{2,}")).forEach { para ->
                val p = para.trim()
                if (p.isNotEmpty()) {
                    sb.append("<p>").append(escape(p).replace("\n", "<br/>")).append("</p>\n")
                }
            }
        }
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun escape(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
