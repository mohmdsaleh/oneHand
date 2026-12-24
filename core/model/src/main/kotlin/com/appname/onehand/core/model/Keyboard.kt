package com.appname.onehand.core.model

/** Android key codes (android.view.KeyEvent) without depending on Android, so the logic can be tested. */
object Keys {
    const val BACK = 4
    const val N0 = 7
    const val DPAD_UP = 19
    const val DPAD_DOWN = 20
    const val DPAD_LEFT = 21
    const val DPAD_RIGHT = 22
    const val A = 29
    const val COMMA = 55
    const val PERIOD = 56
    const val ALT_LEFT = 57
    const val SHIFT_LEFT = 59
    const val TAB = 61
    const val SPACE = 62
    const val ENTER = 66
    const val DEL = 67
    const val GRAVE = 68
    const val MINUS = 69
    const val EQUALS = 70
    const val LEFT_BRACKET = 71
    const val RIGHT_BRACKET = 72
    const val BACKSLASH = 73
    const val SEMICOLON = 74
    const val APOSTROPHE = 75
    const val SLASH = 76
    const val MENU = 82
    const val PAGE_UP = 92
    const val PAGE_DOWN = 93
    const val ESCAPE = 111
    const val FORWARD_DEL = 112
    const val CTRL_LEFT = 113
    const val CAPS_LOCK = 115
    const val SYSRQ = 120
    const val META_LEFT = 117
    const val MOVE_HOME = 122
    const val MOVE_END = 123
    const val INSERT = 124
    const val F1 = 131

    /** Key code of the letter [c] ('a'..'z'). */
    fun letter(c: Char) = A + (c.lowercaseChar() - 'a')
    fun digit(d: Int) = N0 + d
    fun function(n: Int) = F1 + (n - 1)
}

/** The modifier keys the on-screen keyboard can hold down. */
enum class Mod(val keyCode: Int, val meta: Int) {
    // META_* masks of android.view.KeyEvent: the generic bit plus the left-key bit.
    CTRL(Keys.CTRL_LEFT, 0x1000 or 0x2000),
    SHIFT(Keys.SHIFT_LEFT, 0x1 or 0x40),
    ALT(Keys.ALT_LEFT, 0x2 or 0x10),
    META(Keys.META_LEFT, 0x10000 or 0x20000),
}

enum class ModState { OFF, ONCE, LOCKED }

/** One key event for the injector. */
data class KeyCommand(val keyCode: Int, val down: Boolean, val meta: Int, val repeat: Int = 0)

/** A shortcut sent as one chord: modifiers down, key down and up, modifiers up. */
data class KeyCombo(val label: String, val code: Int, val mods: Set<Mod> = emptySet())

/**
 * Sticky modifiers and key presses for the on-screen keyboard, as the key events a physical keyboard
 * would produce. Tapping a modifier arms it for the next key (ONCE); tapping it twice quickly locks it
 * (LOCKED); tapping an armed or locked modifier again clears it. A modifier is only pressed for real around
 * a key (Ctrl down, key down, key up, Ctrl up), so an armed Ctrl never leaves the system with a stuck key;
 * mouse events still carry [meta], so Ctrl+click and Shift+click work.
 */
class KeyboardEngine {
    private val states = Mod.entries.associateWith { ModState.OFF }.toMutableMap()
    private val armedAt = HashMap<Mod, Long>()
    private val down = LinkedHashSet<Mod>()

    private class Finger(val downAt: Long, val was: ModState, val armedAt: Long)

    /** Modifiers a finger is on right now. They are not let go by other keys, so Shift held with one finger types capitals. */
    private val fingers = HashMap<Mod, Finger>()

    fun state(m: Mod): ModState = states.getValue(m)

    /** Caps Lock as a software key: locks (or unlocks) [m] without any real key event. */
    fun toggleLock(m: Mod) {
        states[m] = if (states.getValue(m) == ModState.LOCKED) ModState.OFF else ModState.LOCKED
    }

    /** Meta state of the armed and locked modifiers, for key and mouse events. */
    val meta: Int get() = states.filterValues { it != ModState.OFF }.keys.fold(0) { acc, m -> acc or m.meta }

