package com.offlineshare.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ZipUtils {
    /**
     * Pack content URIs into a single zip under cache/cleaned.
     */
    fun zipUris(context: Context, uris: List<Uri>, zipName: String = "folder_${System.currentTimeMillis()}.zip"): File? {
        if (uris.isEmpty()) return null
        return try {
            val outDir = File(context.cacheDir, "zip")
            if (!outDir.exists()) outDir.mkdirs()
            val outFile = File(outDir, zipName)
            ZipOutputStream(FileOutputStream(outFile)).use { zos ->
                val used = mutableSetOf<String>()
                for (uri in uris) {
                    var name = queryName(context, uri) ?: "file_${used.size}"
                    if (name in used) {
                        val base = name.substringBeforeLast('.')
                        val ext = name.substringAfterLast('.', "")
                        var i = 1
                        while (name in used) {
                            name = if (ext.isNotEmpty()) "${base}_$i.$ext" else "${base}_$i"
                            i++
                        }
                    }
                    used += name
                    zos.putNextEntry(ZipEntry(name))
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        BufferedInputStream(input).copyTo(zos, 64 * 1024)
                    }
                    zos.closeEntry()
                }
            }
            outFile
        } catch (e: Exception) {
            AppLog.e(AppLog.Cat.MEDIA, "ZipUtils", e)
            null
        }
    }

    private fun queryName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
        }
        return uri.lastPathSegment
    }
}
