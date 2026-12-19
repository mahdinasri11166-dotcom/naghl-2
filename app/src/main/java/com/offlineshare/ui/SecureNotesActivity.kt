package com.offlineshare.ui

import android.os.Bundle
import android.widget.Toast
import com.offlineshare.databinding.ActivitySecureNotesBinding
import com.offlineshare.utils.CryptoUtils
import java.io.File

class SecureNotesActivity : BaseActivity() {
    private lateinit var binding: ActivitySecureNotesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySecureNotesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnSave.setOnClickListener { save() }
        binding.btnLoad.setOnClickListener { load() }
    }

    private fun pin(): String? {
        val p = binding.etPin.text?.toString()?.trim().orEmpty()
        if (p.length < 4) {
            Toast.makeText(this, "PIN حداقل ۴ کاراکتر", Toast.LENGTH_SHORT).show()
            return null
        }
        return p
    }

    private fun noteFile() = File(filesDir, "secure_note.nag1")

    private fun save() {
        val pin = pin() ?: return
        val text = binding.etNote.text?.toString().orEmpty()
        try {
            val enc = CryptoUtils.encrypt(text.toByteArray(Charsets.UTF_8), pin)
            noteFile().writeBytes(enc)
            Toast.makeText(this, "ذخیره شد", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "خطا: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun load() {
        val pin = pin() ?: return
        val f = noteFile()
        if (!f.exists()) {
            Toast.makeText(this, "یادداشتی نیست", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val plain = CryptoUtils.decrypt(f.readBytes(), pin)
            binding.etNote.setText(String(plain, Charsets.UTF_8))
            Toast.makeText(this, "بارگذاری شد", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "رمز اشتباه یا داده خراب", Toast.LENGTH_LONG).show()
        }
    }
}
