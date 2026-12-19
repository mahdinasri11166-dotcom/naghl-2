package com.offlineshare.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.AppLog
import com.offlineshare.utils.Prefs

/**
 * In-app log viewer: live memory buffer, file toggle, copy & share.
 */
class LogViewerActivity : BaseActivity() {

    private lateinit var tv: MaterialTextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B1220.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.log_viewer_title)
            setBackgroundColor(0xFF1E293B.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })

        val switches = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(8), dp(12), dp(4))
        }
        val swFile = SwitchCompat(this).apply {
            text = getString(R.string.log_file_enable)
            setTextColor(0xFFE2E8F0.toInt())
            isChecked = Prefs.isFileLogEnabled(this@LogViewerActivity)
            setOnCheckedChangeListener { _, checked ->
                AppLog.setFileEnabled(this@LogViewerActivity, checked)
            }
        }
        switches.addView(swFile)
        root.addView(switches)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        actions.addView(smallBtn(getString(R.string.log_refresh)) { refresh() })
        actions.addView(smallBtn(getString(R.string.log_clear)) {
            AppLog.clearMemory()
            refresh()
        })
        actions.addView(smallBtn(getString(R.string.log_copy)) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("naghl-log", AppLog.exportText()))
            Toast.makeText(this, R.string.log_copied, Toast.LENGTH_SHORT).show()
        })
        actions.addView(smallBtn(getString(R.string.log_share)) {
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, AppLog.exportText()),
                    getString(R.string.log_share)
                )
            )
        })
        root.addView(actions)

        tv = MaterialTextView(this).apply {
            setTextColor(0xFF94A3B8.toInt())
            textSize = 11f
            setPadding(dp(12), dp(8), dp(12), dp(16))
            setTextIsSelectable(true)
            typeface = android.graphics.Typeface.MONOSPACE
        }
        val scroll = ScrollView(this).apply {
            addView(tv)
            setBackgroundColor(0xFF0F172A.toInt())
        }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        refresh()
    }

    private fun refresh() {
        val lines = AppLog.snapshot()
        tv.text = if (lines.isEmpty()) {
            getString(R.string.log_empty)
        } else {
            lines.takeLast(400).joinToString("\n") { it.formatLine() }
        }
    }

    private fun smallBtn(label: String, onClick: () -> Unit) =
        MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = label
            textSize = 11f
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply {
                marginEnd = dp(4)
            }
        }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
