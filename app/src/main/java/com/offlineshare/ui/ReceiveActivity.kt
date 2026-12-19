package com.offlineshare.ui

import com.offlineshare.R

import android.net.wifi.p2p.WifiP2pDevice
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.offlineshare.databinding.ActivityReceiveBinding
import com.offlineshare.network.FileClient
import com.offlineshare.network.WifiDirectHelper
import com.offlineshare.network.LanScanner
import com.offlineshare.network.DiscoveredPeer
import com.offlineshare.utils.NetworkUtils
import com.offlineshare.utils.QrPayload
import com.offlineshare.utils.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ReceiveActivity : BaseActivity(), WifiDirectHelper.Listener {
    companion object {
        const val EXTRA_ADDRESS = "extra_address"
    }


    private var lastDownloadName: String? = null
    private var lastDownloadAddress: String? = null


    private var lanScanner: LanScanner? = null


    private lateinit var binding: ActivityReceiveBinding
    private lateinit var adapter: RemoteFileAdapter
    private lateinit var peerAdapter: PeerAdapter
    private var downloadJob: Job? = null
    @Volatile private var cancelRequested = false
    private var wifiDirect: WifiDirectHelper? = null
    private var remoteFiles: List<FileClient.RemoteFile> = emptyList()
    private var sessionPin: String = ""

    private val cameraPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchQrScanner()
        else android.widget.Toast.makeText(this, R.string.camera_permission_needed, android.widget.Toast.LENGTH_LONG).show()
    }

    private val qrLauncher = registerForActivityResult(ScanContract()) { result ->
        val text = result.contents?.trim().orEmpty()
        if (text.isEmpty()) {
            Toast.makeText(this, R.string.qr_empty, Toast.LENGTH_SHORT).show()
            return@registerForActivityResult
        }
        val data = QrPayload.parse(text)
        if (data == null) {
            Toast.makeText(this, R.string.invalid_qr, Toast.LENGTH_LONG).show()
            binding.etServerAddress.setText(text)
            return@registerForActivityResult
        }
        val addr = data.connectionAddress()
        binding.etServerAddress.setText(addr)
        val who = data.deviceName?.let { " «$it»" }.orEmpty()
        binding.tvStatus.text = "QR تایید شد$who — در حال اتصال…"
        fetchFileList(addr)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReceiveBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        intent.getStringExtra(EXTRA_ADDRESS)?.let { addr ->
            binding.etServerAddress.setText(addr)
            fetchFileList(addr)
        }

        adapter = RemoteFileAdapter { name -> downloadFile(name) }
        binding.rvRemoteFiles.layoutManager = LinearLayoutManager(this)
        binding.rvRemoteFiles.adapter = adapter

        peerAdapter = PeerAdapter { device ->
            binding.tvStatus.text = "اتصال به ${device.deviceName}…"
            wifiDirect?.connect(device)
        }
        binding.rvPeers.layoutManager = LinearLayoutManager(this)
        binding.rvPeers.adapter = peerAdapter

        binding.btnConnect.setOnClickListener {
            val raw = binding.etServerAddress.text?.toString()?.trim().orEmpty()
            if (raw.isEmpty()) {
                Toast.makeText(this, R.string.enter_address_or_qr, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val data = QrPayload.parse(raw)
            val address = data?.connectionAddress() ?: raw
            if (data?.deviceName != null) {
                binding.tvStatus.text = "اتصال به «${data.deviceName}»…"
            }
            binding.etServerAddress.setText(address)
            fetchFileList(address)
        }
        binding.btnScanQr.setOnClickListener { ensureCameraAndScan() }
        binding.btnDiscover.setOnClickListener {
            startActivity(android.content.Intent(this, NearbyRadarActivity::class.java))
        }
        binding.btnConnectCode.setOnClickListener { connectWithCode() }
        binding.switchGuest.setOnCheckedChangeListener { _, on ->
            if (on) {
                Prefs.setGuestUntil(this, System.currentTimeMillis() + 10 * 60 * 1000L)
                android.widget.Toast.makeText(this, R.string.guest_mode_on, android.widget.Toast.LENGTH_SHORT).show()
            } else {
                Prefs.setGuestUntil(this, 0L)
            }
        }
        binding.switchGuest.isChecked = Prefs.getGuestUntil(this) > System.currentTimeMillis()
        binding.btnDownloadAll.setOnClickListener {
            if (remoteFiles.isEmpty()) {
                Toast.makeText(this, R.string.list_files_first, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            downloadAll()
        }
        binding.btnCancel.setOnClickListener {
            val label = binding.btnCancel.text?.toString().orEmpty()
            if (label == getString(R.string.download_resume) || label.contains("ادامه")) {
                val name = lastDownloadName
                val addr = lastDownloadAddress ?: binding.etServerAddress.text?.toString()?.trim()
                if (name != null && !addr.isNullOrBlank()) {
                    cancelRequested = false
                    binding.btnCancel.text = getString(R.string.cancel)
                    downloadJob = lifecycleScope.launch { runDownload(addr, name) }
                }
            } else {
                cancelRequested = true
                downloadJob?.cancel()
                binding.tvStatus.text = getString(R.string.download_paused)
                binding.btnCancel.text = getString(R.string.download_resume)
            }
        }
    }

    private fun ensureCameraAndScan() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchQrScanner()
        } else {
            cameraPerm.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchQrScanner() {
        qrLauncher.launch(ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt(getString(R.string.qr_scan_prompt))
            setBeepEnabled(true)
            setOrientationLocked(false)
            setBarcodeImageEnabled(true)
            setTimeout(60_000)
        })
    }

    private fun startDiscovery() {
        binding.tvStatus.text = getString(R.string.status_searching_peers)
        binding.rvPeers.visibility = View.VISIBLE
        if (wifiDirect == null) {
            wifiDirect = WifiDirectHelper(this, this)
            wifiDirect?.start()
        }
        wifiDirect?.discover()
    }

    private fun askPin(onOk: (String) -> Unit) {
        val input = EditText(this).apply {
            hint = "رمز انتقال"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this)
            .setTitle("این انتقال رمز دارد")
            .setView(input)
            .setPositiveButton("ادامه") { _, _ ->
                sessionPin = input.text?.toString().orEmpty()
                onOk(sessionPin)
            }
            .setNegativeButton("انصراف", null)
            .show()
    }

    private fun fetchFileList(address: String) {
        lifecycleScope.launch {
            binding.tvStatus.text = "…"
            try {
                val info = withContext(Dispatchers.IO) {
                    try {
                        FileClient.getInfo(address)
                    } catch (_: Exception) {
                        null
                    }
                }
                if (info?.device != null) {
                    binding.tvStatus.text = "${info.device} · ${info.fileCount}"
                    if (info.pinRequired && sessionPin.isEmpty()) {
                        askPin { }
                    }
                }
                val files = withContext(Dispatchers.IO) { FileClient.listFiles(address) }
                remoteFiles = files
                adapter.submit(files)
                binding.btnDownloadAll.visibility =
                    if (files.isNotEmpty()) View.VISIBLE else View.GONE
                if (info?.device == null) {
                    binding.tvStatus.text = "${files.size}"
                }
            } catch (e: Exception) {
                binding.tvStatus.text = getString(R.string.download_interrupted, e.message ?: "")
                Toast.makeText(this@ReceiveActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun downloadFile(fileName: String) {
        val address = binding.etServerAddress.text?.toString()?.trim().orEmpty()
        if (address.isEmpty()) return
        downloadJob?.cancel()
        cancelRequested = false
        downloadJob = lifecycleScope.launch {
            val ok = runDownload(address, fileName)
            if (!ok && sessionPin.isEmpty()) {
                // maybe encrypted — ask pin and retry
                askPin {
                    downloadJob = lifecycleScope.launch { runDownload(address, fileName) }
                }
            }
        }
    }

    private fun downloadAll() {
        val address = binding.etServerAddress.text?.toString()?.trim().orEmpty()
        if (address.isEmpty() || remoteFiles.isEmpty()) return
        downloadJob?.cancel()
        cancelRequested = false
        downloadJob = lifecycleScope.launch {
            var ok = 0
            for ((i, f) in remoteFiles.withIndex()) {
                if (cancelRequested || !isActive) break
                binding.tvStatus.text = "دانلود ${i + 1}/${remoteFiles.size}: ${f.name}"
                if (runDownload(address, f.name, false)) ok++
            }
            if (!cancelRequested) {
                binding.tvStatus.text = "تمام — $ok از ${remoteFiles.size}"
                Toast.makeText(this@ReceiveActivity, getString(R.string.toast_files_count, ok), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun runDownload(address: String, fileName: String, toast: Boolean = true): Boolean {
        binding.progress.visibility = View.VISIBLE
        binding.progress.progress = 0
        binding.btnCancel.visibility = View.VISIBLE
        binding.tvSpeed.visibility = View.VISIBLE
        binding.tvDownloadPath.visibility = View.GONE
        if (toast) binding.tvStatus.text = "دانلود: $fileName"

        return try {
            val safeName = fileName.removeSuffix(".enc").replace('/', '_').replace('\\', '_')
            val destFile = resolveDestFile(safeName)

            withContext(Dispatchers.IO) {
                FileClient.download(
                    baseAddress = address,
                    fileName = fileName,
                    destFile = destFile,
                    pin = sessionPin,
                    resume = true,
                    shouldCancel = { cancelRequested || !isActive }
                ) { info ->
                    runOnUiThread {
                        binding.progress.progress = info.percent
                        if (info.speedBytesPerSec > 0) {
                            Prefs.setLastTransferSpeed(this@ReceiveActivity, info.speedBytesPerSec)
                        }
                        val speed = NetworkUtils.formatSpeed(info.speedBytesPerSec)
                        val size = if (info.totalBytes > 0)
                            "${NetworkUtils.formatSize(info.bytesDownloaded)} / ${NetworkUtils.formatSize(info.totalBytes)}"
                        else NetworkUtils.formatSize(info.bytesDownloaded)
                        val eta = if (info.etaSeconds >= 0)
                            "  •  ~${NetworkUtils.formatEta(info.etaSeconds)}"
                        else ""
                        binding.tvSpeed.text = "$speed  •  $size$eta"
                    }
                }
            }
            lastDownloadName = fileName
            lastDownloadAddress = address
            if (cancelRequested) {
                // keep partial file for later resume — do not delete
                binding.tvStatus.text = getString(R.string.download_paused)
                binding.btnCancel.text = getString(R.string.download_resume)
                false
            } else {
                Prefs.addReceived(this@ReceiveActivity, destFile.length())
                Prefs.addHistory(this@ReceiveActivity, fileName, "received", destFile.length())
                Prefs.setLastTransferName(this@ReceiveActivity, fileName)
                if (toast) {
                    binding.tvStatus.text = getString(R.string.status_complete)
                    binding.tvDownloadPath.visibility = View.VISIBLE
                    binding.tvDownloadPath.text = destFile.absolutePath
                    Toast.makeText(this@ReceiveActivity, R.string.saved_ok, Toast.LENGTH_SHORT).show()
                }
                binding.btnCancel.text = getString(R.string.cancel)
                true
            }
        } catch (e: Exception) {
            lastDownloadName = fileName
            lastDownloadAddress = address
            binding.tvStatus.text = getString(R.string.download_interrupted, e.message ?: "")
            binding.btnCancel.visibility = View.VISIBLE
            binding.btnCancel.text = getString(R.string.download_resume)
            if (toast) {
                Toast.makeText(this@ReceiveActivity, R.string.download_can_resume, Toast.LENGTH_LONG).show()
            }
            false
        } finally {
            // Keep cancel/resume button visible when paused or interrupted
            val resumeMode = binding.btnCancel.text?.toString() == getString(R.string.download_resume)
            if (!resumeMode) {
                binding.progress.visibility = View.GONE
                binding.btnCancel.visibility = View.GONE
                binding.tvSpeed.visibility = View.GONE
            } else {
                binding.progress.visibility = View.VISIBLE
                binding.btnCancel.visibility = View.VISIBLE
            }
        }
    }

    override fun onPeersChanged(peers: List<WifiP2pDevice>) {
        peerAdapter.submit(peers)
        binding.tvStatus.text = if (peers.isEmpty()) "دستگاهی نیست — دوباره جستجو کنید یا هات‌اسپات را امتحان کنید"
        else "${peers.size} دستگاه — یکی را انتخاب کنید"
    }

    override fun onConnected(isGroupOwner: Boolean, hostAddress: String?) {
        if (hostAddress != null) {
            val addr = "$hostAddress:8080"
            binding.etServerAddress.setText(addr)
            fetchFileList(addr)
        } else {
            binding.tvStatus.text = "متصل شد؛ IP هنوز آماده نیست. چند ثانیه صبر کنید یا از هات‌اسپات استفاده کنید."
        }
    }

    override fun onDisconnected() {
        binding.tvStatus.text = "اتصال قطع شد"
    }

    override fun onError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        binding.tvStatus.text = "$message — در صورت تکرار، هات‌اسپات را روشن کنید"
    }


    private fun startLanScan() {
        binding.tvStatus.text = getString(R.string.scanning_lan)
        lanScanner?.stop()
        lanScanner = LanScanner { peers ->
            runOnUiThread {
                if (peers.isEmpty()) {
                    binding.tvStatus.text = getString(R.string.no_peers)
                } else {
                    binding.tvStatus.text = getString(R.string.peers_found, peers.size)
                    if (peers.size == 1) {
                        val only = peers[0]
                        binding.etServerAddress.setText("${only.ip}:${only.port}")
                        fetchFileList("${only.ip}:${only.port}")
                    }
                    binding.rvPeers.visibility = android.view.View.VISIBLE
                    binding.rvPeers.adapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
                        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): androidx.recyclerview.widget.RecyclerView.ViewHolder {
                            val tv = android.widget.TextView(parent.context).apply {
                                setPadding(24, 28, 24, 28)
                                textSize = 15f
                            }
                            return object : androidx.recyclerview.widget.RecyclerView.ViewHolder(tv) {}
                        }
                        override fun getItemCount() = peers.size
                        override fun onBindViewHolder(holder: androidx.recyclerview.widget.RecyclerView.ViewHolder, position: Int) {
                            val p = peers[position]
                            (holder.itemView as android.widget.TextView).text = "${p.name} · ${p.code} · ${p.ip}:${p.port}"
                            holder.itemView.setOnClickListener {
                                binding.etServerAddress.setText("${p.ip}:${p.port}")
                                fetchFileList("${p.ip}:${p.port}")
                            }
                        }
                    }
                    binding.rvPeers.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
                }
            }
        }
        lanScanner?.start()
    }

    private fun connectWithCode() {
        val code = binding.etPairingCode.text?.toString()?.trim().orEmpty()
        if (code.length != 6) {
            android.widget.Toast.makeText(this, R.string.pairing_code_hint, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        binding.tvStatus.text = getString(R.string.looking_for_code)
        // ensure scanner running
        if (lanScanner == null) startLanScan()
        binding.root.postDelayed({
            val peer = lanScanner?.findByCode(code)
            if (peer == null) {
                android.widget.Toast.makeText(this, R.string.code_not_found, android.widget.Toast.LENGTH_LONG).show()
                binding.tvStatus.text = getString(R.string.code_not_found)
            } else {
                binding.etServerAddress.setText("${peer.ip}:${peer.port}")
                fetchFileList("${peer.ip}:${peer.port}")
            }
        }, 2500)
    }


/** Stable path so interrupted downloads can resume with HTTP Range. */
    private fun resolveDestFile(name: String): java.io.File {
        val base = getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
            ?: filesDir
        val dir = java.io.File(base, "received").apply { mkdirs() }
        return java.io.File(dir, name)
    }

    override fun onDestroy() {
        lanScanner?.stop()

        wifiDirect?.stop()
        super.onDestroy()
    }
}