    /** A tap on a modifier key. [now] is a millisecond clock; a second tap within [DOUBLE_TAP_MS] locks it. Nothing is sent yet. */
    fun tapModifier(m: Mod, now: Long = 0L): List<KeyCommand> {
        when (states.getValue(m)) {
            ModState.OFF -> { states[m] = ModState.ONCE; armedAt[m] = now }
            ModState.ONCE -> states[m] = if (now - (armedAt[m] ?: 0L) <= DOUBLE_TAP_MS) ModState.LOCKED else ModState.OFF
            ModState.LOCKED -> states[m] = ModState.OFF
        }
        return emptyList()
    }

    /**
     * A finger goes down on a modifier: it counts at once (the next key already carries it).
     * A quick tap leaves it armed for one key (a second quick tap locks it, another clears it);
     * keeping the finger down holds it for real, like a physical key, until the finger lifts.
     */
    fun modifierDown(m: Mod, now: Long): List<KeyCommand> {
        val was = states.getValue(m)
        fingers[m] = Finger(now, was, armedAt[m] ?: 0L)
        if (was == ModState.OFF) { states[m] = ModState.ONCE; armedAt[m] = now }
        return emptyList()
    }

    /** The finger has stayed on the modifier long enough to be a hold: press the real key now. */
    fun modifierHold(m: Mod): List<KeyCommand> {
        if (m !in fingers || m in down) return emptyList()
        val out = mutableListOf<KeyCommand>()
        down += m
        out += KeyCommand(m.keyCode, true, down.fold(0) { acc, d -> acc or d.meta })
        return out
    }

    fun modifierUp(m: Mod, now: Long): List<KeyCommand> {
        val f = fingers.remove(m) ?: return emptyList()
        val long = now - f.downAt >= HOLD_MS
        states[m] = when {
            long -> ModState.OFF
            f.was == ModState.OFF -> ModState.ONCE
            f.was == ModState.ONCE -> if (now - f.armedAt <= DOUBLE_TAP_MS) ModState.LOCKED else ModState.OFF
            else -> ModState.OFF
        }
        val out = mutableListOf<KeyCommand>()
        if (m in down && states[m] != ModState.LOCKED) {
            down -= m
            out += KeyCommand(m.keyCode, false, down.fold(0) { acc, d -> acc or d.meta })
        }
        return out
    }

    private fun pressMods(out: MutableList<KeyCommand>) {
        var meta = down.fold(0) { acc, m -> acc or m.meta }
        for (m in Mod.entries) if (states.getValue(m) != ModState.OFF && m !in down) {
            down += m
            meta = meta or m.meta
            out += KeyCommand(m.keyCode, true, meta)
        }
    }

    private fun releaseMods(out: MutableList<KeyCommand>) {
        var meta = down.fold(0) { acc, m -> acc or m.meta }
        for (m in down.toList().reversed()) {
            if (m in fingers) continue
            meta = meta and m.meta.inv()
            out += KeyCommand(m.keyCode, false, meta)
            down -= m
        }
        for (m in Mod.entries) if (states.getValue(m) == ModState.ONCE && m !in fingers) states[m] = ModState.OFF
    }

    /** Key down. The armed modifiers go down first, once, and stay down while the key repeats. */
    fun keyDown(code: Int, repeat: Int = 0): List<KeyCommand> {
        val out = mutableListOf<KeyCommand>()
        if (repeat == 0) pressMods(out)
        out += KeyCommand(code, true, meta, repeat)
        return out
    }

    /** Key up, then the modifiers let go; armed ones are used up, locked ones stay armed. */
    fun keyUp(code: Int): List<KeyCommand> {
        val out = mutableListOf(KeyCommand(code, false, meta))
        releaseMods(out)
        return out
    }

    /** A key that typed text instead of pressing a key: only uses up the armed modifiers. */
    fun textTyped() {
        for (m in Mod.entries) if (states.getValue(m) == ModState.ONCE && m !in fingers) states[m] = ModState.OFF
    }

    /** A shortcut such as Ctrl+C on top of the armed modifiers, as one chord. */
    fun combo(c: KeyCombo): List<KeyCommand> {
        val out = mutableListOf<KeyCommand>()
        val saved = states.toMap()
        for (m in c.mods) if (states.getValue(m) == ModState.OFF) states[m] = ModState.ONCE
        pressMods(out)
        out += KeyCommand(c.code, true, meta)
        out += KeyCommand(c.code, false, meta)
        releaseMods(out)
        // Modifiers the person had locked stay locked.
        for (m in Mod.entries) if (saved.getValue(m) == ModState.LOCKED) states[m] = ModState.LOCKED
        return out
    }

