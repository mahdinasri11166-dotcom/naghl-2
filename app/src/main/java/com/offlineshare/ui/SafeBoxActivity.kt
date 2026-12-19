package com.offlineshare.ui

import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import com.offlineshare.utils.CryptoUtils
import com.offlineshare.utils.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class SafeBoxActivity : BaseActivity() {
    private lateinit var list: RecyclerView
    private var unlocked = false
    private var sessionPin: String = ""

    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && unlocked) importUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.safebox_title)
            setBackgroundColor(0xFF5E35B1.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.safebox_hint)
            setPadding(dp(16), dp(12), dp(16), dp(8))
            setTextColor(0xFF64748B.toInt())
        })
        root.addView(btn(getString(R.string.safebox_unlock)) { unlock() })
        root.addView(btn(getString(R.string.safebox_add)) {
            if (!unlocked) Toast.makeText(this, R.string.safebox_need_pin, Toast.LENGTH_SHORT).show()
            else pick.launch(arrayOf("*/*"))
        })
        list = RecyclerView(this).apply { layoutManager = LinearLayoutManager(this@SafeBoxActivity) }
        root.addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)
        showLocked()
    }


    private fun storeOrVerifyPin(pin: String): Boolean {
        if (pin.isBlank()) return false
        val hash = Prefs.getSafeBoxPinHash(this)
        val saltB64 = Prefs.getSafeBoxSalt(this)
        if (hash.isNullOrBlank() || saltB64.isNullOrBlank()) {
            // first time: store hash
            val salt = java.security.SecureRandom().generateSeed(16)
            val derived = CryptoUtils.deriveKey(pin.toCharArray(), salt, 200_000)
            Prefs.setSafeBoxSalt(this, android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
            Prefs.setSafeBoxPinHash(this, android.util.Base64.encodeToString(derived, android.util.Base64.NO_WRAP))
            return true
        }
        return try {
            val salt = android.util.Base64.decode(saltB64, android.util.Base64.DEFAULT)
            val derived = CryptoUtils.deriveKey(pin.toCharArray(), salt, 200_000)
            val expected = android.util.Base64.decode(hash, android.util.Base64.DEFAULT)
            java.security.MessageDigest.isEqual(derived, expected)
        } catch (_: Exception) {
            false
        }
    }

    private fun vaultDir() = File(filesDir, "safebox").apply { mkdirs() }

    private fun unlock() {
        val et = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "PIN"
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.safebox_unlock)
            .setView(et)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val pin = et.text.toString()
                if (pin.length < 4) {
                    Toast.makeText(this, R.string.pin_too_short, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (storeOrVerifyPin(pin)) {
                    unlocked = true
                    sessionPin = pin
                    refresh()
                } else {
                    Toast.makeText(this, R.string.safebox_wrong, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showLocked() {
        list.adapter = object : RecyclerView.Adapter<VH>() {
            override fun onCreateViewHolder(p: android.view.ViewGroup, v: Int) =
                VH(MaterialTextView(p.context).apply { setPadding(dp(16), dp(20), dp(16), dp(20)) })
            override fun getItemCount() = 1
            override fun onBindViewHolder(h: VH, p: Int) {
                (h.itemView as MaterialTextView).text = getString(R.string.safebox_locked)
            }
        }
    }

    private fun refresh() {
        if (!unlocked) { showLocked(); return }
        val files = vaultDir().listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        list.adapter = object : RecyclerView.Adapter<VH>() {
            override fun onCreateViewHolder(p: android.view.ViewGroup, v: Int) =
                VH(MaterialTextView(p.context).apply {
                    setPadding(dp(16), dp(18), dp(16), dp(18))
                    setBackgroundColor(0xFFFFFFFF.toInt())
                })
            override fun getItemCount() = files.size
            override fun onBindViewHolder(h: VH, p: Int) {
                val f = files[p]
                (h.itemView as MaterialTextView).text = f.name
                h.itemView.setOnClickListener { exportFile(f) }
                h.itemView.setOnLongClickListener {
                    AlertDialog.Builder(this@SafeBoxActivity)
                        .setMessage(R.string.delete_confirm)
                        .setPositiveButton(android.R.string.ok) { _, _ -> f.delete(); refresh() }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                    true
                }
            }
        }
    }

    private fun importUri(uri: Uri) {
        val pin = Prefs.getSafeBoxPin(this) ?: return
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val name = queryName(uri) ?: "file_${System.currentTimeMillis()}"
                val out = File(vaultDir(), "$name.nag2")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(out).use { fos -> CryptoUtils.encryptStream(input, fos, pin) }
                }
            }
            Toast.makeText(this@SafeBoxActivity, R.string.saved, Toast.LENGTH_SHORT).show()
            refresh()
        }
    }

    private fun exportFile(f: File) {
        val pin = Prefs.getSafeBoxPin(this) ?: return
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) {
                try {
                    val outName = f.name.removeSuffix(".nag2")
                    val base = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
                    val out = File(base, "unlocked_$outName")
                    f.inputStream().use { input ->
                        FileOutputStream(out).use { fos -> CryptoUtils.decryptStream(input, fos, pin) }
                    }
                    out.absolutePath
                } catch (e: Exception) {
                    "ERR:${e.message}"
                }
            }
            Toast.makeText(this@SafeBoxActivity, path, Toast.LENGTH_LONG).show()
        }
    }

    private fun queryName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) return c.getString(i)
        }
        return uri.lastPathSegment
    }

    private class VH(v: android.view.View) : RecyclerView.ViewHolder(v)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun btn(text: String, onClick: () -> Unit) = MaterialButton(this).apply {
        this.text = text
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(dp(16), dp(6), dp(16), dp(6))
        }
    }
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
