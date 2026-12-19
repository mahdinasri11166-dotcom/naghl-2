package com.offlineshare.network

import com.offlineshare.utils.AppLog

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.offlineshare.MainActivity
import com.offlineshare.R
import com.offlineshare.utils.NetworkUtils
import com.offlineshare.utils.Prefs

/**
 * Foreground service: HTTP file server + LAN pairing beacon.
 */
class TransferService : Service() {

    companion object {
        const val CHANNEL_ID = "offline_share_transfer"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.offlineshare.START_SERVER"
        const val ACTION_STOP = "com.offlineshare.STOP_SERVER"

        const val EXTRA_PORT = "port"
        const val EXTRA_STRIP = "strip"
        const val EXTRA_URIS = "uris"
        const val EXTRA_CODE = "code"
        const val EXTRA_TEXT = "text"

        @Volatile var isRunning: Boolean = false
            private set
        @Volatile var currentAddress: String? = null
            private set
        @Volatile var currentCode: String? = null
            private set

        private var server: FileServer? = null
        private var advertiser: LanAdvertiser? = null
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val port = intent.getIntExtra(EXTRA_PORT, 8080)
                val strip = intent.getBooleanExtra(EXTRA_STRIP, true)
                val uriStrings = intent.getStringArrayListExtra(EXTRA_URIS) ?: arrayListOf()
                val uris = uriStrings.map { Uri.parse(it) }
                val code = intent.getStringExtra(EXTRA_CODE) ?: PairingCode.generate()
                val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
                startServer(port, uris, strip, code, text)
            }
            ACTION_STOP -> {
                stopServer()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startServer(port: Int, uris: List<Uri>, strip: Boolean, code: String, text: String) {
        try { server?.stop() } catch (_: Exception) {}
        try { advertiser?.stop() } catch (_: Exception) {}
        server = null
        advertiser = null

        try {
            val ip = NetworkUtils.getLocalIpAddress() ?: "127.0.0.1"
            currentAddress = "$ip:$port"
            currentCode = code

            server = FileServer(
                this, port, uris, strip,
                Prefs.getTransferPin(this),
                pairingCode = code,
                sharedText = text
            )
            server?.start()
            isRunning = true

            advertiser = LanAdvertiser(Prefs.getDeviceName(this), port, code)
            advertiser?.start(this)

            acquireWakeLock()
            AppLog.transfer("foreground server $currentAddress code=$code")
            startForeground(NOTIFICATION_ID, buildNotification(currentAddress!!, code))
        } catch (e: Exception) {
            AppLog.e(AppLog.Cat.TRANSFER, "TransferService", e)
            stopSelf()
        }
    }

    private fun stopServer() {
        try { server?.stop() } catch (_: Exception) {}
        try { advertiser?.stop() } catch (_: Exception) {}
        server = null
        advertiser = null
        isRunning = false
        currentAddress = null
        currentCode = null
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NaghlNow:Transfer").apply {
            setReferenceCounted(false)
            acquire(3 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {}
        wakeLock = null
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(address: String, code: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, TransferService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notif_transfer_body, address, code))
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle()
                .bigText(getString(R.string.notif_transfer_big, address, code)))
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentIntent(open)
            .addAction(0, getString(R.string.stop_server), stop)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }
}
