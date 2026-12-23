package com.cosmicapex.ui.search

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.cosmicapex.ui.menu.CappedScrollView
import com.cosmicapex.ui.menu.FoundRow
import com.cosmicapex.ui.menu.MenuStyle

/**
 * The search panel of the bottom sheet: a field, and under it what [SearchIndex] finds as you type, at most [SearchIndex.MAX_RESULTS]
 * rows in a list that scrolls within [scroll]'s height. A tap on a row, or the keyboard's search key (the first row), calls [onPick].
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class SearchPanel(context: Context, cap: Int, private val onPick: (SearchEntry) -> Unit) : LinearLayout(context) {
    private val dp = resources.displayMetrics.density
    private val list = LinearLayout(context).apply { orientation = VERTICAL }
    private val note = TextView(context).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setTextColor(MenuStyle.HELP) }
    private var found: List<SearchEntry> = emptyList()

    val input = EditText(context).apply {
        hint = "Name of a star, planet, galaxy or vector"
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); setTextColor(MenuStyle.BODY); setHintTextColor(MenuStyle.HELP)
        background = GradientDrawable().apply {
            cornerRadius = 12 * dp; setColor(MenuStyle.SEGMENT_TRACK); setStroke(maxOf(1, (1 * dp).toInt()), MenuStyle.SEGMENT_EDGE)
        }
        setPadding((14 * dp).toInt(), (11 * dp).toInt(), (14 * dp).toInt(), (11 * dp).toInt())
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = show(s?.toString().orEmpty())
        })
        setOnEditorActionListener { _, action, _ ->
            if (action != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            found.firstOrNull()?.let(onPick)
            true
        }
    }

    val scroll: CappedScrollView

    init {
        orientation = VERTICAL
        val side = (16 * dp).toInt()
        addView(input, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { setMargins(side, (4 * dp).toInt(), side, (6 * dp).toInt()) })
        val box = LinearLayout(context).apply { orientation = VERTICAL; setPadding(side, 0, side, (12 * dp).toInt()) }
        box.addView(note, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (4 * dp).toInt(); bottomMargin = (6 * dp).toInt() })
        box.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        scroll = CappedScrollView(context, cap).apply { addView(box) }
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        show("")
    }

    /** What is in the field: kept with the activity's state, so that a turn of the phone keeps it. */
    var query: String
        get() = input.text.toString()
        set(v) { input.setText(v); input.setSelection(input.text.length) }

    /** The field gets the focus and the keyboard comes up, as when the panel opens. The last query is selected, so that typing replaces it. */
    fun startTyping() {
        input.requestFocus()
        input.selectAll()
        input.post { context.getSystemService(InputMethodManager::class.java)?.showSoftInput(input, 0) }
    }

    /** The keyboard goes away and the field lets go of the focus, as when the panel closes or a row is chosen. */
    fun stopTyping() {
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(input.windowToken, 0)
        input.clearFocus()
    }

    private fun show(q: String) {
        found = SearchIndex.find(q)
        list.removeAllViews()
        note.text = when {
            SearchIndex.words(q).isEmpty() -> "Find a star, a planet, a landmark, a galaxy or a vector by its name, or the stars of a " +
                "constellation by its name. A tap opens it and turns the view to it."
            found.isEmpty() -> "Nothing by that name."
            else -> ""
        }
        note.visibility = if (note.text.isEmpty()) GONE else VISIBLE
        for (e in found) list.addView(FoundRow(context, e.name, e.what, e.color) { onPick(e) })
        scroll.scrollTo(0, 0)
    }
}
