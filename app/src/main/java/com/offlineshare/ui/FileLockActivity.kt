package com.offlineshare.ui

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.offlineshare.databinding.ActivityFileLockBinding
import com.offlineshare.utils.CryptoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class FileLockActivity : BaseActivity() {
    private lateinit var binding: ActivityFileLockBinding
    private var picked: Uri? = null
    private var displayName: String = "file"

    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        picked = uri
        displayName = queryName(uri) ?: "file"
        binding.tvFile.text = displayName
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFileLockBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnPick.setOnClickListener { pick.launch(arrayOf("*/*")) }
        binding.btnEncrypt.setOnClickListener { runCrypto(encrypt = true) }
        binding.btnDecrypt.setOnClickListener { runCrypto(encrypt = false) }
    }

    private fun runCrypto(encrypt: Boolean) {
        val uri = picked
        if (uri == null) {
            Toast.makeText(this, getString(R.string.toast_pick_file_first), Toast.LENGTH_SHORT).show()
            return
        }
        val pin = binding.etPin.text?.toString()?.trim().orEmpty()
        if (pin.length < 4) {
            Toast.makeText(this, getString(R.string.toast_pin_min4), Toast.LENGTH_SHORT).show()
            return
        }
        binding.tvStatus.text = getString(R.string.status_processing)
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val dir = File(getExternalFilesDir(null), "locked").apply { mkdirs() }
                    if (encrypt) {
                        val out = File(dir, "${displayName}.nag2")
                        contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(out).use { fos ->
                                CryptoUtils.encryptStream(input, fos, pin)
                            }
                        } ?: return@withContext "باز کردن فایل ناموفق"
                        "رمز شد:\n${out.absolutePath}"
                    } else {
                        val out = File(dir, displayName.removeSuffix(".nag2").removeSuffix(".enc") + "_unlocked")
                        contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(out).use { fos ->
                                CryptoUtils.decryptStream(input, fos, pin)
                            }
                        } ?: return@withContext "باز کردن فایل ناموفق"
                        "رمزگشایی شد:\n${out.absolutePath}"
                    }
                } catch (e: Exception) {
                    "خطا: ${e.message}"
                }
            }
            binding.tvStatus.text = result
            Toast.makeText(this@FileLockActivity, result.take(40), Toast.LENGTH_LONG).show()
        }
    }

    private fun queryName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) return c.getString(i)
        }
        return uri.lastPathSegment
    }
}
