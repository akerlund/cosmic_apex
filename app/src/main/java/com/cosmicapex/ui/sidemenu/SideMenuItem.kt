package com.cosmicapex.ui.sidemenu

/**
 * One icon of the side menu's first column. A [Toggle] switches something on or off with a tap; a [Column] and a [Choice] open the second
 * column, with switches or with options. [title] is what a screen reader says and what the short note beside the icon shows. Pure Kotlin.
 */
sealed class SideMenuItem(val id: String, val title: String, val icon: Int) {

    class Toggle(id: String, title: String, icon: Int, val isOn: () -> Boolean, val set: (Boolean) -> Unit) : SideMenuItem(id, title, icon)

    /** Opens the second column with [children]; lit while [lit] says so (its main switch is on, say). */
    class Column(id: String, title: String, icon: Int, val children: List<Toggle>, val lit: () -> Boolean) : SideMenuItem(id, title, icon)

    /** Opens the second column with [options], one of which is [chosen]; lit while [lit] says so. */
    class Choice(
        id: String, title: String, icon: Int, val options: List<Option>, val chosen: () -> String, val pick: (String) -> Unit, val lit: () -> Boolean,
    ) : SideMenuItem(id, title, icon)

    class Option(val id: String, val title: String, val help: String)

    /** Whether the icon is lit: a switch that is on, or a column whose main choice is on. */
    fun isLit(): Boolean = when (this) {
        is Toggle -> isOn()
        is Column -> lit()
        is Choice -> lit()
    }

    /** Whether a tap opens the second column. */
    val opensColumn get() = this !is Toggle
}
