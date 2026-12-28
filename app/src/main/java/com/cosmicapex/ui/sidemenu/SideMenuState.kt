package com.cosmicapex.ui.sidemenu

/**
 * Whether the side menu is open and which of its icons has the second column open (at most one). Back closes the second column first and
 * then the menu ([back]). The menu starts closed in every session; only a re-creation of the activity (the phone turned) takes it up again,
 * with its column ([restore]). Pure Kotlin, unit tested.
 */
class SideMenuState {
    var open = false
        private set
    var column: String? = null
        private set

    fun show() { open = true }

    fun close() { open = false; column = null }

    fun toggle() { if (open) close() else show() }

    /** A tap on an icon that has a second column: it opens, or closes if it is the one open; another one's closes. */
    fun tapColumn(id: String) {
        if (!open) return
        column = if (column == id) null else id
    }

    /** A switch in the first column was tapped: an open second column closes, so that the switch's note beside it is not drawn over the column.
     *  True if one was open. */
    fun closeColumn(): Boolean {
        if (column == null) return false
        column = null
        return true
    }

    /** What Back does here: closes the second column, or else the menu. False if neither was open. */
    fun back(): Boolean = when {
        column != null -> { column = null; true }
        open -> { close(); true }
        else -> false
    }

    /** Takes the menu up again after a re-creation; a column that the menu does not have (any more) is left closed. */
    fun restore(open: Boolean, column: String?, columns: Set<String>) {
        this.open = open
        this.column = if (open && column in columns) column else null
    }
}
