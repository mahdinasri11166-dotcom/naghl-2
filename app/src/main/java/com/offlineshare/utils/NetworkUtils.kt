package com.offlineshare.utils


import java.net.NetworkInterface
import java.util.Collections

object NetworkUtils {

    fun getLocalIpAddress(): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val name = intf.name.lowercase()
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (addr.isLoopbackAddress) continue
                    val host = addr.hostAddress ?: continue
                    if (host.contains(':')) continue
                    val priority = when {
                        name.contains("ap") || (name.contains("wlan") && host.startsWith("192.168.43.")) -> 100
                        host.startsWith("192.168.43.") -> 95
                        host.startsWith("192.168.137.") -> 90
                        host.startsWith("192.168.42.") -> 85
                        name.startsWith("wlan") -> 70
                        host.startsWith("192.168.") -> 60
                        host.startsWith("10.") -> 50
                        host.startsWith("172.") -> 40
                        else -> 10
                    }
                    candidates.add(priority to host)
                }
            }
        } catch (e: Exception) {
            AppLog.w(AppLog.Cat.NETWORK, "NetworkUtils", e)
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    fun formatSpeed(bytesPerSec: Long): String {
        val kb = bytesPerSec / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1 -> "%.1f MB/s".format(mb)
            kb >= 1 -> "%.0f KB/s".format(kb)
            else -> "$bytesPerSec B/s"
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 0) return "?"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1 -> "%.2f GB".format(gb)
            mb >= 1 -> "%.1f MB".format(mb)
            kb >= 1 -> "%.0f KB".format(kb)
            else -> "$bytes B"
        }
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0 || seconds > 24 * 3600) return "—"
        val s = seconds.toInt()
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return when {
            h > 0 -> "%d:%02d:%02d".format(h, m, sec)
            else -> "%d:%02d".format(m, sec)
        }
    }
}
