package com.cosmicapex.ui.menu

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.cosmicapex.R
import com.cosmicapex.ui.common.SpeedUnit

/** The rows of the two menus (see [MenuStyle]). In every row the whole row is the touch target and the controls inside it only draw. */

private fun Context.dpf() = resources.displayMetrics.density
private fun faintRipple() = RippleDrawable(ColorStateList.valueOf(0x1F81F8FA), null, ColorDrawable(Color.WHITE))

/**
 * One setting: an icon, a title, a line that explains it and a switch. A tap anywhere on the row flips the switch and calls [onChange]; the row is
 * one accessible switch (its text is the title and the explanation). [setChecked] changes it from outside, without calling [onChange]. [iconTint]
 * paints a one-colour icon; the icons of the menu set already have their own colours.
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class SettingRow(
    context: Context, iconRes: Int, title: String, help: String, initial: Boolean,
    iconTint: Int? = null,
    private val onChange: (Boolean) -> Unit,
) : LinearLayout(context) {
    private val dp = context.dpf()
    private val sw = MenuSwitch(context)

    init {
        orientation = VERTICAL
        isClickable = true; isFocusable = true
        background = faintRipple()
        val content = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (62 * dp).toInt(); setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
        }
        content.addView(ImageView(context).apply {
            setImageResource(iconRes); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            if (iconTint != null) imageTintList = ColorStateList.valueOf(iconTint)        // for a one-colour icon that is not part of the menu set
        }, LayoutParams((29 * dp).toInt(), (29 * dp).toInt()).apply { marginEnd = (11 * dp).toInt() })
        val texts = LinearLayout(context).apply { orientation = VERTICAL }
        texts.addView(TextView(context).apply {
            text = title; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f); setTextColor(MenuStyle.BODY); setTypeface(MenuStyle.medium())
        })
        texts.addView(TextView(context).apply {
            text = help; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.25f); setTextColor(MenuStyle.HELP)
        }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (2 * dp).toInt() })
        content.addView(texts, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        content.addView(sw, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = (12 * dp).toInt() })
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(RuleView(context, null), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        sw.setChecked(initial, animate = false)
        setOnClickListener { sw.setChecked(!sw.checked); onChange(sw.checked); announce() }
    }

    val checked get() = sw.checked

    /** Follows a change that did not come from this row (the start intent of a debug build), without calling onChange. */
    fun setChecked(on: Boolean) { if (on != sw.checked) { sw.setChecked(on); announce() } }

    private fun announce() = sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED)

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "Switch"
        info.isCheckable = true
        setChecked(info, sw.checked)
    }
}

