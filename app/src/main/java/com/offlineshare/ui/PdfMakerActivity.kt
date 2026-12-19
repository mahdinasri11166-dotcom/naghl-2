package com.offlineshare.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.offlineshare.R
import com.offlineshare.databinding.ActivityPdfMakerBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Photos → PDF and PDF → images. */
class PdfMakerActivity : BaseActivity() {
    private lateinit var binding: ActivityPdfMakerBinding
    private var images: List<Uri> = emptyList()

    private val pickImages =
        registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            images = uris ?: emptyList()
            binding.tvCount.text = if (images.isEmpty()) {
                getString(R.string.pdf_no_images)
            } else {
                getString(R.string.pdf_images_count, images.size)
            }
            binding.btnMake.isEnabled = images.isNotEmpty()
        }

    private val pickPdf =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) pdfToImages(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPdfMakerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnPick.setOnClickListener { pickImages.launch("image/*") }
        binding.btnMake.setOnClickListener { makePdf() }
        binding.toolbar.setOnLongClickListener {
            pickPdf.launch(arrayOf("application/pdf"))
            true
        }
    }

    private fun pdfToImages(uri: Uri) {
        lifecycleScope.launch {
            try {
                val n = withContext(Dispatchers.IO) {
                    val fd = contentResolver.openFileDescriptor(uri, "r") ?: return@withContext 0
                    val renderer = PdfRenderer(fd)
                    val dir = File(
                        getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES),
                        "pdf_pages"
                    ).apply { mkdirs() }
                    var count = 0
                    for (i in 0 until renderer.pageCount) {
                        val page = renderer.openPage(i)
                        val bmp = Bitmap.createBitmap(
                            (page.width * 2).coerceAtLeast(1),
                            (page.height * 2).coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888
                        )
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        val out = File(dir, "page_${i + 1}.png")
                        FileOutputStream(out).use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                        count++
                    }
                    renderer.close()
                    fd.close()
                    count
                }
                Toast.makeText(
                    this@PdfMakerActivity,
                    getString(R.string.pdf_to_images_done, n),
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(this@PdfMakerActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun makePdf() {
        if (images.isEmpty()) return
        binding.btnMake.isEnabled = false
        binding.tvStatus.text = getString(R.string.pdf_building)
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) {
                try {
                    val doc = PdfDocument()
                    images.forEachIndexed { index, uri ->
                        contentResolver.openInputStream(uri)?.use { input ->
                            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                            val bmp = BitmapFactory.decodeStream(input, null, opts) ?: return@use
                            val pageInfo = PdfDocument.PageInfo.Builder(
                                bmp.width.coerceAtLeast(1),
                                bmp.height.coerceAtLeast(1),
                                index + 1
                            ).create()
                            val page = doc.startPage(pageInfo)
                            page.canvas.drawBitmap(bmp, 0f, 0f, null)
                            doc.finishPage(page)
                            bmp.recycle()
                        }
                    }
                    val dir = File(getExternalFilesDir(null), "pdf").apply { mkdirs() }
                    val outFile = File(dir, "naghl_${System.currentTimeMillis()}.pdf")
                    FileOutputStream(outFile).use { doc.writeTo(it) }
                    doc.close()
                    outFile.absolutePath
                } catch (e: Exception) {
                    "ERR:${e.message}"
                }
            }
            binding.btnMake.isEnabled = true
            if (path.startsWith("ERR:")) {
                binding.tvStatus.text = path.removePrefix("ERR:")
                Toast.makeText(this@PdfMakerActivity, path.removePrefix("ERR:"), Toast.LENGTH_LONG).show()
            } else {
                binding.tvStatus.text = getString(R.string.pdf_saved, path)
                Toast.makeText(this@PdfMakerActivity, R.string.pdf_ready, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
