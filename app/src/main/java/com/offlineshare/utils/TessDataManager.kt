package com.offlineshare.utils

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads and caches Tesseract traineddata for Persian (fas), Arabic (ara), English (eng).
 * Uses tessdata_fast for smaller size; stored under filesDir/tessdata/
 */
object TessDataManager {
    private const val BASE =
        "https://github.com/tesseract-ocr/tessdata_fast/raw/main/"

    fun tessdataDir(ctx: Context): File =
        File(ctx.filesDir, "tessdata").also { it.mkdirs() }

    fun isReady(ctx: Context, langs: List<String>): Boolean {
        val dir = tessdataDir(ctx)
        return langs.all { File(dir, "$it.traineddata").exists() && File(dir, "$it.traineddata").length() > 10_000 }
    }

    /**
     * Ensure traineddata files exist; download missing ones.
     * @return null on success, error message on failure
     */
    fun ensure(ctx: Context, langs: List<String>, onProgress: (String) -> Unit = {}): String? {
        val dir = tessdataDir(ctx)
        for (lang in langs.distinct()) {
            val file = File(dir, "$lang.traineddata")
            if (file.exists() && file.length() > 10_000) {
                onProgress("ok:$lang")
                continue
            }
            onProgress("dl:$lang")
            try {
                download(BASE + "$lang.traineddata", file)
                if (!file.exists() || file.length() < 10_000) {
                    file.delete()
                    return "download_failed:$lang"
                }
            } catch (e: Exception) {
                file.delete()
                return e.message ?: "download_failed:$lang"
            }
        }
        return null
    }

    private fun download(url: String, dest: File) {
        val tmp = File(dest.absolutePath + ".part")
        tmp.parentFile?.mkdirs()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "NaghlNow-OCR/1.0")
        }
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            conn.inputStream.use { ins ->
                FileOutputStream(tmp).use { outs ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        outs.write(buf, 0, n)
                    }
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } finally {
            conn.disconnect()
            if (tmp.exists() && !dest.exists()) tmp.delete()
        }
    }
}
