package com.offlineshare.network

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.offlineshare.metadata.MetadataStripper
import com.offlineshare.utils.CryptoUtils
import com.offlineshare.utils.LocaleHelper
import com.offlineshare.utils.AppLog
import com.offlineshare.utils.Prefs
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class FileServer(
    private val context: Context,
    private val port: Int,
    private val fileUris: List<Uri>,
    private val stripMetadata: Boolean,
    private val transferPin: String = "",
    private val pairingCode: String = "",
    private val sharedText: String = ""
) {
    private var serverSocket: ServerSocket? = null
    private val running = AtomicBoolean(false)
    private val pool = Executors.newCachedThreadPool()
    private val activeClients = java.util.concurrent.atomic.AtomicInteger(0)

    private data class Entry(val name: String, val uri: Uri, val size: Long)

    private val entries: List<Entry> by lazy {
        fileUris.mapNotNull { uri ->
            val name = queryName(uri) ?: return@mapNotNull null
            val size = querySize(uri)
            Entry(name, uri, size)
        }
    }

    fun start() {
        if (running.getAndSet(true)) return
        AppLog.transfer("server start port=$port files=${fileUris.size}")
        pool.execute {
            try {
                serverSocket = ServerSocket(port, 32).also {
                    it.reuseAddress = true
                    it.soTimeout = 0 // blocking accept
                }
                while (running.get()) {
                    try {
                        val client = serverSocket?.accept() ?: break
                        pool.execute {
                            activeClients.incrementAndGet()
                            try { handleClient(client) } finally { activeClients.decrementAndGet() }
                        }
                    } catch (e: IOException) {
                        if (running.get()) { /* accept interrupted */ }
                    }
                }
            } catch (e: Exception) {
                /* bind/loop exit */
            }
        }
    }

    fun stop() {
        running.set(false)
        AppLog.transfer("server stop")
        try { serverSocket?.close() } catch (_: Exception) {}
        pool.shutdownNow()
    }

    private fun handleClient(socket: Socket) {
        try {
            // Throughput tuning for large offline transfers
            try {
                socket.tcpNoDelay = true
                socket.keepAlive = true
                socket.soTimeout = 120_000 // drop stalled peers after 2 min idle
                socket.receiveBufferSize = 1024 * 1024
                socket.sendBufferSize = 1024 * 1024
            } catch (_: Exception) {}
            socket.soTimeout = 30 * 60 * 1000 // 30 min idle — multi-GB safe
            val input = socket.getInputStream().bufferedReader()
            val output = socket.getOutputStream()
            val requestLine = input.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val path = parts[1]

            var rangeHeader: String? = null
            while (true) {
                val line = input.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(':').trim()
                }
            }

            when {
                path == "/" || path.startsWith("/index") -> serveHtml(output)
                path.startsWith("/code") -> writeResponse(output, 200, "text/plain; charset=utf-8", pairingCode)
                path.startsWith("/text") -> serveText(output)
                path == "/list" -> serveList(output)
                path == "/info" -> serveInfo(output)
                path.startsWith("/file/") -> {
                    val encoded = path.removePrefix("/file/")
                    val name = URLDecoder.decode(encoded, "UTF-8")
                    serveFile(output, name, rangeHeader)
                }
                else -> writeResponse(output, 404, "text/plain; charset=utf-8", "Not Found")
            }
        } catch (e: Exception) {
            AppLog.e(AppLog.Cat.TRANSFER, "FileServer", e)
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun serveInfo(output: java.io.OutputStream) {
        val device = Prefs.getDeviceName(context)
        val pinRequired = if (transferPin.isNotBlank()) "1" else "0"
        val body = "device=$device\npin=$pinRequired\nfiles=${entries.size}\nprotocol=2\napp=NaghlNow\ncode=$pairingCode\nclients=${activeClients.get()}\nhasText=${if (sharedText.isNotBlank()) 1 else 0}\n"
        writeResponse(output, 200, "text/plain; charset=utf-8", body)
    }

    private fun serveText(output: java.io.OutputStream) {
        if (sharedText.isBlank()) {
            writeResponse(output, 404, "text/plain; charset=utf-8", "No text")
            return
        }
        writeResponse(output, 200, "text/plain; charset=utf-8", sharedText)
    }

    private fun serveHtml(output: java.io.OutputStream) {
        val device = Prefs.getDeviceName(context)
        val items = entries.joinToString("") { e ->
            val enc = URLEncoder.encode(e.name, "UTF-8")
            """<li><a href="/file/$enc">${e.name}</a> (${formatSize(e.size)})</li>"""
        }
        val codeBlock = if (pairingCode.isNotBlank())
            """<div class="code">$pairingCode</div><p class="muted">Pairing code · کد اتصال</p>""" else ""
        val textBlock = if (sharedText.isNotBlank())
            """<div class="card"><b>Shared text</b><pre>${sharedText.take(2000).replace("<","&lt;")}</pre></div>""" else ""
        val html = """
            <!DOCTYPE html><html dir="${LocaleHelper.htmlDir(context)}"><head><meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width,initial-scale=1"/>
            <title>Naghl Now — $device</title>
            <style>
              body{font-family:system-ui,sans-serif;max-width:640px;margin:24px auto;padding:0 16px;background:#F5F7FB;color:#0F172A}
              h1{color:#1565C0;margin-bottom:4px}
              a{color:#00897B;font-size:1.05em;text-decoration:none}
              li{margin:10px 0;padding:12px 14px;background:#fff;border-radius:14px;list-style:none;box-shadow:0 2px 8px #0001}
              ul{padding:0}
              .code{font-size:2rem;letter-spacing:0.35em;font-weight:700;background:#1565C0;color:#fff;
                    display:inline-block;padding:12px 20px;border-radius:14px;margin:8px 0}
              .muted{color:#64748B;font-size:0.9em}
              .card{background:#fff;border-radius:14px;padding:14px;margin:12px 0;box-shadow:0 2px 8px #0001}
              pre{white-space:pre-wrap;word-break:break-word}
            </style></head><body>
            <h1>Naghl Now / نقل نو</h1>
            <p>From: <b>$device</b></p>
            $codeBlock
            $textBlock
            <p class="muted">Multiple downloads allowed · PC / phone same Wi‑Fi</p>
            <ul>$items</ul>
            </body></html>
        """.trimIndent()
        writeResponse(output, 200, "text/html; charset=utf-8", html)
    }

    private fun serveList(output: java.io.OutputStream) {
        val body = entries.joinToString("\n") { "${it.name}|${it.size}" }
        writeResponse(output, 200, "text/plain; charset=utf-8", body)
    }

    private fun serveFile(output: java.io.OutputStream, name: String, rangeHeader: String? = null) {
        val entry = entries.find { it.name == name }
        if (entry == null) {
            writeResponse(output, 404, "text/plain; charset=utf-8", "File not found")
            return
        }

        try {
            var tempClean: File? = null
            val sourceUri = entry.uri
            val nameLower = entry.name.lowercase()
            val isImage = nameLower.endsWith(".jpg") || nameLower.endsWith(".jpeg") ||
                    nameLower.endsWith(".png") || nameLower.endsWith(".webp")
            // Strip only when beneficial and file is small enough to avoid 2x disk (5GB+).
            // Large files stream directly from the content URI — no full temp copy.
            val LARGE_STRIP_SKIP = 80L * 1024 * 1024 // 80 MB
            val sizeHint = if (entry.size > 0) entry.size else querySize(sourceUri)
            val wantStrip = (stripMetadata || (Prefs.isCompressImages(context) && isImage))
            val useStrip = wantStrip && (sizeHint in 1 until LARGE_STRIP_SKIP)

            val (stream, length, finalName) = if (useStrip) {
                val cleaned = MetadataStripper.strip(context, sourceUri)
                if (cleaned != null && cleaned.exists()) {
                    tempClean = cleaned
                    Triple(FileInputStream(cleaned), cleaned.length(), cleaned.name)
                } else {
                    Triple(
                        context.contentResolver.openInputStream(sourceUri),
                        entry.size,
                        entry.name
                    )
                }
            } else {
                Triple(
                    context.contentResolver.openInputStream(sourceUri),
                    entry.size,
                    entry.name
                )
            }

            if (stream == null) {
                writeResponse(output, 500, "text/plain; charset=utf-8", "Cannot open file")
                return
            }

            // Optional streaming encryption (any size) — NAG2 AES-CTR
            if (transferPin.isNotBlank() && transferPin.length >= 4) {
                val headers = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: application/octet-stream\r\n")
                    append("X-Naghl-Encrypted: 1\r\n")
                    append("X-Naghl-Enc-Ver: 2\r\n")
                    append("Content-Disposition: attachment; filename=\"$finalName.enc\"\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headers.toByteArray())
                var sent = 0L
                val counting = object : java.io.OutputStream() {
                    override fun write(b: Int) { output.write(b); sent++ }
                    override fun write(b: ByteArray, off: Int, len: Int) {
                        output.write(b, off, len); sent += len
                    }
                    override fun flush() { output.flush() }
                }
                stream.use { input ->
                    CryptoUtils.encryptStream(input, counting, transferPin)
                }
                output.flush()
                Prefs.addSent(context, sent)
                Prefs.addHistory(context, finalName, "sent", sent)
            } else {
                // Parse Range: bytes=start-
                var rangeStart = 0L
                if (!rangeHeader.isNullOrBlank() && length > 0) {
                    val m = Regex("bytes=(\\d+)-").find(rangeHeader)
                    if (m != null) rangeStart = m.groupValues[1].toLongOrNull() ?: 0L
                    if (rangeStart < 0 || rangeStart >= length) rangeStart = 0L
                }
                val contentLen = if (length > 0) length - rangeStart else -1L
                val status = if (rangeStart > 0) "206 Partial Content" else "200 OK"
                val headers = buildString {
                    append("HTTP/1.1 $status\r\n")
                    append("Content-Type: application/octet-stream\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    if (contentLen >= 0) append("Content-Length: $contentLen\r\n")
                    if (rangeStart > 0 && length > 0) {
                        append("Content-Range: bytes $rangeStart-${length - 1}/$length\r\n")
                    }
                    append("X-Naghl-Encrypted: 0\r\n")
                    append("Content-Disposition: attachment; filename=\"$finalName\"\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headers.toByteArray())
                stream.use { input ->
                    if (rangeStart > 0) {
                        var skipped = 0L
                        while (skipped < rangeStart) {
                            val s = input.skip(rangeStart - skipped)
                            if (s <= 0) break
                            skipped += s
                        }
                    }
                    val buf = ByteArray(1024 * 1024)
                    var n: Int
                    var total = 0L
                    while (input.read(buf).also { n = it } != -1) {
                        output.write(buf, 0, n)
                        total += n
                    }
                    Prefs.addSent(context, total)
                    Prefs.addHistory(context, finalName, "sent", total)
                }
                output.flush()
            }
            // Keep cleaned cache for re-download; MetadataStripper LRU manages disk
            // tempClean?.delete()
        } catch (e: Exception) {
            AppLog.e(AppLog.Cat.TRANSFER, "FileServer", e)
            try {
                writeResponse(output, 500, "text/plain; charset=utf-8", "Error: ${e.message}")
            } catch (_: Exception) {}
        }
    }

    private fun writeResponse(output: java.io.OutputStream, code: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val status = when (code) {
            200 -> "OK"
            404 -> "Not Found"
            else -> "Error"
        }
        val headers = "HTTP/1.1 $code $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        output.write(headers.toByteArray())
        output.write(bytes)
        output.flush()
    }

    private fun queryName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
        }
        return uri.lastPathSegment
    }

    private fun querySize(uri: Uri): Long {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.SIZE)
            if (idx >= 0 && c.moveToFirst()) return c.getLong(idx)
        }
        return -1L
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 0) return "?"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1 -> "%.1f MB".format(mb)
            kb >= 1 -> "%.0f KB".format(kb)
            else -> "$bytes B"
        }
    }


}
