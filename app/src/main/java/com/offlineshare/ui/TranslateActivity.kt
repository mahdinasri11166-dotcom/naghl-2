package com.offlineshare.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.Prefs
import com.offlineshare.utils.GoogleTranslateClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Full Google Translate UI: text + file → translate.googleapis.com (gtx) → result box.
 */
class TranslateActivity : BaseActivity() {

    private lateinit var etSource: TextInputEditText
    private lateinit var etResult: TextInputEditText
    private lateinit var spFrom: Spinner
    private lateinit var spTo: Spinner
    private lateinit var bar: LinearProgressIndicator
    private lateinit var tvStatus: MaterialTextView
    private var translateJob: kotlinx.coroutines.Job? = null

    private data class Lang(val code: String, val label: String)

    private val languages by lazy {
        listOf(
            Lang("auto", getString(R.string.tr_lang_auto)),
            Lang("fa", getString(R.string.tr_lang_fa)),
            Lang("ar", getString(R.string.tr_lang_ar)),
            Lang("en", getString(R.string.tr_lang_en)),
            Lang("zh-CN", getString(R.string.tr_lang_zh)),
            Lang("tr", getString(R.string.tr_lang_tr)),
            Lang("de", getString(R.string.tr_lang_de)),
            Lang("fr", getString(R.string.tr_lang_fr)),
            Lang("es", getString(R.string.tr_lang_es)),
            Lang("ru", getString(R.string.tr_lang_ru)),
            Lang("hi", getString(R.string.tr_lang_hi)),
            Lang("ur", getString(R.string.tr_lang_ur))
        )
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.translate_title)
            setBackgroundColor(0xFF00897B.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })

        val scroll = android.widget.ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(24))
        }

        content.addView(MaterialTextView(this).apply {
            text = getString(R.string.translate_hint)
            setTextColor(0xFF64748B.toInt())
            setPadding(0, 0, 0, dp(10))
        })

        // Language row
        val langRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        spFrom = Spinner(this)
        spTo = Spinner(this)
        val labels = languages.map { it.label }
        spFrom.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        spTo.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels.filter { it != getString(R.string.tr_lang_auto) })
        // default: auto → fa or en based on app lang
        val savedFrom = Prefs.getTranslateFrom(this)
        val fromIdx = languages.indexOfFirst { it.code == savedFrom }.coerceAtLeast(0)
        spFrom.setSelection(fromIdx)
        val toDefault = languages.indexOfFirst { it.code == "en" }.coerceAtLeast(1)
        // spTo list without auto — index 0 is fa
        spTo.setSelection(1) // English in filtered list roughly
        // Better: set by code
        val toCodes = languages.filter { it.code != "auto" }
        val savedTo = Prefs.getTranslateTo(this)
        val toIdxSaved = toCodes.indexOfFirst { it.code == savedTo }.let { if (it >= 0) it else toCodes.indexOfFirst { c -> c.code == "en" } }.coerceAtLeast(0)
        spTo.setSelection(toIdxSaved)

        langRow.addView(spFrom, LinearLayout.LayoutParams(0, WRAP, 1f))
        langRow.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "⇄"
            layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(4); marginEnd = dp(4) }
            setOnClickListener { swapLangs() }
        })
        langRow.addView(spTo, LinearLayout.LayoutParams(0, WRAP, 1f))
        content.addView(langRow)

        // Source card
        content.addView(card {
            addView(MaterialTextView(this@TranslateActivity).apply {
                text = getString(R.string.translate_source)
                setPadding(0, 0, 0, dp(6))
                setTextColor(0xFF0F172A.toInt())
            })
            val til = TextInputLayout(this@TranslateActivity).apply {
                hint = getString(R.string.translate_source_hint)
            }
            etSource = TextInputEditText(this@TranslateActivity).apply {
                minLines = 6
                maxLines = 12
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            }
            til.addView(etSource)
            addView(til)
        })

        // Actions
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
        }
        actions.addView(MaterialButton(this).apply {
            text = getString(R.string.translate_run)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6) }
            setOnClickListener { doTranslate() }
        })
        actions.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.translate_from_file)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            setOnClickListener {
                pickFile.launch(arrayOf("text/*", "application/json", "application/xml", "*/*"))
            }
        })
        content.addView(actions)

        val actions2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions2.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.translate_clear)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                etSource.setText("")
                etResult.setText("")
                tvStatus.text = ""
            }
        })
        actions2.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = getString(R.string.translate_paste)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            setOnClickListener { pasteClipboard() }
        })
        content.addView(actions2)

        bar = LinearProgressIndicator(this).apply {
            isIndeterminate = true
            visibility = android.view.View.GONE
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(0, dp(8), 0, dp(8))
            }
        }
        content.addView(bar)

        tvStatus = MaterialTextView(this).apply {
            setTextColor(0xFF64748B.toInt())
            setPadding(0, 0, 0, dp(6))
        }
        content.addView(tvStatus)

        // Result card
        content.addView(card {
            addView(MaterialTextView(this@TranslateActivity).apply {
                text = getString(R.string.translate_result)
                setPadding(0, 0, 0, dp(6))
                setTextColor(0xFF0F172A.toInt())
            })
            val til = TextInputLayout(this@TranslateActivity).apply {
                hint = getString(R.string.translate_result_hint)
            }
            etResult = TextInputEditText(this@TranslateActivity).apply {
                minLines = 6
                maxLines = 14
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            }
            til.addView(etResult)
            addView(til)
            addView(MaterialButton(this@TranslateActivity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = getString(R.string.translate_copy)
                layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
                setOnClickListener { copyResult() }
            })
            val row = LinearLayout(this@TranslateActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(MaterialButton(this@TranslateActivity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = getString(R.string.translate_save)
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6); topMargin = dp(6) }
                setOnClickListener { saveResult() }
            })
            row.addView(MaterialButton(this@TranslateActivity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = getString(R.string.translate_share)
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { topMargin = dp(6) }
                setOnClickListener { shareResult() }
            })
            addView(row)
        })

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)

        // Intent text share
        intent?.getStringExtra(IntentExtra.TEXT)?.let {
            etSource.setText(it)
        }
    }

    private fun card(block: LinearLayout.() -> Unit): MaterialCardView {
        return MaterialCardView(this).apply {
            radius = dp(16).toFloat()
            cardElevation = 2f
            setContentPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                bottomMargin = dp(10)
            }
            val inner = LinearLayout(this@TranslateActivity).apply {
                orientation = LinearLayout.VERTICAL
            }
            inner.block()
            addView(inner)
        }
    }

    private fun sourceCode(): String = languages[spFrom.selectedItemPosition].code

    private fun targetCode(): String {
        val list = languages.filter { it.code != "auto" }
        val i = spTo.selectedItemPosition.coerceIn(0, list.lastIndex)
        return list[i].code
    }

    private fun swapLangs() {
        val from = sourceCode()
        val to = targetCode()
        if (from == "auto") {
            Toast.makeText(this, R.string.translate_swap_auto, Toast.LENGTH_SHORT).show()
            return
        }
        // set from spinner to `to`
        val fromIdx = languages.indexOfFirst { it.code == to }.coerceAtLeast(0)
        spFrom.setSelection(fromIdx)
        val toList = languages.filter { it.code != "auto" }
        val toIdx = toList.indexOfFirst { it.code == from }.coerceAtLeast(0)
        spTo.setSelection(toIdx)
        val s = etSource.text?.toString().orEmpty()
        val r = etResult.text?.toString().orEmpty()
        if (r.isNotBlank()) {
            etSource.setText(r)
            etResult.setText(s)
        }
    }

    private fun doTranslate() {
        val text = etSource.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            Toast.makeText(this, R.string.translate_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val sl = sourceCode()
        val tl = targetCode()
        if (sl == tl) {
            Toast.makeText(this, R.string.translate_same_lang, Toast.LENGTH_SHORT).show()
            return
        }
        translateJob?.cancel()
        bar.visibility = android.view.View.VISIBLE
        tvStatus.text = getString(R.string.translate_working)
        translateJob = lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    GoogleTranslateClient.translate(text, sl, tl) { done, total ->
                        runOnUiThread {
                            if (total > 1) {
                                bar.isIndeterminate = false
                                bar.max = total
                                bar.progress = done
                                tvStatus.text = getString(R.string.translate_progress, done, total)
                            }
                        }
                    }
                }
                etResult.setText(result.translated)
                Prefs.setLastTranslation(this@TranslateActivity, text, result.translated)
                Prefs.setTranslateFrom(this@TranslateActivity, sl)
                Prefs.setTranslateTo(this@TranslateActivity, tl)
                val det = result.detectedSource
                tvStatus.text = if (!det.isNullOrBlank() && sl == "auto") {
                    getString(R.string.translate_detected, det)
                } else {
                    getString(R.string.translate_done)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                tvStatus.text = ""
                throw e
            } catch (e: Exception) {
                val root = generateSequence(e) { it.cause }.mapNotNull { it.message }.firstOrNull()
                val msg = when {
                    root == "no_internet" || e.message == "no_internet" -> getString(R.string.translate_no_net)
                    root == "timeout" || e.message == "timeout" -> getString(R.string.translate_timeout)
                    else -> getString(R.string.translate_error, e.message ?: "")
                }
                tvStatus.text = msg
                Toast.makeText(this@TranslateActivity, msg, Toast.LENGTH_LONG).show()
            } finally {
                bar.visibility = android.view.View.GONE
            }
        }
    }

    private fun loadFile(uri: Uri) {
        lifecycleScope.launch {
            try {
                val text = withContext(Dispatchers.IO) { readTextFile(uri) }
                if (text.isBlank()) {
                    Toast.makeText(this@TranslateActivity, R.string.translate_file_empty, Toast.LENGTH_SHORT).show()
                } else {
                    etSource.setText(text.take(100_000))
                    tvStatus.text = getString(R.string.translate_file_loaded, text.length.coerceAtMost(100_000))
                }
            } catch (e: Exception) {
                Toast.makeText(this@TranslateActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun readTextFile(uri: Uri): String {
        contentResolver.openInputStream(uri)?.use { ins ->
            return BufferedReader(InputStreamReader(ins, Charsets.UTF_8)).readText()
        }
        return ""
    }

    private fun pasteClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val t = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        if (!t.isNullOrBlank()) etSource.setText(t) else {
            Toast.makeText(this, R.string.translate_clip_empty, Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveResult() {
        val text = etResult.text?.toString().orEmpty()
        if (text.isBlank()) {
            Toast.makeText(this, R.string.translate_empty, Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) {
                val dir = getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS) ?: filesDir
                dir.mkdirs()
                val f = java.io.File(dir, "translation_${System.currentTimeMillis()}.txt")
                f.writeText(text, Charsets.UTF_8)
                f.absolutePath
            }
            tvStatus.text = getString(R.string.translate_saved, path)
            Toast.makeText(this@TranslateActivity, path, Toast.LENGTH_LONG).show()
        }
    }

    private fun shareResult() {
        val text = etResult.text?.toString().orEmpty()
        if (text.isBlank()) {
            Toast.makeText(this, R.string.translate_empty, Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(android.content.Intent.createChooser(
            android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text),
            getString(R.string.translate_share)
        ))
    }

    private fun copyResult() {
        val t = etResult.text?.toString().orEmpty()
        if (t.isBlank()) {
            Toast.makeText(this, R.string.translate_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("translation", t))
        Toast.makeText(this, R.string.translate_copied, Toast.LENGTH_SHORT).show()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    object IntentExtra {
        const val TEXT = "extra_text"
    }

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
