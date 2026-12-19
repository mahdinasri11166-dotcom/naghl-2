package com.offlineshare.network

import com.offlineshare.utils.AppLog

import com.offlineshare.utils.CryptoUtils
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

object FileClient {

    data class RemoteFile(val name: String, val size: Long)

    data class ProgressInfo(
        val percent: Int,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long = -1L
    )

    data class ServerInfo(
        val device: String?,
        val pinRequired: Boolean,
        val fileCount: Int,
        val protocol: Int = 1
    )

    fun getInfo(baseAddress: String): ServerInfo {
        val url = normalize(baseAddress) + "/info"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
        }
        val text = conn.inputStream.bufferedReader().readText()
        var device: String? = null
        var pin = false
        var files = 0
        var protocol = 1
        text.lineSequence().forEach { line ->
            when {
                line.startsWith("device=") -> device = line.removePrefix("device=")
                line.startsWith("pin=") -> pin = line.removePrefix("pin=") == "1"
                line.startsWith("files=") -> files = line.removePrefix("files=").toIntOrNull() ?: 0
                line.startsWith("protocol=") -> protocol = line.removePrefix("protocol=").toIntOrNull() ?: 1
            }
        }
        return ServerInfo(device, pin, files, protocol)
    }

    fun listFiles(baseAddress: String): List<RemoteFile> {
        val url = normalize(baseAddress) + "/list"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
        }
        conn.inputStream.bufferedReader().use { reader ->
            return reader.lineSequence()
                .mapNotNull { line ->
                    val parts = line.split("|")
                    if (parts.size >= 2) RemoteFile(parts[0], parts[1].toLongOrNull() ?: -1L)
                    else null
                }
                .toList()
        }
    }

    /**
     * @param resume if true and dest exists, send Range and append
     */
    fun download(
        baseAddress: String,
        fileName: String,
        destFile: File,
        pin: String = "",
        resume: Boolean = true,
        shouldCancel: () -> Boolean = { false },
        onProgress: (ProgressInfo) -> Unit = {}
    ) {
        val encoded = java.net.URLEncoder.encode(fileName, "UTF-8")
        val url = normalize(baseAddress) + "/file/$encoded"

        var existing = 0L
        AppLog.transfer("download start ${destFile.name} resume=$resume")
        if (resume && destFile.exists()) {
            existing = destFile.length()
        } else if (destFile.exists()) {
            destFile.delete()
            existing = 0L
        }

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30000
            setRequestProperty("Connection", "keep-alive")
            setRequestProperty("Accept-Encoding", "identity")
            readTimeout = 30 * 60 * 1000 // 30 min between reads
            requestMethod = "GET"
            if (existing > 0) {
                setRequestProperty("Range", "bytes=$existing-")
            }
        }

        try {
        val code = conn.responseCode
        val encrypted = conn.getHeaderField("X-Naghl-Encrypted") == "1"

        // Encrypted payload: no resume; stream decrypt (NAG1/NAG2)
        if (encrypted) {
            if (existing > 0) destFile.delete()
            val start = System.currentTimeMillis()
            onProgress(ProgressInfo(5, 0, -1, 0, -1))
            FileOutputStream(destFile).use { fos ->
                CryptoUtils.decryptStream(conn.inputStream, fos, pin)
            }
            val sz = destFile.length()
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1)
            onProgress(ProgressInfo(100, sz, sz, sz * 1000L / elapsed, 0))
            return
        }

        val totalFromHeader = conn.getHeaderField("Content-Range")?.let { cr ->
            // bytes start-end/total
            cr.substringAfter('/').toLongOrNull()
        } ?: run {
            val cl = conn.contentLengthLong
            if (code == 206) existing + cl else cl
        }

        val total = if (totalFromHeader > 0) totalFromHeader else conn.contentLengthLong.let {
            if (it > 0) (if (code == 206) existing + it else it) else -1L
        }

        val startTime = System.currentTimeMillis()
        var lastReport = startTime
        var downloaded = existing

        val append = code == 206 || (existing > 0 && code == 200 && existing < total)
        // if server ignored Range and returned 200 full file, restart
        val inputStream = if (code == 200 && existing > 0 && conn.getHeaderField("Content-Range") == null) {
            destFile.delete()
            downloaded = 0L
            conn.inputStream
        } else {
            conn.inputStream
        }

        BufferedInputStream(inputStream).use { input ->
            FileOutputStream(destFile, downloaded > 0).use { output ->
                val buffer = ByteArray(1024 * 1024)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    if (shouldCancel()) throw InterruptedException("cancelled")
                    output.write(buffer, 0, read)
                    downloaded += read
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= 250 || downloaded == total) {
                        val elapsed = (now - startTime).coerceAtLeast(1)
                        val sessionBytes = (downloaded - existing).coerceAtLeast(0)
                        val speed = (sessionBytes * 1000L) / elapsed
                        val percent = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                        val remain = if (speed > 0 && total > downloaded) (total - downloaded) / speed else -1L
                        onProgress(ProgressInfo(percent, downloaded, total, speed, remain))
                        lastReport = now
                    }
                }
            }
        }
        val elapsed = (System.currentTimeMillis() - startTime).coerceAtLeast(1)
        val sessionBytes = (downloaded - existing).coerceAtLeast(1)
        onProgress(
            ProgressInfo(
                100,
                downloaded,
                total.coerceAtLeast(downloaded),
                (sessionBytes * 1000L) / elapsed,
                0
            )
        )
        } finally {
            try { conn.disconnect() } catch (_: Exception) {}
        }
    }

    fun partialExists(destFile: java.io.File): Boolean =
        destFile.exists() && destFile.length() > 0L

    private fun normalize(address: String): String {
        var a = address.trim()
        if (!a.startsWith("http://") && !a.startsWith("https://")) a = "http://$a"
        return a.trimEnd('/')
    }
}