    /** Lets go of everything (the keyboard closed). */
    fun releaseAll(): List<KeyCommand> {
        val out = mutableListOf<KeyCommand>()
        fingers.clear()
        releaseMods(out)
        for (m in Mod.entries) states[m] = ModState.OFF
        return out
    }

    companion object {
        const val DOUBLE_TAP_MS = 450L

        /** A finger that stays on a modifier this long is holding it, not tapping it. */
        const val HOLD_MS = 280L
    }
}

/** One key of the layout. [shifted] is what shows (and what a person expects) while Shift is held. */
data class KeyDef(
    val label: String, val code: Int, val weight: Float = 1f, val shifted: String? = null, val mod: Mod? = null, val repeat: Boolean = false,
    /** Text typed by this key (Arabic letters, symbols) instead of a key press; [code] is used when Ctrl, Alt or Win are held. */
    val text: String? = null, val shiftedText: String? = null,
    /** Keys that change the keyboard itself (switch page) or only add space between keys. */
    val special: KeySpecial? = null,
    /** A whole shortcut on one key, e.g. Ctrl+C. */
    val combo: KeyCombo? = null,
)

/** The row of keys the person arranges: names of keys, ^X for Ctrl+X, anything else is typed as it is. */
object CustomRow {
    const val MAX = 14

    private fun ctrl(label: String, letter: Char) = KeyDef(label, Keys.letter(letter), combo = KeyCombo(label, Keys.letter(letter), setOf(Mod.CTRL)))

    private val named: Map<String, KeyDef> = listOf(
        KeyDef("Tab", Keys.TAB), KeyDef("Esc", Keys.ESCAPE), KeyDef("Enter", Keys.ENTER), KeyDef("Del", Keys.FORWARD_DEL, repeat = true),
        KeyDef("⌫", Keys.DEL, repeat = true), KeyDef("Home", Keys.MOVE_HOME), KeyDef("End", Keys.MOVE_END),
        KeyDef("PgUp", Keys.PAGE_UP, repeat = true), KeyDef("PgDn", Keys.PAGE_DOWN, repeat = true),
        KeyDef("←", Keys.DPAD_LEFT, repeat = true), KeyDef("→", Keys.DPAD_RIGHT, repeat = true),
        KeyDef("↑", Keys.DPAD_UP, repeat = true), KeyDef("↓", Keys.DPAD_DOWN, repeat = true),
        KeyDef("Ctrl", Keys.CTRL_LEFT, mod = Mod.CTRL), KeyDef("Shift", Keys.SHIFT_LEFT, mod = Mod.SHIFT),
        KeyDef("Alt", Keys.ALT_LEFT, mod = Mod.ALT), KeyDef("Win", Keys.META_LEFT, mod = Mod.META),
        ctrl("Copy", 'c'), ctrl("Paste", 'v'), ctrl("Cut", 'x'), ctrl("Undo", 'z'), ctrl("Redo", 'y'), ctrl("All", 'a'),
    ).associateBy { it.label }

    /** Every name that can be added, plus some symbols worth having close. */
    val choices: List<String> = named.keys.toList() + listOf("@", "#", "/", "\\", "|", "~", "_", "{", "}", "[", "]", "<", ">", "=")

    fun tokens(spec: String): List<String> = spec.split(Regex("\\s+")).filter { it.isNotEmpty() }.take(MAX)

    fun join(tokens: List<String>): String = tokens.take(MAX).joinToString(" ")

    /** Moves the token at [from] by [by] places. */
    fun shift(spec: String, from: Int, by: Int): String {
        val list = tokens(spec).toMutableList()
        val to = from + by
        if (from !in list.indices || to !in list.indices) return join(list)
        list.add(to, list.removeAt(from))
        return join(list)
    }

    fun parse(spec: String): List<KeyDef> = tokens(spec).map { t ->
        named[t] ?: named.entries.firstOrNull { it.key.equals(t, ignoreCase = true) }?.value
            ?: if (t.length == 2 && t[0] == '^' && t[1].lowercaseChar() in 'a'..'z') ctrl(t.uppercase(), t[1].lowercaseChar())
            else KeyDef(t.take(12), Keys.SPACE, text = t)
    }
}

enum class KeySpecial { SPACER, PAGE_EN, PAGE_AR, PAGE_NUM, PAGE_EMOJI }

