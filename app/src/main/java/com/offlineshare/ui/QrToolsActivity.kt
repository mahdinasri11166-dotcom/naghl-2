package com.offlineshare.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.offlineshare.R
import com.offlineshare.databinding.ActivityQrToolsBinding
import com.offlineshare.utils.QrPayload

class QrToolsActivity : BaseActivity() {
    private lateinit var binding: ActivityQrToolsBinding

    private val scan = registerForActivityResult(ScanContract()) { result ->
        val text = result.contents ?: return@registerForActivityResult
        binding.tvResult.text = text
        binding.etText.setText(text)
        val data = QrPayload.parse(text)
        if (data != null) {
            Toast.makeText(
                this,
                getString(R.string.qr_naghl_detected, data.connectionAddress()),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val cameraPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchScanner()
        else Toast.makeText(this, R.string.camera_permission_needed, Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQrToolsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.btnMake.setOnClickListener {
            val text = binding.etText.text?.toString()?.trim().orEmpty()
            if (text.isEmpty()) {
                Toast.makeText(this, R.string.qr_enter_text, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val bmp = makeQr(text, 512) ?: return@setOnClickListener
            binding.imgQr.setImageBitmap(bmp)
            binding.imgQr.visibility = android.view.View.VISIBLE
            binding.tvResult.text = getString(R.string.qr_created)
        }

        binding.btnScan.setOnClickListener { ensureCameraAndScan() }
    }

    private fun ensureCameraAndScan() {
        when {
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED -> launchScanner()
            else -> cameraPerm.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchScanner() {
        scan.launch(
            ScanOptions().apply {
                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                setPrompt(getString(R.string.qr_scan_prompt))
                setBeepEnabled(true)
                setOrientationLocked(false)
                setBarcodeImageEnabled(true)
                setTimeout(60_000)
            }
        )
    }

    private fun makeQr(text: String, size: Int): Bitmap? {
        return try {
            val hints = mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        } catch (e: Exception) {
            Toast.makeText(this, e.message, Toast.LENGTH_SHORT).show()
            null
        }
    }
}
