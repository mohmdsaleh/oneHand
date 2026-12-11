package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

enum class CursorShape { ARROW, DOT, RING, CROSS }

/** Which page the keyboard shows. EMOJI is only reachable from the keyboard itself. */
enum class KbLayoutId { EN, AR, NUM, EMOJI }

/** Phone-sized keyboard (four rows plus a bottom row) or the full PC-style one. AUTO picks by screen width. */
enum class KbMode { AUTO, COMPACT, FULL }

enum class SwipeDir { LEFT, RIGHT, UP, DOWN }

/** Mouse and keyboard feel for one situation, e.g. games or the browser. */
@Serializable
data class InputProfile(
    val id: String,
    val name: String,
    val mouseSpeedPercent: Int = 100,
    val mouseScrollPercent: Int = 100,
    val mouseNaturalScroll: Boolean = true,
    val keyboardScalePercent: Int = 100,
    val keyboardLayout: KbLayoutId = KbLayoutId.EN,
)

/** What the mouse pad and the keyboard use right now, after applying the profile of the app in front. */
data class EffectiveInput(
    val speedPercent: Int, val scrollPercent: Int, val naturalScroll: Boolean, val keyboardScale: Int, val layout: KbLayoutId,
)

/** A hardware-keyboard shortcut that runs an action, e.g. Ctrl+Space opens the pie. */
@Serializable
data class KeyShortcut(
    val id: String,
    val keyCode: Int,
    val ctrl: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false,
    val meta: Boolean = false,
    val action: ActionRef = ActionRef.None,
) {
    val label: String get() = KeyShortcuts.label(this)
}

object KeyShortcuts {
    private const val CTRL = 0x1000
    private const val SHIFT = 0x1
    private const val ALT = 0x2
    private const val META = 0x10000

    private fun isModifier(code: Int) = code in setOf(Keys.CTRL_LEFT, 114, Keys.SHIFT_LEFT, 60, Keys.ALT_LEFT, 58, Keys.META_LEFT, 118)

    /** A shortcut must not swallow plain typing: it needs Ctrl, Alt or Win, or be a function key. */
    fun isValid(s: KeyShortcut): Boolean =
        !isModifier(s.keyCode) && (s.ctrl || s.alt || s.meta || s.keyCode in Keys.F1..(Keys.F1 + 11))

    fun matches(s: KeyShortcut, keyCode: Int, metaState: Int): Boolean =
        s.keyCode == keyCode && s.ctrl == (metaState and CTRL != 0) && s.shift == (metaState and SHIFT != 0) &&
            s.alt == (metaState and ALT != 0) && s.meta == (metaState and META != 0)

    fun find(list: List<KeyShortcut>, keyCode: Int, metaState: Int): KeyShortcut? =
        if (isModifier(keyCode)) null else list.firstOrNull { !it.action.isNone && isValid(it) && matches(it, keyCode, metaState) }

    fun label(s: KeyShortcut): String = buildList {
        if (s.ctrl) add("Ctrl"); if (s.alt) add("Alt"); if (s.shift) add("Shift"); if (s.meta) add("Win")
        add(keyName(s.keyCode))
    }.joinToString("+")

    fun keyName(code: Int): String = when (code) {
        in Keys.A..(Keys.A + 25) -> ('A' + (code - Keys.A)).toString()
        in Keys.N0..(Keys.N0 + 9) -> (code - Keys.N0).toString()
        in Keys.F1..(Keys.F1 + 11) -> "F${code - Keys.F1 + 1}"
        Keys.SPACE -> "Space"; Keys.ENTER -> "Enter"; Keys.TAB -> "Tab"; Keys.ESCAPE -> "Esc"; Keys.DEL -> "Backspace"
        Keys.FORWARD_DEL -> "Del"; Keys.DPAD_UP -> "↑"; Keys.DPAD_DOWN -> "↓"; Keys.DPAD_LEFT -> "←"; Keys.DPAD_RIGHT -> "→"
        Keys.MOVE_HOME -> "Home"; Keys.MOVE_END -> "End"; Keys.PAGE_UP -> "PgUp"; Keys.PAGE_DOWN -> "PgDn"; Keys.INSERT -> "Ins"
        Keys.COMMA -> ","; Keys.PERIOD -> "."; Keys.SLASH -> "/"; Keys.SEMICOLON -> ";"; Keys.APOSTROPHE -> "'"
        Keys.LEFT_BRACKET -> "["; Keys.RIGHT_BRACKET -> "]"; Keys.BACKSLASH -> "\\"; Keys.MINUS -> "-"; Keys.EQUALS -> "="; Keys.GRAVE -> "`"
        else -> "Key $code"
    }
}

/** Where a handle sits on one particular display resolution (the key is "WIDTHxHEIGHT" in pixels). */
@Serializable
data class HandleLayout(val positionPercent: Int, val lengthDp: Int, val thicknessDp: Int)

object DisplayKey {
    fun of(widthPx: Int, heightPx: Int) = "${widthPx}x$heightPx"
}

/** A floating window's place on screen. */
data class WindowRect(val x: Int, val y: Int, val w: Int, val h: Int) {
    /** Keeps at least a grip of the window on screen and the size between [minW]x[minH] and the screen. */
    fun clamp(screenW: Int, screenH: Int, minW: Int, minH: Int, grip: Int = 64): WindowRect {
        val nw = w.coerceIn(minW.coerceAtMost(screenW), screenW)
        val nh = h.coerceIn(minH.coerceAtMost(screenH), screenH)
        return WindowRect(
            x.coerceIn(grip - nw, (screenW - grip).coerceAtLeast(grip - nw)),
            y.coerceIn(0, (screenH - grip).coerceAtLeast(0)), nw, nh,
        )
    }

    fun encode() = "$x,$y,$w,$h"

    companion object {
        fun decode(s: String?): WindowRect? {
            val p = s?.split(',')?.mapNotNull { it.toIntOrNull() } ?: return null
            return if (p.size == 4) WindowRect(p[0], p[1], p[2], p[3]) else null
        }
    }
}