/** Editing done through the accessibility service when real key events cannot be sent (Shizuku is off). */
enum class TextEdit { BACKSPACE, DELETE, ENTER, LEFT, RIGHT, HOME, END }

object KeyEdits {
    fun forCode(code: Int): TextEdit? = when (code) {
        Keys.DEL -> TextEdit.BACKSPACE
        Keys.FORWARD_DEL -> TextEdit.DELETE
        Keys.ENTER -> TextEdit.ENTER
        Keys.DPAD_LEFT -> TextEdit.LEFT
        Keys.DPAD_RIGHT -> TextEdit.RIGHT
        Keys.MOVE_HOME -> TextEdit.HOME
        Keys.MOVE_END -> TextEdit.END
        else -> null
    }

    /** The character a key types when it cannot send a key event, or null for keys that type nothing (Esc, F-keys, Tab …). */
    fun charFor(def: KeyDef, shifted: Boolean): String? {
        def.text?.let { return if (shifted) def.shiftedText ?: it else it }
        if (def.code == Keys.SPACE) return " "
        if (def.code == Keys.TAB) return "\t"
        val label = if (shifted) def.shifted ?: def.label else def.label
        return label.takeIf { it.length == 1 && !it[0].isISOControl() && it[0] !in "⌫↑↓←→" }
    }
}

object KeyboardLayout {
    private fun k(label: String, code: Int, shifted: String? = null, weight: Float = 1f, repeat: Boolean = false) = KeyDef(label, code, weight, shifted, repeat = repeat)
    private fun mod(label: String, m: Mod, weight: Float = 1.4f) = KeyDef(label, m.keyCode, weight, mod = m)

    val functionRow: List<KeyDef> = listOf(k("Esc", Keys.ESCAPE)) + (1..12).map { k("F$it", Keys.function(it)) }

    private fun t(text: String, code: Int, shifted: String? = null, weight: Float = 1f) =
        KeyDef(text, code, weight, shifted, text = text, shiftedText = shifted)

    private val bottomRow: List<KeyDef> = listOf(
        mod("Ctrl", Mod.CTRL, 1.4f), mod("Win", Mod.META, 1.2f), mod("Alt", Mod.ALT, 1.2f),
        k("Space", Keys.SPACE, null, 5f, repeat = true),
        mod("Alt", Mod.ALT, 1.2f), mod("Ctrl", Mod.CTRL, 1.4f),
        k("←", Keys.DPAD_LEFT, null, 1f, repeat = true), k("↓", Keys.DPAD_DOWN, null, 1f, repeat = true), k("→", Keys.DPAD_RIGHT, null, 1f, repeat = true),
        k("Del", Keys.FORWARD_DEL, null, 1.1f, repeat = true),
    )

    /** Arabic letters on the standard Arabic 101 positions. Each key still has its QWERTY code for shortcuts such as Ctrl+C. */
    val arabicRows: List<List<KeyDef>> = listOf(
        listOf(
            k("Esc", Keys.ESCAPE),
            t("ذ", Keys.GRAVE, "ّ"),
            k("1", Keys.digit(1), "!"), k("2", Keys.digit(2), "@"), k("3", Keys.digit(3), "#"), k("4", Keys.digit(4), "$"),
            k("5", Keys.digit(5), "%"), k("6", Keys.digit(6), "^"), k("7", Keys.digit(7), "&"), k("8", Keys.digit(8), "*"),
            k("9", Keys.digit(9), "("), k("0", Keys.digit(0), ")"), k("-", Keys.MINUS, "_"), k("=", Keys.EQUALS, "+"),
            k("⌫", Keys.DEL, null, 1.6f, repeat = true),
        ),
        listOf(k("Tab", Keys.TAB, null, 1.4f)) + listOf(
            t("ض", Keys.letter('q'), "َ"), t("ص", Keys.letter('w'), "ً"), t("ث", Keys.letter('e'), "ُ"), t("ق", Keys.letter('r'), "ٌ"),
            t("ف", Keys.letter('t'), "لإ"), t("غ", Keys.letter('y'), "إ"), t("ع", Keys.letter('u'), "‘"), t("ه", Keys.letter('i'), "÷"),
            t("خ", Keys.letter('o'), "×"), t("ح", Keys.letter('p'), "؛"), t("ج", Keys.LEFT_BRACKET, "<"), t("د", Keys.RIGHT_BRACKET, ">"),
        ) + k("\\", Keys.BACKSLASH, "|", 1.2f),
        listOf(k("Caps", Keys.CAPS_LOCK, null, 1.7f)) + listOf(
            t("ش", Keys.letter('a'), "ِ"), t("س", Keys.letter('s'), "ٍ"), t("ي", Keys.letter('d'), "]"), t("ب", Keys.letter('f'), "["),
            t("ل", Keys.letter('g'), "لأ"), t("ا", Keys.letter('h'), "أ"), t("ت", Keys.letter('j'), "ـ"), t("ن", Keys.letter('k'), "،"),
            t("م", Keys.letter('l'), "/"), t("ك", Keys.SEMICOLON, ":"), t("ط", Keys.APOSTROPHE, "\""),
        ) + k("Enter", Keys.ENTER, null, 2f),
        listOf(mod("Shift", Mod.SHIFT, 2.2f)) + listOf(
            t("ئ", Keys.letter('z'), "~"), t("ء", Keys.letter('x'), "ْ"), t("ؤ", Keys.letter('c'), "}"), t("ر", Keys.letter('v'), "{"),
            t("لا", Keys.letter('b'), "لآ"), t("ى", Keys.letter('n'), "آ"), t("ة", Keys.letter('m'), "'"),
            t("و", Keys.COMMA, ","), t("ز", Keys.PERIOD, "."), t("ظ", Keys.SLASH, "؟"),
            k("↑", Keys.DPAD_UP, null, 1f, repeat = true), mod("Shift", Mod.SHIFT, 1.2f),
        ),
        bottomRow,
    )

