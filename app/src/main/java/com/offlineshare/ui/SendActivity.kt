package com.offlineshare.ui

import com.offlineshare.R

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.wifi.p2p.WifiP2pDevice
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.offlineshare.databinding.ActivitySendBinding
import com.offlineshare.network.TransferService
import com.offlineshare.network.PairingCode
import com.offlineshare.network.WifiDirectHelper
import com.offlineshare.utils.NetworkUtils
import com.offlineshare.utils.AppLog
import com.offlineshare.utils.Prefs
import com.offlineshare.utils.QrPayload
import com.offlineshare.utils.AvatarHelper
import com.offlineshare.utils.ZipUtils
import androidx.core.content.FileProvider
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import isActive
import isActive
import isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SendActivity : BaseActivity(), WifiDirectHelper.Listener {

    private var pairingCode: String = ""
    private var pollClientsJob: kotlinx.coroutines.Job? = null
    private var sharedText: String = ""


    companion object {
        const val EXTRA_SHARED_URIS = "shared_uris"
    }

    private lateinit var binding: ActivitySendBinding
    private val selectedUris = mutableListOf<Uri>()
    private lateinit var adapter: SimpleUriAdapter
    private var wifiDirect: WifiDirectHelper? = null
    private var useWifiDirect = false

    private val pickFolder = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {}
        val kids = listFilesFromTree(treeUri)
        if (kids.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_files_in_folder, Toast.LENGTH_SHORT).show()
        } else {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.folder_pick_title, kids.size))
                .setMessage(getString(R.string.folder_pick_message))
                .setPositiveButton(R.string.folder_pick_zip) { _, _ ->
                    lifecycleScope.launch {
                        Toast.makeText(this@SendActivity, R.string.toast_zipping, Toast.LENGTH_SHORT).show()
                        val zip = withContext(Dispatchers.IO) {
                            ZipUtils.zipUris(this@SendActivity, kids)
                        }
                        if (zip != null && zip.exists()) {
                            val uri = FileProvider.getUriForFile(
                                this@SendActivity,
                                "${packageName}.fileprovider",
                                zip
                            )
                            selectedUris.clear()
                            selectedUris.add(uri)
                            adapter.submit(selectedUris)
                            Toast.makeText(this@SendActivity, R.string.toast_zip_ready, Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this@SendActivity, R.string.toast_zip_fail, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .setNegativeButton(R.string.folder_pick_separate) { _, _ ->
                    selectedUris.clear()
                    selectedUris.addAll(kids)
                    adapter.submit(selectedUris)
                    warnIfHugeSelection()
                    Toast.makeText(this, getString(R.string.toast_files_from_folder, kids.size), Toast.LENGTH_SHORT).show()
                }
                .show()
        }
    }

    private val pickFiles = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris.clear()
            selectedUris.addAll(uris)
            uris.forEach { uri ->
                try {
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
            }
            adapter.submit(selectedUris)
            Toast.makeText(this, getString(R.string.toast_files_selected, uris.size), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySendBinding.inflate(layoutInflater)
        // filled after setContentView
        setContentView(binding.root)
        binding.tvSendDeviceName.text = Prefs.getDeviceName(this)
        binding.imgSendAvatar.setImageBitmap(AvatarHelper.loadAvatar(this, 128))
        binding.btnCopyAddress.setOnClickListener {
            val raw = TransferService.currentAddress
                ?: binding.tvIp.text?.toString()?.substringAfter(":")?.trim().orEmpty()
            val addr = raw.removePrefix("http://").substringBefore("/").trim()
            if (addr.isBlank()) {
                Toast.makeText(this, R.string.toast_no_address, Toast.LENGTH_SHORT).show()
            } else {
                val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("naghl", "http://$addr"))
                Toast.makeText(this, getString(R.string.toast_copied, addr), Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnSaveQr.setOnClickListener { saveQrToGallery() }

        binding.toolbar.setNavigationOnClickListener { finish() }

        // Show current metadata policy from Settings
        val stripOn = Prefs.isStripMetadata(this)
        val pinOn = Prefs.getTransferPin(this).isNotBlank()
        val stripMsg = if (stripOn) getString(com.offlineshare.R.string.strip_on) else getString(com.offlineshare.R.string.strip_off)
        val pinMsg = if (pinOn) " · رمزنگاری AES فعال (تا ۲۰MB)" else ""
        binding.tvStripHint.text = stripMsg + pinMsg

        adapter = SimpleUriAdapter(this)
        binding.rvFiles.layoutManager = LinearLayoutManager(this)
        binding.rvFiles.adapter = adapter

        binding.btnSelectFiles.setOnClickListener {
            pickFiles.launch(arrayOf("*/*"))
        }
        binding.btnSelectFiles.setOnLongClickListener {
            pickFolder.launch(null)
            true
        }

        binding.switchWifiDirect.setOnCheckedChangeListener { _, checked ->
            useWifiDirect = checked
            if (checked) {
                binding.tvStatus.text = "حالت Wi-Fi Direct: بعد از شروع سرور، گروه ساخته می‌شود"
            } else {
                binding.tvStatus.text = getString(com.offlineshare.R.string.waiting_for_connection)
            }
        }

        binding.btnShareClipboard.setOnClickListener {
            val clip = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val text = clip.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            if (text.isBlank()) {
                android.widget.Toast.makeText(this, R.string.clipboard_empty, android.widget.Toast.LENGTH_SHORT).show()
            } else {
                sharedText = text
                android.widget.Toast.makeText(this, R.string.clipboard_ready, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnStartServer.setOnClickListener {
            pairingCode = PairingCode.generate()

            if (TransferService.isRunning) {
                stopEverything()
            } else {
                if (useWifiDirect) startWithWifiDirect() else startWithHotspot()
            }
        }

        // Files shared from other apps
        @Suppress("DEPRECATION")
        val shared = intent.getParcelableArrayListExtra<android.net.Uri>(EXTRA_SHARED_URIS)
        if (!shared.isNullOrEmpty()) {
            selectedUris.clear()
            selectedUris.addAll(shared)
            adapter.submit(selectedUris)
            Toast.makeText(this, getString(R.string.toast_shared_received, shared.size), Toast.LENGTH_SHORT).show()
        }

        if (TransferService.isRunning) {
            showRunningUi(TransferService.currentAddress)
        }
    }


    private fun listFilesFromTree(treeUri: Uri): List<Uri> {
        val out = mutableListOf<Uri>()
        try {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            contentResolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null, null, null
            )?.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                if (idIdx < 0) return out
                while (c.moveToNext()) {
                    val docId = c.getString(idIdx) ?: continue
                    val mime = if (mimeIdx >= 0) c.getString(mimeIdx) ?: "" else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    out.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                }
            }
        } catch (e: Exception) {
            AppLog.e(AppLog.Cat.UI, "SendActivity", e)
        }
        return out
    }

    private fun startWithHotspot() {
        if (selectedUris.isEmpty()) {
            Toast.makeText(this, R.string.toast_pick_files_first, Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val ip = withContext(Dispatchers.IO) { NetworkUtils.getLocalIpAddress() }
            if (ip == null) {
                Toast.makeText(this@SendActivity, R.string.toast_ip_not_found, Toast.LENGTH_LONG).show()
                return@launch
            }
            startHttpService(ip, 8080)
        }
    }

    private fun startWithWifiDirect() {
        if (selectedUris.isEmpty()) {
            Toast.makeText(this, R.string.toast_pick_files_first, Toast.LENGTH_SHORT).show()
            return
        }
        binding.tvStatus.text = "در حال راه‌اندازی Wi-Fi Direct…"
        if (wifiDirect == null) {
            wifiDirect = WifiDirectHelper(this, this)
            wifiDirect?.start()
        }
        // Become Group Owner so receiver can join
        wifiDirect?.createGroup()
        Toast.makeText(this, R.string.toast_wifi_direct_creating, Toast.LENGTH_SHORT).show()
    }

    private fun startHttpService(ip: String, port: Int) {
        val address = "$ip:$port"
        val strip = Prefs.isStripMetadata(this@SendActivity)
        val intent = Intent(this, TransferService::class.java).apply {
            action = TransferService.ACTION_START
            putExtra(TransferService.EXTRA_PORT, port)
            putExtra(TransferService.EXTRA_STRIP, strip)
            putExtra(TransferService.EXTRA_CODE, pairingCode)
            putExtra(TransferService.EXTRA_TEXT, sharedText)
            putStringArrayListExtra(
                TransferService.EXTRA_URIS,
                ArrayList(selectedUris.map { it.toString() })
            )
        }
        try {
            ContextCompat.startForegroundService(this, intent)
            lifecycleScope.launch {
                delay(400)
                showRunningUi(address)
                Toast.makeText(this@SendActivity, R.string.toast_server_started, Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.toast_error, e.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private fun showRunningUi(address: String?) {
        startClientPolling(address)

        try {
            binding.tvPairingCode.visibility = android.view.View.VISIBLE
            binding.tvPairingCode.text = pairingCode
            val stripY = if (Prefs.isStripMetadata(this)) getString(R.string.yes) else getString(R.string.no)
            val pinY = if (Prefs.getTransferPin(this).isNotBlank()) getString(R.string.yes) else getString(R.string.no)
            binding.tvStripHint.text = getString(R.string.meta_report_body, stripY, pinY, pairingCode)

        } catch (_: Exception) {}

        val addr = address ?: TransferService.currentAddress ?: return
        binding.tvStatus.text = if (useWifiDirect) {
            "Wi-Fi Direct فعال — گوشی گیرنده به این دستگاه وصل شود و QR را اسکن کند"
        } else {
            getString(R.string.status_server_running_lan)
        }
        binding.tvIp.visibility = View.VISIBLE
        binding.tvIp.text = getString(R.string.label_address_qr, addr)
        binding.btnStartServer.text = getString(com.offlineshare.R.string.stop_server)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        lifecycleScope.launch {
            val qr = withContext(Dispatchers.Default) {
                run {
                    val host = addr.substringBefore(':')
                    val port = addr.substringAfter(':', "8080").toIntOrNull() ?: 8080
                    generateQrBitmap(
                        QrPayload.encode(host, port, Prefs.getDeviceName(this@SendActivity), Prefs.getDeviceId(this@SendActivity)),
                        512
                    )
                }
            }
            if (qr != null) {
                binding.imgQr.setImageBitmap(qr)
                binding.imgQr.visibility = View.VISIBLE
                binding.layoutQrActions.visibility = View.VISIBLE
                binding.tvQrHint.visibility = View.VISIBLE
            }
        }
    }


    private fun startClientPolling(address: String?) {
        pollClientsJob?.cancel()
        val addr = address ?: TransferService.currentAddress ?: return
        pollClientsJob = lifecycleScope.launch {
            while (isActive && TransferService.isRunning) {
                try {
                    val info = withContext(Dispatchers.IO) {
                        com.offlineshare.network.FileClient.getInfo(addr)
                    }
                    // ServerInfo may not have clients - parse from raw if needed
                } catch (_: Exception) {}
                try {
                    val raw = withContext(Dispatchers.IO) {
                        val url = if (addr.startsWith("http")) "$addr/info" else "http://$addr/info"
                        java.net.URL(url).openConnection().getInputStream().bufferedReader().readText()
                    }
                    val clients = raw.lineSequence()
                        .firstOrNull { it.startsWith("clients=") }
                        ?.substringAfter("=")
                        ?.toIntOrNull()
                    if (clients != null) {
                        binding.tvStripHint.text =
                            (binding.tvStripHint.text?.toString()?.substringBefore(" · ") ?: "") +
                            " · " + getString(R.string.clients_connected, clients)
                    }
                } catch (_: Exception) {}
                kotlinx.coroutines.delay(2000)
            }
        }
    }

    private fun stopEverything() {
        pollClientsJob?.cancel()
        pollClientsJob = null

        try { binding.tvPairingCode.visibility = android.view.View.GONE } catch (_: Exception) {}
        sharedText = ""

        val intent = Intent(this, TransferService::class.java).apply {
            action = TransferService.ACTION_STOP
        }
        startService(intent)
        wifiDirect?.removeGroup()

        binding.tvStatus.text = getString(com.offlineshare.R.string.waiting_for_connection)
        binding.tvIp.visibility = View.GONE
        binding.imgQr.visibility = View.GONE
        binding.layoutQrActions.visibility = View.GONE
        binding.tvQrHint.visibility = View.GONE
        binding.btnStartServer.text = getString(com.offlineshare.R.string.start_server)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Toast.makeText(this, R.string.stopped, Toast.LENGTH_SHORT).show()
    }

    // --- WifiDirectHelper.Listener ---
    override fun onPeersChanged(peers: List<WifiP2pDevice>) {
        // Sender mainly creates group; peers list is more for receiver
    }

    override fun onConnected(isGroupOwner: Boolean, hostAddress: String?) {
        if (isGroupOwner) {
            // Prefer reported GO address; fallback to NetworkUtils
            lifecycleScope.launch {
                delay(800) // wait for interface to get IP
                val ip = hostAddress
                    ?: withContext(Dispatchers.IO) { NetworkUtils.getLocalIpAddress() }
                if (ip != null) {
                    startHttpService(ip, 8080)
                } else {
                    binding.tvStatus.text = "گروه ساخته شد ولی IP پیدا نشد. چند ثانیه صبر کنید و دوباره تلاش کنید."
                }
            }
        }
    }

    override fun onDisconnected() {
        if (!TransferService.isRunning) {
            binding.tvStatus.text = "اتصال Wi-Fi Direct قطع شد"
        }
    }

    override fun onError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        binding.tvStatus.text = message
    }

    private fun warnIfHugeSelection() {
        try {
            var total = 0L
            for (u in selectedUris) {
                contentResolver.query(u, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                    val i = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (i >= 0 && c.moveToFirst()) total += c.getLong(i).coerceAtLeast(0)
                }
            }
            val sizeLabel = com.offlineshare.utils.NetworkUtils.formatSize(total)
            binding.tvStatus.text = "${selectedUris.size} فایل · مجموع $sizeLabel"
            if (total >= 1024L * 1024 * 1024) {
                val gb = total / (1024.0 * 1024 * 1024)
                Toast.makeText(this, getString(R.string.toast_large_file_hint, gb), Toast.LENGTH_LONG).show()
            }
        } catch (_: Exception) {}
    }

    private fun generateQrBitmap(text: String, size: Int): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.H
            )
            val bitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
            val w = bitMatrix.width
            val h = bitMatrix.height
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            for (x in 0 until w) {
                for (y in 0 until h) {
                    bitmap.setPixel(x, y, if (bitMatrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
                }
            }
            val logo = AvatarHelper.loadAvatar(this, size / 4)
            AvatarHelper.overlayLogoOnQr(bitmap, logo)
        } catch (e: Exception) {
            AppLog.e(AppLog.Cat.UI, "SendActivity", e)
            null
        }
    }

    private fun saveQrToGallery() {
        val bmp = try {
            (binding.imgQr.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        } catch (_: Exception) { null }
        if (bmp == null) {
            Toast.makeText(this, R.string.toast_qr_not_ready, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val name = "NaghlNow_QR_${System.currentTimeMillis()}.png"
            val fos = if (android.os.Build.VERSION.SDK_INT >= 29) {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NaghlNow")
                }
                val uri = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                uri?.let { contentResolver.openOutputStream(it) }
            } else {
                val dir = java.io.File(getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "NaghlNow").apply { mkdirs() }
                java.io.FileOutputStream(java.io.File(dir, name))
            }
            fos?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            Toast.makeText(this, R.string.toast_qr_saved, Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.toast_save_fail, e.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        // binding may not be ready if finish during early crash
        wifiDirect?.stop()
        super.onDestroy()
    }
}
