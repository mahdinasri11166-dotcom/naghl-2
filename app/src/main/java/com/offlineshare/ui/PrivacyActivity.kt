package com.offlineshare.ui

import android.os.Bundle
import com.offlineshare.R
import com.offlineshare.databinding.ActivityPrivacyBinding

/**
 * Full privacy policy screen (localized FA / EN / AR).
 */
class PrivacyActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityPrivacyBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.toolbar.setNavigationOnClickListener { finish() }
        b.toolbar.title = getString(R.string.privacy)
        b.tvBody.text = getString(R.string.privacy_body)
    }
}