    /** Digits, operators and common symbols; symbols are typed as text so they don't depend on Shift. */
    val numericRows: List<List<KeyDef>> = listOf(
        listOf(k("Esc", Keys.ESCAPE), t("(", Keys.digit(9)), t(")", Keys.digit(0)), t("%", Keys.digit(5)), t("=", Keys.EQUALS), t("#", Keys.digit(3)), t("@", Keys.digit(2)), k("⌫", Keys.DEL, null, 1.6f, repeat = true)),
        listOf(k("7", Keys.digit(7)), k("8", Keys.digit(8)), k("9", Keys.digit(9)), t("/", Keys.SLASH), t("*", Keys.digit(8)), t("&", Keys.digit(7)), t("$", Keys.digit(4)), t("€", Keys.digit(4))),
        listOf(k("4", Keys.digit(4)), k("5", Keys.digit(5)), k("6", Keys.digit(6)), t("-", Keys.MINUS), t("+", Keys.EQUALS), t("_", Keys.MINUS), t("!", Keys.digit(1)), t("?", Keys.SLASH)),
        listOf(k("1", Keys.digit(1)), k("2", Keys.digit(2)), k("3", Keys.digit(3)), t(".", Keys.PERIOD), t(",", Keys.COMMA), t(":", Keys.SEMICOLON), t(";", Keys.SEMICOLON), t("\"", Keys.APOSTROPHE)),
        listOf(k("0", Keys.digit(0), null, 2f), t("،", Keys.COMMA), t("؟", Keys.SLASH), k("Space", Keys.SPACE, null, 2f, repeat = true), special("ABC", KeySpecial.PAGE_EN, 1f), k("Enter", Keys.ENTER, null, 1.6f)),
    )

    private fun special(label: String, s: KeySpecial, weight: Float = 1.3f) = KeyDef(label, -1, weight, special = s)
    private fun gap(weight: Float) = KeyDef("", -1, weight, special = KeySpecial.SPACER)

    private val numberRow: List<KeyDef> = listOf(
        k("1", Keys.digit(1), "!"), k("2", Keys.digit(2), "@"), k("3", Keys.digit(3), "#"), k("4", Keys.digit(4), "$"),
        k("5", Keys.digit(5), "%"), k("6", Keys.digit(6), "^"), k("7", Keys.digit(7), "&"), k("8", Keys.digit(8), "*"),
        k("9", Keys.digit(9), "("), k("0", Keys.digit(0), ")"),
    )

    private fun compactBottom(pageKey: KeyDef, comma: KeyDef, period: KeyDef) = listOf(
        mod("Ctrl", Mod.CTRL, 1.1f), special("?123", KeySpecial.PAGE_NUM, 1.2f), pageKey, k("Esc", Keys.ESCAPE, null, 1f), comma,
        k("Space", Keys.SPACE, null, 3f, repeat = true), period, k("Del", Keys.FORWARD_DEL, null, 1f, repeat = true), k("⏎", Keys.ENTER, null, 1.3f),
    )

