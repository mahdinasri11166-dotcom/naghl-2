package com.offlineshare.ui

import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R

/**
 * Local video player with playlist (next/prev) and MediaController.
 */
class VideoPlayerActivity : BaseActivity() {
    private lateinit var video: VideoView
    private lateinit var tv: MaterialTextView
    private var playlist: List<Uri> = emptyList()
    private var index = 0

    private val pick = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            playlist = uris
            index = 0
            playIndex(0)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF000000.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.tool_video)
            setBackgroundColor(0xFF212121.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        video = VideoView(this)
        root.addView(video, LinearLayout.LayoutParams(MATCH, 0, 1f))
        tv = MaterialTextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(12), dp(8), dp(12), dp(8))
            text = getString(R.string.video_pick_hint)
        }
        root.addView(tv)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(MaterialButton(this).apply {
            text = "⏮"
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            setOnClickListener { playIndex(index - 1) }
        })
        row.addView(MaterialButton(this).apply {
            text = getString(R.string.video_pick)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 2f)
            setOnClickListener { pick.launch(arrayOf("video/*")) }
        })
        row.addView(MaterialButton(this).apply {
            text = "⏭"
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            setOnClickListener { playIndex(index + 1) }
        })
        root.addView(row)
        setContentView(root)
        val mc = MediaController(this)
        mc.setAnchorView(video)
        video.setMediaController(mc)
        video.setOnCompletionListener { playIndex(index + 1) }
    }

    private fun playIndex(i: Int) {
        if (playlist.isEmpty()) {
            Toast.makeText(this, R.string.video_pick_hint, Toast.LENGTH_SHORT).show()
            return
        }
        index = ((i % playlist.size) + playlist.size) % playlist.size
        val uri = playlist[index]
        try {
            video.setVideoURI(uri)
            video.start()
            tv.text = "${index + 1}/${playlist.size} · ${uri.lastPathSegment}"
        } catch (e: Exception) {
            Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
