package com.cosmicapex.ui.panels

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cosmicapex.BuildConfig

/** The About page: a full-screen panel with the text of [About]. Opened from the logo and from the settings panel; closed with its button. */
class AboutPage(context: Context) : FrameLayout(context) {
    private val style = PanelStyle(context)
    private val dp = resources.displayMetrics.density
    private fun Int.dp() = (this * dp).toInt()

    init {
        setBackgroundColor(0xF7050816.toInt()); visibility = View.GONE; isClickable = true
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(18.dp(), 6.dp(), 18.dp(), 32.dp()) }
        col.addView(TextView(context).apply { text = "About Cosmic Apex"; textSize = 20f; setTextColor(0xFFFFFFFF.toInt()); setTypeface(Typeface.DEFAULT, Typeface.BOLD) })
        for (sec in About.sections(BuildConfig.VERSION_NAME + if (BuildConfig.DEBUG) " (debug build)" else "")) {
            col.addView(TextView(context).apply {
                text = sec.title; textSize = 15f; setTextColor(0xFF7EE0FF.toInt()); setTypeface(Typeface.DEFAULT, Typeface.BOLD); setPadding(0, 18.dp(), 0, 4.dp())
            })
            for (para in sec.paragraphs) col.addView(TextView(context).apply {
                text = para; textSize = 13f; setTextColor(0xFFDDE3FA.toInt()); setLineSpacing(0f, 1.15f); setPadding(0, 4.dp(), 0, 4.dp())
            })
        }
        val scroll = ScrollView(context).apply { addView(col) }
        addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { topMargin = 52.dp() })
        addView(style.compactButton("Close") { visibility = View.GONE }, FrameLayout.LayoutParams(WRAP_CONTENT, PanelStyle.TOUCH_DP.dp(), Gravity.TOP or Gravity.END).apply { setMargins(0, 8.dp(), 14.dp(), 0) })
    }

    fun show() { visibility = View.VISIBLE }
    fun hide() { visibility = View.GONE }
}