    /** The phone keyboard: the number row, three letter rows and one bottom row, with big keys. */
    val compactEn: List<List<KeyDef>> = listOf(
        numberRow,
        "qwertyuiop".map { k(it.toString(), Keys.letter(it), it.uppercase()) },
        listOf(gap(0.5f)) + "asdfghjkl".map { k(it.toString(), Keys.letter(it), it.uppercase()) } + gap(0.5f),
        listOf(mod("Shift", Mod.SHIFT, 1.5f)) + "zxcvbnm".map { k(it.toString(), Keys.letter(it), it.uppercase()) } + k("⌫", Keys.DEL, null, 1.5f, repeat = true),
        compactBottom(special("ع", KeySpecial.PAGE_AR, 1f), k(",", Keys.COMMA, "<"), k(".", Keys.PERIOD, ">")),
    )

    val compactAr: List<List<KeyDef>> = listOf(
        numberRow,
        listOf("ض" to 'q', "ص" to 'w', "ث" to 'e', "ق" to 'r', "ف" to 't', "غ" to 'y', "ع" to 'u', "ه" to 'i', "خ" to 'o', "ح" to 'p')
            .map { (a, l) -> t(a, Keys.letter(l)) } + listOf(t("ج", Keys.LEFT_BRACKET), t("د", Keys.RIGHT_BRACKET)),
        listOf("ش" to 'a', "س" to 's', "ي" to 'd', "ب" to 'f', "ل" to 'g', "ا" to 'h', "ت" to 'j', "ن" to 'k', "م" to 'l')
            .map { (a, l) -> t(a, Keys.letter(l)) } + listOf(t("ك", Keys.SEMICOLON), t("ط", Keys.APOSTROPHE)),
        listOf(mod("Shift", Mod.SHIFT, 1.5f)) +
            listOf("ئ" to 'z', "ء" to 'x', "ؤ" to 'c', "ر" to 'v', "لا" to 'b', "ى" to 'n', "ة" to 'm').map { (a, l) -> t(a, Keys.letter(l)) } +
            listOf(t("و", Keys.COMMA), t("ز", Keys.PERIOD)) + k("⌫", Keys.DEL, null, 1.5f, repeat = true),
        compactBottom(special("EN", KeySpecial.PAGE_EN, 1f), t("،", Keys.COMMA), t(".", Keys.PERIOD)),
    )

    val emojiRows: List<List<KeyDef>> = listOf(
        "😀😂🥹😍😎🤔😢😡", "👍👎👏🙏💪🤝👌✌", "❤🔥⭐✨🎉✅❌⚠", "📌📎📷📞🔔🔒🔑💡",
    ).map { line -> line.codePoints().toArray().map { String(Character.toChars(it)) }.map { e -> KeyDef(e, Keys.SPACE, text = e) } } + listOf(
        listOf(special("ABC", KeySpecial.PAGE_EN, 1.5f), k("Space", Keys.SPACE, null, 5f, repeat = true), k("⌫", Keys.DEL, null, 1.5f, repeat = true)),
    )

    /** Caps Lock and the first Ctrl key trade places (a common wish of people who use shortcuts a lot). */
    fun swapCapsCtrl(rows: List<List<KeyDef>>): List<List<KeyDef>> {
        var ctrlSwapped = false
        return rows.map { row ->
            row.map { d ->
                when {
                    d.code == Keys.CAPS_LOCK && d.mod == null -> KeyDef("Ctrl", Mod.CTRL.keyCode, d.weight, mod = Mod.CTRL)
                    d.mod == Mod.CTRL && !ctrlSwapped -> { ctrlSwapped = true; KeyDef("Caps", Keys.CAPS_LOCK, d.weight) }
                    else -> d
                }
            }
        }
    }

    /** A row of keys that type the given characters; empty when there are none. */
    fun extraRow(chars: String): List<KeyDef> =
        chars.codePoints().toArray().map { String(Character.toChars(it)) }.filter { it.isNotBlank() }.take(24)
            .map { c -> KeyDef(c, Keys.SPACE, text = c) }

    fun rowsFor(id: KbLayoutId, compact: Boolean = false): List<List<KeyDef>> = when (id) {
        KbLayoutId.EN -> if (compact) compactEn else rows
        KbLayoutId.AR -> if (compact) compactAr else arabicRows
        KbLayoutId.NUM -> numericRows
        KbLayoutId.EMOJI -> emojiRows
    }

