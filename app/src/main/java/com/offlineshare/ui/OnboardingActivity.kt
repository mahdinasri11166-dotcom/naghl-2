package com.offlineshare.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.offlineshare.MainActivity
import com.offlineshare.R
import com.offlineshare.databinding.ActivityOnboardingBinding
import com.offlineshare.utils.Prefs

class OnboardingActivity : BaseActivity() {
    private var page = 0
    private val titleIds = intArrayOf(
        R.string.onboarding_title_1, R.string.onboarding_title_2, R.string.onboarding_title_3,
        R.string.onboarding_title_4, R.string.onboarding_title_5
    )
    private val bodyIds = intArrayOf(
        R.string.onboarding_body_1, R.string.onboarding_body_2, R.string.onboarding_body_3,
        R.string.onboarding_body_4, R.string.onboarding_body_5
    )
    private val emojis = arrayOf("📤", "📶", "🔒", "📦", "✅")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(b.root)
        buildDots(b)
        show(b)
        b.btnNext.setOnClickListener {
            if (page < titleIds.lastIndex) {
                page++
                show(b)
            } else {
                Prefs.setOnboardingDone(this)
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }
        b.btnSkip.setOnClickListener {
            Prefs.setOnboardingDone(this)
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    private fun buildDots(b: ActivityOnboardingBinding) {
        b.dots.removeAllViews()
        val size = (10 * resources.displayMetrics.density).toInt()
        val margin = (6 * resources.displayMetrics.density).toInt()
        repeat(titleIds.size) {
            val v = View(this)
            val lp = LinearLayout.LayoutParams(size, size)
            lp.marginStart = margin
            lp.marginEnd = margin
            v.layoutParams = lp
            v.background = ContextCompat.getDrawable(this, R.drawable.bg_circle_primary)
            v.alpha = 0.25f
            b.dots.addView(v)
        }
    }

    private fun show(b: ActivityOnboardingBinding) {
        b.tvEmoji.text = emojis[page]
        b.tvTitle.text = getString(titleIds[page])
        b.tvBody.text = getString(bodyIds[page])
        b.tvPage.text = "${page + 1} / ${titleIds.size}"
        b.btnNext.text = getString(if (page == titleIds.lastIndex) R.string.onboarding_start else R.string.onboarding_next)
        b.btnSkip.text = getString(R.string.onboarding_skip)
        for (i in 0 until b.dots.childCount) {
            b.dots.getChildAt(i).alpha = if (i == page) 1f else 0.25f
        }
    }
}
