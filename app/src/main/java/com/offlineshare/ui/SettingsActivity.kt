package com.offlineshare.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import android.widget.Toast
import com.offlineshare.MainActivity
import com.offlineshare.R
import com.offlineshare.databinding.ActivitySettingsBinding
import com.offlineshare.utils.LocaleHelper
import com.offlineshare.utils.NetworkUtils
import com.offlineshare.utils.Prefs
import com.offlineshare.utils.AvatarHelper
import com.offlineshare.utils.CryptoUtils
import android.text.Editable
import android.text.TextWatcher

class SettingsActivity : BaseActivity() {

    private val pickAvatar = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        if (AvatarHelper.saveFromUri(this, uri)) {
            refreshAvatar()
            Toast.makeText(this, R.string.avatar_saved, Toast.LENGTH_SHORT).show()
        }
    }


    private val pickDownloadTree = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {}
        Prefs.setDownloadTreeUri(this, uri.toString())
        findViewById<android.widget.TextView>(com.offlineshare.R.id.tvDownloadFolder)?.text = uri.toString()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.toolbar.setNavigationOnClickListener { finish() }

        when (Prefs.getLanguage(this)) {
            "en" -> b.rbEn.isChecked = true
            "ar" -> b.rbAr.isChecked = true
            else -> b.rbFa.isChecked = true
        }

        b.switchStripMetadata.isChecked = Prefs.getPrivacyProfile(this) != Prefs.PRIVACY_OFF
        b.switchCompress.isChecked = Prefs.isCompressImages(this)
        b.etPin.setText(Prefs.getTransferPin(this))
        b.etPin.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val pin = s?.toString().orEmpty()
                if (pin.isEmpty()) {
                    b.etPin.error = null
                    return
                }
                val level = CryptoUtils.pinStrength(pin)
                b.etPin.error = when (level) {
                    0 -> getString(R.string.pin_strength_weak)
                    1 -> getString(R.string.pin_strength_fair)
                    2 -> getString(R.string.pin_strength_good)
                    else -> null
                }
            }
        })
        b.etDeviceName.setText(Prefs.getDeviceName(this))
        refreshStats(b)
        b.tvDownloadFolder.text = Prefs.getDownloadTreeUri(this) ?: getString(R.string.download_folder_default)
        b.btnDownloadFolder.setOnClickListener { pickDownloadTree.launch(null) }
        b.btnAvatarGallery.setOnClickListener { pickAvatar.launch("image/*") }
        b.btnAvatarPreset.setOnClickListener {
            AvatarHelper.clearCustom(this)
            val next = (Prefs.getAvatarPreset(this) + 1) % 6
            Prefs.setAvatarPreset(this, next)
            refreshAvatar(b)
        }
        refreshAvatar(b)

        b.btnResetStats.setOnClickListener {
            Prefs.resetStats(this)
            refreshStats(b)
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
        }

        b.btnSave.setOnClickListener {
            val lang = when {
                b.rbEn.isChecked -> "en"
                b.rbAr.isChecked -> "ar"
                else -> "fa"
            }
            val langChanged = lang != Prefs.getLanguage(this)
            Prefs.setLanguage(this, lang)
            Prefs.setPrivacyProfile(this, if (b.switchStripMetadata.isChecked) Prefs.PRIVACY_MAX else Prefs.PRIVACY_OFF)
            Prefs.setCompressImages(this, b.switchCompress.isChecked)
            val pin = b.etPin.text?.toString().orEmpty().trim()
            if (pin.isNotEmpty() && pin.length < 4) {
                Toast.makeText(this, R.string.pin_too_short, Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            Prefs.setTransferPin(this, pin)
            Prefs.setDeviceName(this, b.etDeviceName.text?.toString().orEmpty())

            LocaleHelper.apply(lang)
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()

            if (langChanged) {
                startActivity(Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
            } else {
                finish()
            }
        }
    }

    private fun refreshAvatar(b: ActivitySettingsBinding? = null) {
        val img = b?.imgAvatar ?: findViewById(com.offlineshare.R.id.imgAvatar) ?: return
        img.setImageBitmap(AvatarHelper.loadAvatar(this, 256))
    }

    private fun refreshStats(b: ActivitySettingsBinding) {
        val sent = NetworkUtils.formatSize(Prefs.getBytesSent(this))
        val recv = NetworkUtils.formatSize(Prefs.getBytesReceived(this))
        val count = Prefs.getTransferCount(this)
        b.tvStats.text = getString(R.string.stats_format, sent, recv, count)
    }
}
