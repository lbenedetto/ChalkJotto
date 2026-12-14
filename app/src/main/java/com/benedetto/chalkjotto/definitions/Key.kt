package com.benedetto.chalkjotto.definitions

import android.content.Context
import android.content.res.Resources
import java.util.WeakHashMap
import android.util.TypedValue
import android.widget.TextView
import com.benedetto.chalkjotto.R

enum class KeyState(private val background: Int) {
    BLANK(R.attr.chalkKeyWhite),
    MAYBE(R.attr.chalkKeyYellow),
    MAYBE_BLUE(R.attr.chalkKeyBlue),
    MAYBE_PINK(R.attr.chalkKeyPink),
    YES(R.attr.chalkKeyGreen),
    NO(R.attr.chalkKeyRed),
    ;

    fun getBackgroundResource(context: Context): Int = resolvedFor(context.theme)[ordinal]

    private fun resolve(theme: Resources.Theme): Int {
        val outValue = TypedValue()
        theme.resolveAttribute(background, outValue, true)
        return outValue.resourceId
    }

    private class Resolved(val highContrast: Boolean, val ids: IntArray)

    companion object {
        /** Theme attributes resolved once per theme. */
        private val resolved = WeakHashMap<Resources.Theme, Resolved>()

        private fun resolvedFor(theme: Resources.Theme): IntArray = synchronized(resolved) {
            // A theme switch restyles the same Theme object before the activity is recreated
            val highContrast = DataManager.highContrastModeEnabled
            resolved[theme]?.takeIf { it.highContrast == highContrast }?.ids
                ?: IntArray(entries.size) { entries[it].resolve(theme) }
                    .also { resolved[theme] = Resolved(highContrast, it) }
        }
    }
}

data class Key(
    val letter: String,
    val view: TextView,
    var state: KeyState,
    val listeners: ArrayList<TextView>
) {
    constructor(letters: String, view: TextView) : this(letters, view, KeyState.BLANK, ArrayList())

    fun addListener(textView: TextView) {
        listeners.add(textView)
    }

    fun removeListener(textView: TextView) {
        listeners.remove(textView)
    }

    private fun notifyListeners() {
        listeners.forEach { listener ->
            listener.setBackgroundResource(state.getBackgroundResource(view.context))
        }
    }

    fun updateState(newState: KeyState) {
        if (state == newState) return
        state = newState
        view.setBackgroundResource(state.getBackgroundResource(view.context))
        notifyListeners()
    }
}