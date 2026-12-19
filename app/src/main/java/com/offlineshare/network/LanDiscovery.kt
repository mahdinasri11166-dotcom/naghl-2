package com.offlineshare.network

import com.offlineshare.utils.AppLog

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.charset.Charset
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

data class DiscoveredPeer(
    val name: String,
    val ip: String,
    val port: Int,
    val code: String,
    val lastSeen: Long = System.currentTimeMillis()
)

object PairingCode {
    fun generate(): String = Random.nextInt(100_000, 1_000_000).toString()
}

/**
 * UDP beacon + optional NSD so receivers can find senders by 6-digit code or list.
 * Payload JSON: {"n":"name","p":8080,"c":"123456","v":1}
 */
class LanAdvertiser(
    private val deviceName: String,
    private val port: Int,
    private val code: String
) {
    private val running = AtomicBoolean(false)
    private val pool = Executors.newSingleThreadExecutor()
    private var socket: DatagramSocket? = null
    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null

    fun start(context: Context) {
        if (running.getAndSet(true)) return
        pool.execute {
            try {
                socket = DatagramSocket().apply {
                    broadcast = true
                    reuseAddress = true
                }
                val payload = JSONObject()
                    .put("n", deviceName.take(32))
                    .put("p", port)
                    .put("c", code)
                    .put("v", 1)
                    .toString()
                    .toByteArray(Charset.forName("UTF-8"))
                while (running.get()) {
                    try {
                        val packet = DatagramPacket(
                            payload, payload.size,
                            InetAddress.getByName("255.255.255.255"),
                            UDP_PORT
                        )
                        socket?.send(packet)
                    } catch (_: Exception) {}
                    try { Thread.sleep(1500) } catch (_: InterruptedException) { break }
                }
            } catch (_: Exception) {
            } finally {
                try { socket?.close() } catch (_: Exception) {}
            }
        }
        tryRegisterNsd(context)
    }

    private fun tryRegisterNsd(context: Context) {
        try {
            nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
            val info = NsdServiceInfo()
            info.serviceName = "Naghl-$code"
            info.serviceType = SERVICE_TYPE
            info.port = port
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            nsdManager?.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {}
    }

    fun stop() {
        running.set(false)
        try { socket?.close() } catch (_: Exception) {}
        try {
            registrationListener?.let { nsdManager?.unregisterService(it) }
        } catch (_: Exception) {}
        pool.shutdownNow()
    }

    companion object {
        const val UDP_PORT = 41234
        const val SERVICE_TYPE = "_naghlnow._tcp."
    }
}

class LanScanner(
    private val onPeers: (List<DiscoveredPeer>) -> Unit
) {
    private val running = AtomicBoolean(false)
    private val peers = CopyOnWriteArrayList<DiscoveredPeer>()
    private val pool = Executors.newSingleThreadExecutor()
    private var socket: DatagramSocket? = null

    fun start() {
        if (running.getAndSet(true)) return
        pool.execute {
            try {
                socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    soTimeout = 2000
                    bind(InetSocketAddress(LanAdvertiser.UDP_PORT))
                }
                val buf = ByteArray(1024)
                while (running.get()) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        socket?.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charset.forName("UTF-8"))
                        val json = JSONObject(text)
                        val ip = packet.address.hostAddress ?: continue
                        val peer = DiscoveredPeer(
                            name = json.optString("n", "Device"),
                            ip = ip,
                            port = json.optInt("p", 8080),
                            code = json.optString("c", ""),
                            lastSeen = System.currentTimeMillis()
                        )
                        val idx = peers.indexOfFirst { it.ip == peer.ip && it.port == peer.port }
                        if (idx >= 0) peers[idx] = peer else AppLog.discovery("peer candidate"); peers.add(peer)
                        // expire old
                        val now = System.currentTimeMillis()
                        peers.removeAll { now - it.lastSeen > 8_000 }
                        onPeers(peers.toList())
                    } catch (_: Exception) {
                        // timeout loop
                        val now = System.currentTimeMillis()
                        peers.removeAll { now - it.lastSeen > 8_000 }
                        onPeers(peers.toList())
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { socket?.close() } catch (_: Exception) {}
            }
        }
    }

    fun stop() {
        running.set(false)
        try { socket?.close() } catch (_: Exception) {}
        pool.shutdownNow()
    }

    fun findByCode(code: String): DiscoveredPeer? =
        peers.firstOrNull { it.code == code.trim() }
}