/**
 * A setting with a few named choices: an icon, a title, a line that explains the chosen one and a [SegmentedControl] under them. [help] gives the line
 * for each option and is shown again whenever the choice changes. [select] changes the choice from outside, without calling [onChange].
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class ChoiceRow<T>(
    context: Context, iconRes: Int, title: String, options: List<T>, initial: T,
    private val label: (T) -> String, private val help: (T) -> String, private val onChange: (T) -> Unit,
) : LinearLayout(context) {
    private val dp = context.dpf()
    private val helpText = TextView(context)
    private val control: SegmentedControl<T>

    init {
        orientation = VERTICAL
        val content = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.TOP
            setPadding(0, (8 * dp).toInt(), 0, 0)
        }
        content.addView(ImageView(context).apply { setImageResource(iconRes); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO },
            LayoutParams((29 * dp).toInt(), (29 * dp).toInt()).apply { marginEnd = (11 * dp).toInt() })
        val texts = LinearLayout(context).apply { orientation = VERTICAL }
        texts.addView(TextView(context).apply {
            text = title; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f); setTextColor(MenuStyle.BODY); setTypeface(MenuStyle.medium())
        })
        texts.addView(helpText.apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.25f); setTextColor(MenuStyle.HELP) },
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (2 * dp).toInt() })
        content.addView(texts, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        control = SegmentedControl(context, options, label, { "$title: ${label(it)}. ${help(it)}" }) { o -> helpText.text = help(o); onChange(o) }
        addView(control, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = (40 * dp).toInt() })
        addView(RuleView(context, null), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        select(initial)
    }

    fun select(option: T) { control.select(option); helpText.text = help(option) }
}

/**
 * One vector: a colour dot, the name (it may wrap), the speed in tabular figures to the right, and a round mark. A tap anywhere on the row chooses or
 * clears it ([onChoose]); touching and holding opens its details ([onDetails]). The thin line under the row is the divider and the speed on a logarithmic
 * scale (see [RuleView]). With large text the speed moves to a line of its own under the name. The unit is not repeated in each row: the control above
 * the list has it, and a screen reader says it with every value.
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class VectorRow(
    context: Context, val vectorId: String, val vectorName: String, private val colour: Int, initial: Boolean,
    private val onChoose: (Boolean) -> Unit, onDetails: () -> Unit,
) : LinearLayout(context) {
    private val dp = context.dpf()
    private val mark = ChoiceMark(context, colour)
    private val right = TextView(context)           // the speed to the right of the name
    private val below = TextView(context)           // the same speed under the name, for large text
    private val large = resources.configuration.fontScale >= 1.3f
    private var number = ""
    private var unit = SpeedUnit.KM_S
    private val rule = RuleView(context, colour)

    init {
        orientation = VERTICAL
        isClickable = true; isFocusable = true; isLongClickable = true
        background = faintRipple()
        val content = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (48 * dp).toInt(); setPadding(0, (6 * dp).toInt(), 0, (6 * dp).toInt())
        }
        content.addView(View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(colour) }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams((10 * dp).toInt(), (10 * dp).toInt()).apply { marginEnd = (10 * dp).toInt() })
        val names = LinearLayout(context).apply { orientation = VERTICAL }
        names.addView(TextView(context).apply {
            text = vectorName; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f); setTextColor(MenuStyle.BODY)
        })
        for (tv in listOf(right, below)) tv.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.8f); setTextColor(MenuStyle.BODY); setTypeface(MenuStyle.medium())
            fontFeatureSettings = "tnum"; maxLines = 1
        }
        if (large) names.addView(below)                                       // large text: the speed gets a line of its own
        content.addView(names, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (12 * dp).toInt() })
        if (!large) content.addView(right, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = (20 * dp).toInt() })
        content.addView(mark, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(rule, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        mark.setChecked(initial)
        setOnClickListener { mark.setChecked(!mark.checked); onChoose(mark.checked); describe() }
        setOnLongClickListener { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); onDetails(); true }
        describe()
    }

    val chosen get() = mark.checked

    /** Shows the speed (already formatted in the chosen unit) and where it falls on the logarithmic scale. */
    fun setValue(formatted: String, u: SpeedUnit, scaleFraction: Float) {
        if (formatted != number || u != unit) {
            number = formatted; unit = u
            right.text = formatted; below.text = formatted
            describe()
        }
        rule.setFraction(scaleFraction)
    }

    private fun describe() {
        contentDescription = if (number.isEmpty()) vectorName else "$vectorName, $number ${unit.spoken}"
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "CheckBox"
        info.isCheckable = true
        setChecked(info, mark.checked)
    }
}

