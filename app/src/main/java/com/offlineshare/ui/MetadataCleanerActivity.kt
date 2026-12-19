package com.offlineshare.ui

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.offlineshare.databinding.ActivityMetadataCleanerBinding
import com.offlineshare.metadata.MetadataStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MetadataCleanerActivity : BaseActivity() {

    private lateinit var binding: ActivityMetadataCleanerBinding
    private var selected: List<Uri> = emptyList()

    private val pickMedia = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        selected = uris ?: emptyList()
        if (selected.isEmpty()) {
            binding.tvSelectedFile.visibility = View.GONE
            binding.btnStrip.isEnabled = false
            return@registerForActivityResult
        }
        binding.tvSelectedFile.visibility = View.VISIBLE
        binding.tvSelectedFile.text = getString(R.string.meta_selected_count, selected.size)
        binding.btnStrip.isEnabled = true
        binding.tvResult.visibility = View.GONE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMetadataCleanerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnSelectMedia.setOnClickListener {
            pickMedia.launch(arrayOf("image/*", "audio/*", "video/*"))
        }
        binding.btnStrip.setOnClickListener {
            if (selected.isEmpty()) return@setOnClickListener
            stripAll()
        }
    }

    private fun stripAll() {
        lifecycleScope.launch {
            binding.btnStrip.isEnabled = false
            binding.tvResult.visibility = View.VISIBLE
            binding.tvResult.text = getString(R.string.meta_processing_count, selected.size)
            val reports = withContext(Dispatchers.IO) {
                selected.mapIndexed { i, uri ->
                    val r = MetadataStripper.stripWithReport(this@MetadataCleanerActivity, uri)
                    "${i + 1}. ${r.report}"
                }
            }
            binding.tvResult.text = reports.joinToString("\n\n")
            binding.btnStrip.isEnabled = true
            Toast.makeText(this@MetadataCleanerActivity, getString(R.string.status_done), Toast.LENGTH_SHORT).show()
        }
    }
}
