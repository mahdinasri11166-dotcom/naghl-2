package com.offlineshare.ui

import android.media.MediaPlayer
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.slider.Slider
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Local music player: multi-file playlist, play/pause/next/prev, simple equalizer (band 0).
 */
class MusicPlayerActivity : BaseActivity() {
    private var player: MediaPlayer? = null
    private var eq: Equalizer? = null
    private var playlist: List<Uri> = emptyList()
    private var index = 0
    private lateinit var tv: MaterialTextView
    private lateinit var seek: SeekBar
    private var seeking = false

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
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        root.addView(MaterialToolbar(this).apply {
            title = getString(R.string.tool_music)
            setBackgroundColor(0xFF00897B.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        })
        tv = MaterialTextView(this).apply {
            text = getString(R.string.music_pick_hint)
            setPadding(dp(16), dp(16), dp(16), dp(8))
            textSize = 16f
        }
        root.addView(tv)
        seek = SeekBar(this).apply {
            max = 1000
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(sb: SeekBar?) { seeking = true }
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    seeking = false
                    val p = player ?: return
                    if (p.duration > 0) p.seekTo((sb!!.progress / 1000f * p.duration).toInt())
                }
            })
        }
        root.addView(seek)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), 0, dp(8), 0)
        }
        fun btn(label: String, weight: Float = 1f, action: () -> Unit) =
            MaterialButton(this).apply {
                text = label
                layoutParams = LinearLayout.LayoutParams(0, WRAP, weight).apply { marginEnd = dp(4) }
                setOnClickListener { action() }
            }
        row.addView(btn("⏮") { playIndex(index - 1) })
        row.addView(btn("⏯") {
            val p = player ?: return@btn
            if (p.isPlaying) p.pause() else p.start()
        })
        row.addView(btn("⏭") { playIndex(index + 1) })
        root.addView(row)
        root.addView(MaterialButton(this).apply {
            text = getString(R.string.music_pick)
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(16), dp(12), dp(16), dp(8))
            }
            setOnClickListener { pick.launch(arrayOf("audio/*")) }
        })
        root.addView(MaterialTextView(this).apply {
            text = getString(R.string.music_eq)
            setPadding(dp(16), dp(8), dp(16), 0)
        })
        root.addView(Slider(this).apply {
            valueFrom = 0f
            valueTo = 100f
            value = 50f
            setPadding(dp(16), 0, dp(16), 0)
            addOnChangeListener { _, v, _ ->
                try {
                    val e = eq ?: return@addOnChangeListener
                    val min = e.getBandLevelRange()[0]
                    val max = e.getBandLevelRange()[1]
                    val level = (min + (max - min) * (v / 100f)).toInt().toShort()
                    for (b in 0 until e.numberOfBands) e.setBandLevel(b.toShort(), level)
                } catch (_: Exception) {}
            }
        })
        setContentView(root)
        lifecycleScope.launch {
            while (isActive) {
                delay(500)
                val p = player
                if (p != null && !seeking && p.duration > 0) {
                    seek.progress = ((p.currentPosition.toFloat() / p.duration) * 1000).toInt()
                }
            }
        }
    }

    private fun playIndex(i: Int) {
        if (playlist.isEmpty()) {
            Toast.makeText(this, R.string.music_pick_hint, Toast.LENGTH_SHORT).show()
            return
        }
        index = ((i % playlist.size) + playlist.size) % playlist.size
        val uri = playlist[index]
        try {
            player?.release()
            eq?.release()
            player = MediaPlayer().apply {
                setDataSource(this@MusicPlayerActivity, uri)
                setOnCompletionListener { playIndex(index + 1) }
                prepare()
                start()
            }
            eq = Equalizer(0, player!!.audioSessionId).apply { enabled = true }
            tv.text = "${index + 1}/${playlist.size} · ${uri.lastPathSegment}"
        } catch (e: Exception) {
            Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        player?.release(); eq?.release()
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