/**
 * A row that unfolds a text: an icon, a title and an arrow that points down when it is folded and up when it is open. The text is read as part of the row.
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class CollapsibleRow(context: Context, iconRes: Int, title: String, body: String) : LinearLayout(context) {
    private val dp = context.dpf()
    private val arrow = ImageView(context).apply { setImageResource(R.drawable.ic_menu_chevron); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    private val text = TextView(context)
    var expanded = false
        private set

    init {
        orientation = VERTICAL
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (48 * dp).toInt(); isClickable = true; isFocusable = true; background = faintRipple()
            contentDescription = title
        }
        header.addView(ImageView(context).apply { setImageResource(iconRes); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO },
            LayoutParams((20 * dp).toInt(), (20 * dp).toInt()).apply { marginEnd = (10 * dp).toInt() })
        header.addView(TextView(context).apply {
            this.text = title; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setTextColor(MenuStyle.INACTIVE); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        arrow.setColorFilter(MenuStyle.INACTIVE, PorterDuff.Mode.SRC_IN)
        arrow.rotation = 180f
        header.addView(arrow, LayoutParams((15 * dp).toInt(), (15 * dp).toInt()).apply { marginEnd = (3 * dp).toInt() })
        header.setOnClickListener { setExpanded(!expanded) }
        header.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "Button"
                info.addAction(if (expanded) AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE else AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND)
            }
        }
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        text.apply { this.text = body; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f); setTextColor(MenuStyle.HELP); setLineSpacing(0f, 1.1f); visibility = View.GONE
            setPadding(0, (2 * dp).toInt(), 0, (10 * dp).toInt()) }
        addView(text, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun setExpanded(on: Boolean) {
        expanded = on
        text.visibility = if (on) View.VISIBLE else View.GONE
        arrow.animate().rotation(if (on) 0f else 180f).setDuration(150).start()
        if (on) post { text.requestRectangleOnScreen(Rect(0, 0, text.width, text.height), false) }      // show the text when the list is long
    }
}

/** A row that opens another page: an icon, a title and an arrow to the right. */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class LinkRow(context: Context, iconRes: Int, title: String, onOpen: () -> Unit) : LinearLayout(context) {
    private val dp = context.dpf()

    init {
        orientation = VERTICAL
        isClickable = true; isFocusable = true; background = faintRipple()
        val content = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = (50 * dp).toInt() }
        content.addView(ImageView(context).apply { setImageResource(iconRes); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO },
            LayoutParams((21 * dp).toInt(), (21 * dp).toInt()).apply { marginStart = (4 * dp).toInt(); marginEnd = (14 * dp).toInt() })
        content.addView(TextView(context).apply {
            text = title; setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f); setTextColor(MenuStyle.BODY); setTypeface(MenuStyle.medium())
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        content.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_menu_chevron); rotation = 90f; setColorFilter(MenuStyle.INACTIVE, PorterDuff.Mode.SRC_IN)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams((15 * dp).toInt(), (15 * dp).toInt()).apply { marginEnd = (3 * dp).toInt() })
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(RuleView(context, null), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        setOnClickListener { onOpen() }
        contentDescription = title
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "Button"
    }
}

/**
 * One thing the search found: a dot in its colour, its name and, under it, what it is. A tap calls [onPick]; the row is one button, read as
 * the name and what it is.
 */
@SuppressLint("ViewConstructor")   // built in code only, never from XML
class FoundRow(context: Context, name: String, what: String, colour: Int, onPick: () -> Unit) : LinearLayout(context) {
    private val dp = context.dpf()

    init {
        orientation = VERTICAL
        isClickable = true; isFocusable = true; background = faintRipple()
        val content = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = (52 * dp).toInt() }
        content.addView(View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(colour or 0xFF000000.toInt()) }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams((9 * dp).toInt(), (9 * dp).toInt()).apply { marginStart = (10 * dp).toInt(); marginEnd = (16 * dp).toInt() })
        val text = LinearLayout(context).apply { orientation = VERTICAL; setPadding(0, (7 * dp).toInt(), 0, (7 * dp).toInt()) }
        text.addView(TextView(context).apply {
            this.text = name; setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); setTextColor(MenuStyle.BODY); setTypeface(MenuStyle.medium())
        })
        text.addView(TextView(context).apply {
            this.text = what; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f); setTextColor(MenuStyle.HELP); setPadding(0, (2 * dp).toInt(), 0, 0)
        })
        content.addView(text, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(RuleView(context, null), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        setOnClickListener { onPick() }
        contentDescription = "$name, $what"
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "Button"
    }
}

/** Tells a screen reader whether [info] is checked: with the state constants from Android 16 (API 36), where the boolean form is deprecated, and the boolean before it. */
@Suppress("DEPRECATION")
internal fun setChecked(info: AccessibilityNodeInfo, checked: Boolean) {
    if (Build.VERSION.SDK_INT >= 36) info.setChecked(if (checked) AccessibilityNodeInfo.CHECKED_STATE_TRUE else AccessibilityNodeInfo.CHECKED_STATE_FALSE)
    else info.isChecked = checked
}
