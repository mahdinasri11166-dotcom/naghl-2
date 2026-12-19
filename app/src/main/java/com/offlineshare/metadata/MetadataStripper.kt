package com.offlineshare.metadata

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.offlineshare.utils.Prefs
import java.io.File
import java.io.FileOutputStream

/**
 * Strips metadata from images, audio and video.
 * - Images: re-encode / clear EXIF
 * - MP3: strip ID3 tags
 * - Video & other audio: FFmpeg stream copy with -map_metadata -1
 */
object MetadataStripper {

    private const val TAG = "MetadataStripper"

    data class StripResult(val file: File?, val report: String)

    fun strip(context: Context, uri: Uri): File? = stripWithReport(context, uri).file

    fun stripWithReport(context: Context, uri: Uri): StripResult {
        val name = getName(context, uri) ?: "cleaned_${System.currentTimeMillis()}"
        val lower = name.lowercase()
        return try {
            when {
                isJpeg(lower) || isPng(lower) || isWebp(lower) -> {
                    val f = stripImage(context, uri, name)
                    StripResult(f, if (f != null) "عکس: EXIF/GPS و داده‌های دوربین حذف شد → ${f.name}" else "عکس: پاک‌سازی ناموفق")
                }
                isMp3(lower) -> {
                    val f = stripMp3(context, uri, name)
                    StripResult(f, if (f != null) "MP3: تگ‌های ID3 حذف شد → ${f.name}" else "MP3: ناموفق")
                }
                isVideo(lower) || isFfmpegAudio(lower) -> {
                    val f = stripWithFfmpeg(context, uri, name)
                    StripResult(f, if (f != null) "رسانه: متادیتا با FFmpeg حذف شد (-map_metadata -1) → ${f.name}" else "رسانه: FFmpeg ناموفق؛ کپی شد")
                }
                else -> {
                    val f = copyToCleanFolder(context, uri, prefixClean(name))
                    StripResult(f, "نوع فایل بدون strip اختصاصی؛ کپی شد")
                }
            }
        } catch (e: Exception) {
            StripResult(null, "خطا: ${e.message}")
        }
    }


    fun stripToTempFile(context: Context, uri: Uri): File? = strip(context, uri)

    // --- Images ---

