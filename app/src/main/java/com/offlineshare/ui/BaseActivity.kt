package com.offlineshare.ui

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import com.offlineshare.utils.LocaleHelper
import com.offlineshare.utils.Prefs

/**
 * Applies locale and RTL/LTR layout direction before and after view inflation.
 * Persian (fa) and Arabic (ar) → RTL; English → LTR.
 */
abstract class BaseActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLayoutDirection()
    }

    override fun setContentView(view: View?) {
        super.setContentView(view)
        applyLayoutDirection()
        view?.let { forceDirectionRecursive(it) }
    }

    override fun setContentView(layoutResID: Int) {
        super.setContentView(layoutResID)
        applyLayoutDirection()
        findViewById<View>(android.R.id.content)?.let { forceDirectionRecursive(it) }
    }

    private fun applyLayoutDirection() {
        val dir = LocaleHelper.layoutDirectionFor(Prefs.getLanguage(this))
        window.decorView.layoutDirection = dir
        findViewById<View>(android.R.id.content)?.layoutDirection = dir
    }

    private fun forceDirectionRecursive(v: View) {
        val dir = LocaleHelper.layoutDirectionFor(Prefs.getLanguage(this))
        v.layoutDirection = dir
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) forceDirectionRecursive(v.getChildAt(i))
        }
    }
}
