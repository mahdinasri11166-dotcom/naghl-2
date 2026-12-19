package com.offlineshare.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.offlineshare.utils.AppLog

class WifiDirectHelper(
    private val context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onPeersChanged(peers: List<WifiP2pDevice>)
        fun onConnected(isGroupOwner: Boolean, hostAddress: String?)
        fun onDisconnected()
        fun onError(message: String)
    }

    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false
    private val handler = Handler(Looper.getMainLooper())
    private var ipRetryCount = 0

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED) {
                        listener.onError("Wi-Fi Direct خاموش است. وای‌فای را روشن کنید.")
                    }
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> requestPeers()
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    ipRetryCount = 0
                    resolveConnectionInfo()
                }
            }
        }
    }

    private fun resolveConnectionInfo() {
        val ch = channel ?: return
        manager?.requestConnectionInfo(ch) { info ->
            if (info.groupFormed) {
                val host = info.groupOwnerAddress?.hostAddress
                if (host != null && host != "0.0.0.0") {
                    listener.onConnected(info.isGroupOwner, host)
                } else if (ipRetryCount < 8) {
                    // IP sometimes not ready immediately after group formation
                    ipRetryCount++
                    handler.postDelayed({ resolveConnectionInfo() }, 500L * ipRetryCount)
                } else {
                    listener.onConnected(info.isGroupOwner, null)
                }
            } else {
                listener.onDisconnected()
            }
        }
    }

    fun start() {
        if (manager == null) {
            listener.onError("این دستگاه از Wi-Fi Direct پشتیبانی نمی‌کند")
            return
        }
        channel = manager.initialize(context, Looper.getMainLooper(), null)
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        receiverRegistered = true
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        if (receiverRegistered) {
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
        removeGroup()
    }

    fun discover() {
        val ch = channel ?: return
        manager?.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { AppLog.discovery("Wi-Fi Direct discovery started") }
            override fun onFailure(reason: Int) {
                listener.onError("کشف دستگاه‌ها ناموفق بود (کد $reason). موقعیت مکانی را روشن کنید.")
            }
        })
    }

    private fun requestPeers() {
        val ch = channel ?: return
        manager?.requestPeers(ch) { peerList ->
            listener.onPeersChanged(peerList.deviceList.toList())
        }
    }

    fun connect(device: WifiP2pDevice) {
        val ch = channel ?: return
        val config = WifiP2pConfig().apply { deviceAddress = device.deviceAddress }
        manager?.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { AppLog.discovery("Wi-Fi Direct connect initiated") }
            override fun onFailure(reason: Int) {
                listener.onError("اتصال ناموفق (کد $reason)")
            }
        })
    }

    fun createGroup() {
        val ch = channel ?: return
        // Remove old group first for cleaner state
        manager?.removeGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { doCreateGroup() }
            override fun onFailure(reason: Int) { doCreateGroup() }
        })
    }

    private fun doCreateGroup() {
        val ch = channel ?: return
        manager?.createGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { AppLog.discovery("Wi-Fi Direct group created") }
            override fun onFailure(reason: Int) {
                listener.onError("ساخت گروه ناموفق (کد $reason)")
            }
        })
    }

    fun removeGroup() {
        val ch = channel ?: return
        manager?.removeGroup(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {}
            override fun onFailure(reason: Int) {}
        })
    }

    companion object {
        private const val TAG = "WifiDirectHelper"
    }
}
