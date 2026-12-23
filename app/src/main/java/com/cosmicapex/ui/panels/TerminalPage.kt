package com.cosmicapex.ui.panels

import android.content.Context
import android.graphics.Typeface
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.cosmicapex.DebugLog
import com.cosmicapex.R
import com.cosmicapex.TerminalFigures
import com.cosmicapex.ui.menu.MenuStyle
import com.cosmicapex.ui.menu.RuleView

/**
 * The debug build's terminal: a full-screen page like [AboutPage], opened from the settings panel and closed with Back or its Close. At the
 * top, the process's CPU and memory, read once a second while the page is open; under them the lines that the app has written ([DebugLog]),
 * the newest last. Unlike About it does not stop the work behind it, so that the CPU figure is what the view under it costs (and a little for
 * the page itself). Nothing is read while it is closed or while the app is in the background.
 */
class TerminalPage(context: Context) : FrameLayout(context) {
    private val dp = resources.displayMetrics.density
    private fun Int.dp() = (this * dp).toInt()

    private val figures = ProcessFigures()
    private val head: TextView
    private val body: TextView
    private val scroll: ScrollView
    private var shownVersion = -1L
    private val refresh = object : Runnable {
        override fun run() { update(); postDelayed(this, PERIOD_MS) }
    }

    init {
        setBackgroundColor(0xFF050816.toInt()); visibility = View.GONE; isClickable = true
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(18.dp(), 20.dp(), 18.dp(), 0) }
        col.addView(TextView(context).apply { text = "Terminal"; textSize = 20f; setTextColor(0xFFFFFFFF.toInt()); setTypeface(Typeface.DEFAULT, Typeface.BOLD) })
        head = TextView(context).apply {
            typeface = Typeface.MONOSPACE; textSize = 12.5f; setTextColor(MenuStyle.ACTIVE); setPadding(0, 12.dp(), 0, 10.dp())
        }
        col.addView(head)
        col.addView(RuleView(context, null), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        body = TextView(context).apply {
            typeface = Typeface.MONOSPACE; textSize = 12f; setTextColor(0xFFDDE3FA.toInt()); setLineSpacing(0f, 1.1f); setPadding(0, 10.dp(), 0, 10.dp())
            setTextIsSelectable(true)
        }
        scroll = ScrollView(context).apply { addView(body) }
        col.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        // the same row of actions as About's, under the same thin line
        val page = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        page.addView(col, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val actions = ActionRow(context, lineInset = 18.dp(), endAligned = true).apply { setPadding(0, 0, 6.dp(), 0) }
        actions.add("Close", R.drawable.ic_close, 22, PanelStyle.CLOSE_INK, MenuStyle.medium()) { hide() }
        page.addView(actions, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(page, LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    val isOpen get() = visibility == View.VISIBLE

    fun show() {
        if (isOpen) return
        visibility = View.VISIBLE
        figures.start()
        shownVersion = -1L
        resume()
    }

    fun hide() {
        if (!isOpen) return
        removeCallbacks(refresh)
        visibility = View.GONE
    }

    private fun resume() { removeCallbacks(refresh); update(); postDelayed(refresh, PERIOD_MS) }

    // Nothing is read while the app is in the background, and the readings go on when it is in front again.
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE && isOpen) resume() else removeCallbacks(refresh)
    }

    override fun onDetachedFromWindow() { removeCallbacks(refresh); super.onDetachedFromWindow() }

    private fun update() {
        head.text = figures.read()
        val v = DebugLog.version
        if (v == shownVersion) return
        val atEnd = !scroll.canScrollVertically(1)          // follow the newest line, unless the lines above are being read
        body.text = DebugLog.lines().joinToString("\n")
        shownVersion = v
        if (atEnd) scroll.post { scroll.scrollTo(0, body.height) }
    }

    companion object {
        private const val PERIOD_MS = 1000L
    }
}

/**
 * The process's figures as [TerminalFigures.text] writes them: the CPU since the previous reading (since [start], or since the process
 * started if there is none), and the memory now. [Debug.getPss] reads the kernel's summary of the process's pages, which takes a few
 * milliseconds, so it is read once a second at most.
 */
class ProcessFigures {
    private var lastCpuMs = -1L
    private var lastWallMs = 0L

    /** Takes the first reading of the CPU without showing it, so that the first figure is not the average since the app started. */
    fun start() { lastCpuMs = Process.getElapsedCpuTime(); lastWallMs = SystemClock.elapsedRealtime() }

    fun read(): String {
        val cpu = Process.getElapsedCpuTime(); val wall = SystemClock.elapsedRealtime()
        val fromCpu = if (lastCpuMs < 0) 0L else lastCpuMs
        val fromWall = if (lastCpuMs < 0) Process.getStartElapsedRealtime() else lastWallMs
        lastCpuMs = cpu; lastWallMs = wall
        val rt = Runtime.getRuntime()
        return TerminalFigures.text(
            TerminalFigures.cpuPercent(cpu - fromCpu, wall - fromWall), wall - fromWall, rt.availableProcessors(),
            Debug.getPss(), rt.totalMemory() - rt.freeMemory(), rt.maxMemory(), Debug.getNativeHeapAllocatedSize(),
        )
    }
}