    val rows: List<List<KeyDef>> = listOf(
        listOf(
            k("Esc", Keys.ESCAPE),
            k("`", Keys.GRAVE, "~"),
            k("1", Keys.digit(1), "!"), k("2", Keys.digit(2), "@"), k("3", Keys.digit(3), "#"), k("4", Keys.digit(4), "$"),
            k("5", Keys.digit(5), "%"), k("6", Keys.digit(6), "^"), k("7", Keys.digit(7), "&"), k("8", Keys.digit(8), "*"),
            k("9", Keys.digit(9), "("), k("0", Keys.digit(0), ")"), k("-", Keys.MINUS, "_"), k("=", Keys.EQUALS, "+"),
            k("⌫", Keys.DEL, null, 1.6f, repeat = true),
        ),
        listOf(k("Tab", Keys.TAB, null, 1.4f)) + "qwertyuiop".map { k(it.toString(), Keys.letter(it), it.uppercase()) } +
            listOf(k("[", Keys.LEFT_BRACKET, "{"), k("]", Keys.RIGHT_BRACKET, "}"), k("\\", Keys.BACKSLASH, "|", 1.2f)),
        listOf(k("Caps", Keys.CAPS_LOCK, null, 1.7f)) + "asdfghjkl".map { k(it.toString(), Keys.letter(it), it.uppercase()) } +
            listOf(k(";", Keys.SEMICOLON, ":"), k("'", Keys.APOSTROPHE, "\""), k("Enter", Keys.ENTER, null, 2f)),
        listOf(mod("Shift", Mod.SHIFT, 2.2f)) + "zxcvbnm".map { k(it.toString(), Keys.letter(it), it.uppercase()) } +
            listOf(k(",", Keys.COMMA, "<"), k(".", Keys.PERIOD, ">"), k("/", Keys.SLASH, "?"), k("↑", Keys.DPAD_UP, null, 1f, repeat = true), mod("Shift", Mod.SHIFT, 1.2f)),
        bottomRow,
    )

    /** Navigation and editing keys that don't fit the main block. */
    val navRow: List<KeyDef> = listOf(
        k("Ins", Keys.INSERT), k("Del", Keys.FORWARD_DEL, repeat = true), k("Home", Keys.MOVE_HOME), k("End", Keys.MOVE_END),
        k("PgUp", Keys.PAGE_UP, repeat = true), k("PgDn", Keys.PAGE_DOWN, repeat = true), k("Menu", Keys.MENU), k("PrtSc", Keys.SYSRQ),
    )

    val shortcuts: List<KeyCombo> = listOf(
        KeyCombo("Copy", Keys.letter('c'), setOf(Mod.CTRL)), KeyCombo("Paste", Keys.letter('v'), setOf(Mod.CTRL)),
        KeyCombo("Cut", Keys.letter('x'), setOf(Mod.CTRL)), KeyCombo("Select all", Keys.letter('a'), setOf(Mod.CTRL)),
        KeyCombo("Undo", Keys.letter('z'), setOf(Mod.CTRL)), KeyCombo("Redo", Keys.letter('y'), setOf(Mod.CTRL)),
        KeyCombo("Find", Keys.letter('f'), setOf(Mod.CTRL)), KeyCombo("Save", Keys.letter('s'), setOf(Mod.CTRL)),
        KeyCombo("New tab", Keys.letter('t'), setOf(Mod.CTRL)), KeyCombo("Close tab", Keys.letter('w'), setOf(Mod.CTRL)),
        KeyCombo("Reopen tab", Keys.letter('t'), setOf(Mod.CTRL, Mod.SHIFT)), KeyCombo("Next tab", Keys.TAB, setOf(Mod.CTRL)),
        KeyCombo("Refresh", Keys.letter('r'), setOf(Mod.CTRL)), KeyCombo("Address bar", Keys.letter('l'), setOf(Mod.CTRL)),
        KeyCombo("Switch app", Keys.TAB, setOf(Mod.ALT)), KeyCombo("Close window", Keys.function(4), setOf(Mod.ALT)),
        KeyCombo("Task manager", Keys.ESCAPE, setOf(Mod.CTRL, Mod.SHIFT)), KeyCombo("Win", Keys.META_LEFT),
    )
}
