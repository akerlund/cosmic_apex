package com.cosmicapex.ui.menu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.View
import com.cosmicapex.R
import kotlin.math.roundToInt

/**
 * The wordmark in the top bar (`res/drawable/wordmark.xml`), as wide as its column. The drawing is taller than the letters: there is room
 * above them for the apex of the A and below them for the guide star's light. The view takes only the height of the letters' band, so the
 * top bar keeps its layout, and the drawing reaches past it; the column must not clip it ([android.view.ViewGroup.setClipChildren]).
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class WordmarkView(context: Context) : View(context) {
    private val mark = requireNotNull(context.getDrawable(R.drawable.wordmark))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (w * BAND / WIDTH).roundToInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val s = w / WIDTH
        mark.setBounds(0, (-LETTER_TOP * s).roundToInt(), w, ((HEIGHT - LETTER_TOP) * s).roundToInt())
    }

    override fun onDraw(canvas: Canvas) = mark.draw(canvas)

    companion object {
        /** The drawing's size and where its letters start, in its own units. */
        private const val WIDTH = 1321f
        private const val HEIGHT = 169f
        private const val LETTER_TOP = 18f

        /** The band the view takes: the letters and a little air, the same share of the width as the earlier wordmark (103.2 / 1207.3). */
        private const val BAND = WIDTH * 103.2f / 1207.3f
    }
}
