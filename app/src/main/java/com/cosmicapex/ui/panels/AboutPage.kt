package com.cosmicapex.ui.panels

import android.content.Context
import android.graphics.Typeface
import android.text.util.Linkify
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cosmicapex.BuildConfig
import com.cosmicapex.R
import com.cosmicapex.ui.menu.MenuStyle
import java.util.regex.Pattern

/**
 * The About page: a full-screen panel with the text of [About]. Opened from the logo and from the settings panel; closed with Back or with its
 * Close at the bottom right, the same kind of action as the info card's Close ([ActionRow]), under a thin line that ends the scrolling text.
 * [onOpenChanged] is told each time it opens or closes, so that the work behind it can stop while it covers the screen. The page is opaque:
 * the bottom menu's labels would otherwise show faintly through the Close.
 */
class AboutPage(context: Context) : FrameLayout(context) {
    var onOpenChanged: (() -> Unit)? = null
    private val dp = resources.displayMetrics.density
    private fun Int.dp() = (this * dp).toInt()

    init {
        setBackgroundColor(0xFF050816.toInt()); visibility = View.GONE; isClickable = true
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(18.dp(), 20.dp(), 18.dp(), 24.dp()) }
        col.addView(TextView(context).apply { text = "About Cosmic Apex"; textSize = 20f; setTextColor(0xFFFFFFFF.toInt()); setTypeface(Typeface.DEFAULT, Typeface.BOLD) })
        for (sec in About.sections(BuildConfig.VERSION_NAME + if (BuildConfig.DEBUG) " (debug build)" else "")) {
            col.addView(TextView(context).apply {
                text = sec.title; textSize = 15f; setTextColor(0xFF7EE0FF.toInt()); setTypeface(Typeface.DEFAULT, Typeface.BOLD); setPadding(0, 18.dp(), 0, 4.dp())
            })
            for (para in sec.paragraphs) col.addView(TextView(context).apply {
                text = para; textSize = 13f; setTextColor(0xFFDDE3FA.toInt()); setLineSpacing(0f, 1.15f); setPadding(0, 4.dp(), 0, 4.dp())
                // only the project's own address is a link: Linkify's web pattern would also take names such as SOURCES.md for addresses
                if (About.REPO_URL in para) { Linkify.addLinks(this, Pattern.compile(Pattern.quote(About.REPO_URL)), null); setLinkTextColor(0xFF7EE0FF.toInt()) }
            })
        }
        val page = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        page.addView(ScrollView(context).apply { addView(col) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        // the label ends where the text does: the action's own 12 dp of padding and 6 more make the text's 18
        val actions = ActionRow(context, lineInset = 18.dp(), endAligned = true).apply { setPadding(0, 0, 6.dp(), 0) }
        actions.add("Close", R.drawable.ic_close, 22, PanelStyle.CLOSE_INK, MenuStyle.medium()) { hide() }
        page.addView(actions, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(page, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    val isOpen get() = visibility == View.VISIBLE

    fun show() = setOpen(true)
    fun hide() = setOpen(false)

    private fun setOpen(open: Boolean) {
        if (open == isOpen) return
        visibility = if (open) View.VISIBLE else View.GONE
        onOpenChanged?.invoke()
    }
}
