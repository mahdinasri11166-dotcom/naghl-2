package com.offlineshare.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

object AvatarHelper {
    private val PRESET_COLORS = intArrayOf(
        0xFF1565C0.toInt(),
        0xFF2E7D32.toInt(),
        0xFF6A1B9A.toInt(),
        0xFFC62828.toInt(),
        0xFF00838F.toInt(),
        0xFFEF6C00.toInt()
    )

    fun presetBitmap(index: Int, size: Int = 256, letter: String = "ن"): Bitmap {
        val color = PRESET_COLORS[index.coerceIn(0, PRESET_COLORS.lastIndex)]
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        c.drawCircle(size / 2f, size / 2f, size / 2f, p)
        p.color = Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = size * 0.42f
        val ch = letter.take(1).ifBlank { "ن" }
        val y = size / 2f - (p.descent() + p.ascent()) / 2
        c.drawText(ch, size / 2f, y, p)
        return bmp
    }

    fun toCircle(src: Bitmap): Bitmap {
        val size = minOf(src.width, src.height)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val left = (src.width - size) / 2f
        val top = (src.height - size) / 2f
        canvas.drawBitmap(src, -left, -top, paint)
        return out
    }

    fun loadAvatar(context: Context, size: Int = 256): Bitmap {
        val path = Prefs.getAvatarPath(context)
        if (!path.isNullOrBlank()) {
            val f = File(path)
            if (f.exists()) {
                BitmapFactory.decodeFile(path)?.let { src ->
                    return toCircle(Bitmap.createScaledBitmap(src, size, size, true))
                }
            }
        }
        val name = Prefs.getDeviceName(context)
        val letter = name.firstOrNull()?.toString() ?: "ن"
        return presetBitmap(Prefs.getAvatarPreset(context), size, letter)
    }

    fun saveFromUri(context: Context, uri: Uri): Boolean {
        return try {
            val dir = File(context.filesDir, "avatar").apply { mkdirs() }
            val out = File(dir, "avatar.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bmp = BitmapFactory.decodeStream(input) ?: return false
                val scaled = Bitmap.createScaledBitmap(bmp, 512, 512, true)
                FileOutputStream(out).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                }
            } ?: return false
            Prefs.setAvatarPath(context, out.absolutePath)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clearCustom(context: Context) {
        Prefs.getAvatarPath(context)?.let { File(it).delete() }
        Prefs.setAvatarPath(context, null)
    }

    fun overlayLogoOnQr(qr: Bitmap, logo: Bitmap): Bitmap {
        val result = qr.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val logoSize = (qr.width * 0.22f).toInt().coerceAtLeast(48)
        val scaled = Bitmap.createScaledBitmap(logo, logoSize, logoSize, true)
        val pad = logoSize / 8
        val left = (qr.width - logoSize) / 2f
        val top = (qr.height - logoSize) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.WHITE
        canvas.drawRoundRect(
            left - pad, top - pad, left + logoSize + pad, top + logoSize + pad,
            pad.toFloat(), pad.toFloat(), paint
        )
        canvas.drawBitmap(scaled, left, top, null)
        return result
    }
}
