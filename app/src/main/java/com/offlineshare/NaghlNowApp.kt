package com.offlineshare

import android.app.Application
import android.util.Log
import com.offlineshare.utils.AppLog
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.Level
import com.offlineshare.utils.LocaleHelper

class NaghlNowApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        LocaleHelper.applyFromPrefs(this)
        initFfmpeg()
    }

    private fun initFfmpeg() {
        try {
            // Less log spam → less main-thread/logcat overhead
            FFmpegKitConfig.setLogLevel(Level.AV_LOG_ERROR)
            // Keep few sessions in memory
            FFmpegKitConfig.setSessionHistorySize(3)
            AppLog.i(AppLog.Cat.MEDIA, "FFmpegKit configured for low overhead")
        } catch (e: Exception) {
            AppLog.w(AppLog.Cat.MEDIA, "FFmpegKit config skipped: ${e.message}", e)
        }
    }
}
