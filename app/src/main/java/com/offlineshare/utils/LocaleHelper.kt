package com.offlineshare.utils

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

object LocaleHelper {
    const val FA = "fa"
    const val EN = "en"
    const val AR = "ar"

    fun isRtlLanguage(tag: String): Boolean {
        val t = normalize(tag).lowercase()
        return t.startsWith("fa") || t.startsWith("ar") || t.startsWith("he") || t.startsWith("ur")
    }

    fun normalize(languageTag: String): String = when (languageTag.lowercase()) {
        "zh", "zh-cn", "zh-hans", "zh-rCN" -> EN // fallback; Chinese removed from UI
        "fa", "fa-ir", "fa-AF" -> FA
        "ar", "ar-sa", "ar-eg", "ar-iq" -> AR
        "en", "en-us", "en-gb" -> EN
        else -> languageTag.ifBlank { FA }
    }

    fun apply(languageTag: String) {
        val tag = normalize(languageTag)
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    fun applyFromPrefs(context: Context) {
        apply(Prefs.getLanguage(context))
    }

    /** Wrap context so resources + layoutDirection match saved language before inflation. */
    fun wrap(context: Context): Context {
        val tag = normalize(Prefs.getLanguage(context))
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return context.createConfigurationContext(config)
    }

    fun layoutDirectionFor(tag: String): Int =
        if (isRtlLanguage(tag)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

    fun isRtl(context: Context): Boolean =
        isRtlLanguage(Prefs.getLanguage(context))

    fun htmlDir(context: Context): String =
        if (isRtl(context)) "rtl" else "ltr"
}
