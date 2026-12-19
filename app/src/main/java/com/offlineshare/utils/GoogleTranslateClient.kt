package com.offlineshare.utils

import org.json.JSONArray
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.Charset

/**
 * Google Translate (public gtx endpoint) — interface-only, no API key.
 *
 * Logic notes:
 * - Long text is chunked (~1500 chars) at line/sentence/space boundaries
 * - Short requests use GET; longer use POST (avoids URL length limits)
 * - One automatic retry on HTTP 429 / 5xx
 * - Empty input → empty result; network errors mapped to no_internet / timeout
 */
object GoogleTranslateClient {

    data class Result(
        val translated: String,
        val detectedSource: String?
    )

    private const val ENDPOINT =
        "https://translate.googleapis.com/translate_a/single?client=gtx"
    private const val CHUNK_MAX = 1500
    private const val GET_SAFE = 900

    fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        onProgress: ((Int, Int) -> Unit)? = null
    ): Result {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return Result("", null)
        val sl = sourceLang.ifBlank { "auto" }
        val tl = targetLang.ifBlank { "en" }
        if (sl == tl && sl != "auto") {
            return Result(cleaned, sl)
        }

        val chunks = chunk(cleaned, CHUNK_MAX)
        val out = StringBuilder()
        var detected: String? = null

        for ((index, part) in chunks.withIndex()) {
            val r = translateWithRetry(part, sl, tl)
            if (detected == null) detected = r.detectedSource
            if (out.isNotEmpty()) {
                // Preserve paragraph breaks when we split on newline; otherwise soft-join
                val prevEndsBreak = cleaned.contains("\n")
                out.append(if (prevEndsBreak && part.length < CHUNK_MAX) "\n" else " ")
            }
            out.append(r.translated.trim())
            onProgress?.invoke(index + 1, chunks.size)
            AppLog.d(AppLog.Cat.NETWORK, "translate chunk ${index + 1}/${chunks.size} ok")
        }
        return Result(out.toString().trim().replace(Regex(" +"), " "), detected)
    }

    private fun translateWithRetry(text: String, sl: String, tl: String): Result {
        var last: Exception? = null
        repeat(2) { attempt ->
            try {
                return if (text.length <= GET_SAFE) {
                    translateGet(text, sl, tl)
                } else {
                    translatePost(text, sl, tl)
                }
            } catch (e: UnknownHostException) {
                AppLog.w(AppLog.Cat.NETWORK, "translate no_internet", e)
                throw IllegalStateException("no_internet", e)
            } catch (e: SocketTimeoutException) {
                last = e
                AppLog.w(AppLog.Cat.NETWORK, "translate timeout attempt=${attempt + 1}", e)
                if (attempt == 0) Thread.sleep(400)
            } catch (e: IllegalStateException) {
                val msg = e.message.orEmpty()
                if (msg.startsWith("HTTP 429") || msg.startsWith("HTTP 5")) {
                    last = e
                    AppLog.w(AppLog.Cat.NETWORK, "translate $msg retry")
                    Thread.sleep(600L * (attempt + 1))
                } else {
                    throw e
                }
            }
        }
        if (last is SocketTimeoutException) {
            throw IllegalStateException("timeout", last)
        }
        throw last ?: IllegalStateException("translate failed")
    }

    private fun translateGet(text: String, sl: String, tl: String): Result {
        val q = URLEncoder.encode(text, "UTF-8")
        val url = "$ENDPOINT&sl=$sl&tl=$tl&dt=t&q=$q"
        val conn = open(url)
        try {
            return readResult(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun translatePost(text: String, sl: String, tl: String): Result {
        val url = "$ENDPOINT&sl=$sl&tl=$tl&dt=t"
        val conn = open(url).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        }
        try {
            val body = "q=" + URLEncoder.encode(text, "UTF-8")
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            return readResult(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 35_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("Accept-Charset", "UTF-8")
        }
    }

    private fun readResult(conn: HttpURLConnection): Result {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.readBytes()?.toString(Charset.forName("UTF-8"))
            ?: throw IllegalStateException("empty response")
        if (code !in 200..299) throw IllegalStateException("HTTP $code")
        return parseGtx(body)
    }

    /**
     * gtx JSON: [[["translated","source",null,null,N],...],null,"detectedLang",...]
     */
    private fun parseGtx(json: String): Result {
        val root = JSONArray(json)
        val sentences = root.optJSONArray(0) ?: return Result("", null)
        val sb = StringBuilder()
        for (i in 0 until sentences.length()) {
            val row = sentences.optJSONArray(i) ?: continue
            val part = row.optString(0)
            if (part.isNotEmpty()) sb.append(part)
        }
        val detected = root.optString(2).takeIf { it.isNotBlank() && it != "null" }
        return Result(sb.toString(), detected)
    }

    /** Split near newline, sentence end, or space — safer for FA/AR/EN. */
    private fun chunk(text: String, max: Int): List<String> {
        if (text.length <= max) return listOf(text)
        val list = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            var end = (i + max).coerceAtMost(text.length)
            if (end < text.length) {
                val windowStart = i + max / 3
                fun lastOf(chars: String): Int {
                    var best = -1
                    for (c in chars) {
                        val idx = text.lastIndexOf(c, end - 1)
                        if (idx >= windowStart) best = maxOf(best, idx)
                    }
                    return best
                }
                val cut = maxOf(
                    text.lastIndexOf('\n', end - 1),
                    lastOf("۔.!?؟؛;"),
                    text.lastIndexOf(' ', end - 1),
                    text.lastIndexOf('\u3000', end - 1)
                )
                if (cut >= windowStart) end = cut + 1
            }
            val piece = text.substring(i, end).trim()
            if (piece.isNotEmpty()) list.add(piece)
            i = end
            while (i < text.length && text[i].isWhitespace()) i++
        }
        return list.ifEmpty { listOf(text.take(max)) }
    }
}