    private fun stripImage(context: Context, uri: Uri, originalName: String): File? {
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val bitmap = BitmapFactory.decodeStream(input)
            input.close()
            if (bitmap == null) return null

            val outDir = cleanDir(context, Environment.DIRECTORY_PICTURES)
            val base = originalName.substringBeforeLast('.')
            val (outFile, format, quality) = when {
                isPng(originalName.lowercase()) ->
                    Triple(File(outDir, "${base}_clean.png"), Bitmap.CompressFormat.PNG, 100)
                isWebp(originalName.lowercase()) -> {
                    val fmt = if (android.os.Build.VERSION.SDK_INT >= 30)
                        Bitmap.CompressFormat.WEBP_LOSSY
                    else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    Triple(File(outDir, "${base}_clean.webp"), fmt, 90)
                }
                else -> {
                    val q = if (Prefs.isCompressImages(context)) 72 else 92
                    Triple(File(outDir, "${base}_clean.jpg"), Bitmap.CompressFormat.JPEG, q)
                }
            }

            FileOutputStream(outFile).use { fos -> bitmap.compress(format, quality, fos) }
            bitmap.recycle()

            if (format == Bitmap.CompressFormat.JPEG) clearJpegExif(outFile)
            outFile
        } catch (e: Exception) {
            Log.e(TAG, "stripImage failed", e)
            null
        }
    }

    private fun clearJpegExif(file: File) {
        try {
            val exif = ExifInterface(file.absolutePath)
            val tags = listOf(
                ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE_REF,
                ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
                ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
                ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE,
                ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT,
                ExifInterface.TAG_USER_COMMENT, ExifInterface.TAG_IMAGE_DESCRIPTION
            )
            tags.forEach { t -> try { exif.setAttribute(t, null) } catch (_: Exception) {} }
            exif.saveAttributes()
        } catch (_: Exception) {}
    }

    // --- MP3 ID3 ---

    private fun stripMp3(context: Context, uri: Uri, originalName: String): File? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            if (bytes.isEmpty()) return null

            var start = 0
            var end = bytes.size

            if (bytes.size >= 10 &&
                bytes[0] == 'I'.code.toByte() &&
                bytes[1] == 'D'.code.toByte() &&
                bytes[2] == '3'.code.toByte()
            ) {
                val size = ((bytes[6].toInt() and 0x7F) shl 21) or
                        ((bytes[7].toInt() and 0x7F) shl 14) or
                        ((bytes[8].toInt() and 0x7F) shl 7) or
                        (bytes[9].toInt() and 0x7F)
                val s = 10 + size
                if (s in 1 until bytes.size) start = s
            }

            if (end - start >= 128) {
                val tagPos = end - 128
                if (bytes[tagPos] == 'T'.code.toByte() &&
                    bytes[tagPos + 1] == 'A'.code.toByte() &&
                    bytes[tagPos + 2] == 'G'.code.toByte()
                ) {
                    end = tagPos
                }
            }

            if (start >= end) return copyToCleanFolder(context, uri, prefixClean(originalName))

            val outDir = cleanDir(context, null)
            val outFile = File(outDir, "${originalName.substringBeforeLast('.')}_clean.mp3")
            FileOutputStream(outFile).use { it.write(bytes, start, end - start) }
            outFile
        } catch (e: Exception) {
            Log.e(TAG, "stripMp3 failed", e)
            null
        }
    }

    // --- FFmpeg video / audio (optimized) ---

    /** Skip expensive FFmpeg for huge files during transfer; still drops nothing via copy. */
    private const val FFMPEG_MAX_BYTES = 512L * 1024 * 1024 // 512 MB

    private val stripCache = object : LinkedHashMap<String, File>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, File>?): Boolean {
            if (size <= 8) return false
            eldest?.value?.delete()
            return true
        }
    }

    private fun cacheKey(uri: Uri, name: String): String = "${uri}_$name"

    /**
     * Stream-copy without re-encoding; drop metadata/chapters.
     * Optimizations: quiet logs, auto threads, faststart for MP4, larger IO buffer, result cache.
     */
    private fun stripWithFfmpeg(context: Context, uri: Uri, originalName: String): File? {
        return try {
            val key = cacheKey(uri, originalName)
            synchronized(stripCache) {
                stripCache[key]?.takeIf { it.exists() && it.length() > 0 }?.let { return it }
            }

            val knownSize = querySize(context, uri)
            if (knownSize > FFMPEG_MAX_BYTES) {
                // Avoid doubling disk use (e.g. 5GB → 10GB). Caller streams original URI.
                Log.w(TAG, "Skip FFmpeg/copy for large file (${knownSize} bytes)")
                return null
            }

            val inputFile = copyToCache(context, uri, originalName) ?: return null
            val ext = originalName.substringAfterLast('.', "mp4").lowercase()
            val outDir = cleanDir(context, null)
            val outFile = File(outDir, "${originalName.substringBeforeLast('.')}_clean.$ext")
            if (outFile.exists()) outFile.delete()

            // -hide_banner -loglevel error: less log overhead
            // -threads 0: let FFmpeg pick
            // -c copy: no re-encode (critical for speed)
            // +faststart: better progressive playback for mp4 (cheap with copy)
            val movFlags = if (ext in setOf("mp4", "m4a", "mov", "3gp")) {
                "-movflags +faststart"
            } else ""

            val cmd = buildString {
                append("-hide_banner -loglevel error -nostdin -y ")
                append("-threads 0 ")
                append("-i \"${inputFile.absolutePath}\" ")
                append("-map 0 -map_metadata -1 -map_chapters -1 ")
                append("-c copy ")
                if (movFlags.isNotEmpty()) append("$movFlags ")
                append("\"${outFile.absolutePath}\"")
            }

            Log.d(TAG, "FFmpeg: $cmd")
            val session = FFmpegKit.execute(cmd)
            inputFile.delete()

            if (ReturnCode.isSuccess(session.returnCode) && outFile.exists() && outFile.length() > 0) {
                Log.d(TAG, "FFmpeg OK → ${outFile.name} (${outFile.length()} bytes)")
                synchronized(stripCache) { stripCache[key] = outFile }
                outFile
            } else {
                Log.e(TAG, "FFmpeg failed code=${session.returnCode} out=${session.output}")
                outFile.delete()
                copyToCleanFolder(context, uri, prefixClean(originalName))
            }
        } catch (e: Exception) {
            Log.e(TAG, "stripWithFfmpeg error", e)
            copyToCleanFolder(context, uri, prefixClean(originalName))
        }
    }

    private fun querySize(context: Context, uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                val i = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (i >= 0 && c.moveToFirst()) c.getLong(i) else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun copyToCache(context: Context, uri: Uri, name: String): File? {
        return try {
            val safe = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val cache = File(context.cacheDir, "ff_in_${System.currentTimeMillis()}_$safe")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cache).use { output ->
                    val buf = ByteArray(256 * 1024)
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) {
                        output.write(buf, 0, n)
                    }
                }
            } ?: return null
            cache
        } catch (e: Exception) {
            Log.e(TAG, "copyToCache failed", e)
            null
        }
    }

    private fun copyToCleanFolder(context: Context, uri: Uri, name: String): File? {
        return try {
            val outDir = cleanDir(context, null)
            val outFile = File(outDir, name)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(256 * 1024)
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) output.write(buf, 0, n)
                }
            }
            outFile
        } catch (e: Exception) {
            null
        }
    }

    private fun cleanDir(context: Context, type: String?): File {
        val base = if (type != null) context.getExternalFilesDir(type) else context.getExternalFilesDir(null)
        val dir = File(base, "cleaned")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun prefixClean(name: String): String {
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        return if (ext.isNotEmpty()) "${base}_clean.$ext" else "${name}_clean"
    }

    private fun getName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) return cursor.getString(idx)
        }
        return uri.lastPathSegment
    }

    private fun isJpeg(n: String) = n.endsWith(".jpg") || n.endsWith(".jpeg")
    private fun isPng(n: String) = n.endsWith(".png")
    private fun isWebp(n: String) = n.endsWith(".webp")
    private fun isMp3(n: String) = n.endsWith(".mp3")
    private fun isVideo(n: String) =
        n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".mov") ||
            n.endsWith(".avi") || n.endsWith(".webm") || n.endsWith(".3gp") ||
            n.endsWith(".mpeg") || n.endsWith(".mpg") || n.endsWith(".flv")
    private fun isFfmpegAudio(n: String) =
        n.endsWith(".m4a") || n.endsWith(".aac") || n.endsWith(".ogg") ||
            n.endsWith(".opus") || n.endsWith(".flac") || n.endsWith(".wav") ||
            n.endsWith(".amr") || n.endsWith(".3ga") || n.endsWith(".wma")
}
