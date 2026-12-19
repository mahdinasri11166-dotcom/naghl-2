package com.offlineshare.utils

import org.json.JSONObject

/**
 * QR payload for Naghl Now.
 * JSON fields: v, app, host, port, name, id
 * Legacy: host:port or http URL
 */
object QrPayload {
    data class Data(
        val host: String,
        val port: Int = 8080,
        val deviceName: String? = null,
        val deviceId: String? = null
    ) {
        fun connectionAddress(): String = if (port == 80) host else "$host:$port"
    }

    fun encode(host: String, port: Int, deviceName: String, deviceId: String): String {
        return JSONObject()
            .put("v", 1)
            .put("app", "NaghlNow")
            .put("host", host)
            .put("port", port)
            .put("name", deviceName)
            .put("id", deviceId)
            .toString()
    }

    fun parse(raw: String): Data? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        if (t.startsWith("{")) {
            return try {
                val o = JSONObject(t)
                val host = o.optString("host").ifBlank { o.optString("ip") }
                if (host.isBlank()) {
                    null
                } else {
                    Data(
                        host = host,
                        port = o.optInt("port", 8080),
                        deviceName = o.optString("name").takeIf { it.isNotBlank() },
                        deviceId = o.optString("id").takeIf { it.isNotBlank() }
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
        var s = t.removePrefix("http://").removePrefix("https://")
        s = s.substringBefore('/')
        val parts = s.split(":")
        return when {
            parts.size >= 2 -> {
                val port = parts.last().toIntOrNull() ?: 8080
                val host = parts.dropLast(1).joinToString(":")
                if (host.isBlank()) null else Data(host, port)
            }
            parts.size == 1 && parts[0].isNotBlank() -> Data(parts[0], 8080)
            else -> null
        }
    }
}
