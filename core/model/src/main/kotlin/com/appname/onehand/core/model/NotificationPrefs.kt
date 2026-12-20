package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

/** How the notifications panel looks and behaves. Shared by all handles. */
@Serializable
data class NotificationPrefs(
    val showCopy: Boolean = true,
    val showShare: Boolean = true,
    val showRemind: Boolean = true,
    /** Minutes offered by the "remind me" button. */
    val remindPresets: List<Int> = listOf(5, 15, 30, 60),
    val fontScalePercent: Int = 100,
    /** Lines of text shown while a notification is collapsed. */
    val collapsedLines: Int = 2,
    val showAvatars: Boolean = true,
    /** A small number next to the title of a chat that holds several messages. */
    val showCountBadge: Boolean = true,
    val showAppIcons: Boolean = true,
    val foldGroupsByDefault: Boolean = false,
    val showOngoingByDefault: Boolean = false,
    val newestFirst: Boolean = true,
    /** Notifications of these apps never appear in the panel. */
    val excludedApps: Set<String> = emptySet(),
    val density: NotifDensity = NotifDensity.NORMAL,
    /** One section per app. Off: a single list, newest first. */
    val groupByApp: Boolean = true,
    /** Minutes a removed notification stays in the history; 0 keeps no history. */
    val historyMinutes: Int = 60,
    /** Package that "Share" always sends to; empty asks every time. */
    val shareTargetPackage: String = "",
    /** Offer copy / open / call chips for codes, links and numbers found in the text. */
    val showExtracted: Boolean = true,
    val rules: List<NotificationRule> = emptyList(),
    /** Filled, outlined or flat cards. */
    val cardStyle: NotifCardStyle = NotifCardStyle.FILLED,
    /** Corner radius of a card, in dp. */
    val cornerDp: Int = 18,
    /** Title text size relative to the body, in percent. */
    val titleScalePercent: Int = 100,
    val timeFormat: NotifTimeFormat = NotifTimeFormat.RELATIVE,
    /** Slide a card sideways to remove it. */
    val swipeToDismiss: Boolean = true,
    /** What a short swipe to the right does. */
    val swipeRight: NotifSwipeAction = NotifSwipeAction.READ,
    /** A long swipe to the right; NONE means the long swipe does what the short one does. */
    val swipeLongRight: NotifSwipeAction = NotifSwipeAction.NONE,
    val swipeLeft: NotifSwipeAction = NotifSwipeAction.REMOVE,
    val swipeLongLeft: NotifSwipeAction = NotifSwipeAction.SNOOZE,
    /** What tapping a card does. */
    val tapAction: NotifTapAction = NotifTapAction.OPEN_APP,
    /** Width of the panel when it opens as a dialog. */
    val panelWidth: NotifPanelWidth = NotifPanelWidth.NORMAL,
    /** The notification's own buttons (Reply, Mark as read …). */
    val showActions: Boolean = true,
    /** The list stays open when you tap outside it, until you close it with its X (it opens as a floating window). */
    val keepOpen: Boolean = false,
    /** Copy, share, remind and the found codes sit behind one "more" button, so the title gets the full width. */
    val toolsInMenu: Boolean = true,
    /** A thin stripe in the app's colour on the edge of each card. */
    val appStripe: Boolean = true,
    /** The title bar and its buttons sit at the bottom of the list, near the thumb. */
    val toolbarBottom: Boolean = false,
    /** One line per notification: the title and the start of the text. */
    val ultraCompact: Boolean = false,
    /** The floating list opens as a full-height panel against the right edge. */
    val dockSide: Boolean = false,
    /** Quietly removes the system's own notices (such as "... is displaying over other apps") whenever they can be removed. */
    val removeSystemNotices: Boolean = false,
    /** Ready answers offered above the reply field. */
    val quickReplies: List<String> = listOf("👍", "OK", "Thanks", "شكراً"),
) {
    fun sanitized() = copy(
        quickReplies = quickReplies.map { it.trim() }.filter { it.isNotEmpty() }.take(12),
        fontScalePercent = fontScalePercent.coerceIn(80, 150),
        cornerDp = cornerDp.coerceIn(4, 32),
        titleScalePercent = titleScalePercent.coerceIn(80, 160),
        collapsedLines = collapsedLines.coerceIn(1, 6),
        historyMinutes = historyMinutes.coerceIn(0, 7 * 24 * 60),
        rules = rules.filter { it.keywords.isNotEmpty() || it.pkg.isNotEmpty() }.take(60),
        remindPresets = remindPresets.map { it.coerceIn(1, 24 * 60) }.distinct().sorted().take(6).ifEmpty { listOf(5, 15, 30, 60) },
    )

    /** Whether to show the app's name in the panel. */
    fun visible(pkg: String) = pkg !in excludedApps
}

object NotificationShare {
    /** Several notifications as one text: "[App] title" then the body, blank line between. */
    fun bulkText(list: List<NotifInfo>): String =
        list.joinToString("\n\n") { n -> "[" + n.appName + "] " + plainText(n) }.trim()

    /** The notification as plain text, for copying and sharing: app, title, then everything it says. */
    fun plainText(n: NotifInfo): String = buildString {
        if (n.title.isNotBlank()) appendLine(n.title)
        val body = if (n.messages.isNotEmpty()) {
            NotificationText.conversation(n, max = 50).joinToString("\n") { m ->
                if (m.sender.isNotBlank()) "${m.sender}: ${m.text}" else m.text
            }
        } else NotificationText.expanded(n)
        append(body)
    }.trim()
}

/** Compact: one line each. Normal. Expanded: every notification open. Very expanded: open, bigger text and picture. */
@Serializable
enum class NotifTimeFormat { RELATIVE, CLOCK, HIDDEN }

@Serializable
enum class NotifTapAction { OPEN_APP, EXPAND, SELECT }

/** What sliding a notification card sideways can do. */
@Serializable
enum class NotifSwipeAction { NONE, REMOVE, READ, SNOOZE, COPY, OPEN }

object NotifSwipe {
    /** How far, as a fraction of the card, a swipe must go before lifting the finger acts. */
    const val ARM = 0.4f

    /** How far before the long variant takes over. */
    const val LONG = 0.75f

    /** The action for a swipe of [frac] of the card width; [right] is the direction. */
    fun pick(p: NotificationPrefs, right: Boolean, frac: Float): NotifSwipeAction {
        val long = frac > LONG
        return if (right) {
            if (long && p.swipeLongRight != NotifSwipeAction.NONE) p.swipeLongRight else p.swipeRight
        } else {
            if (long && p.swipeLongLeft != NotifSwipeAction.NONE) p.swipeLongLeft else p.swipeLeft
        }
    }

    /** Mark as read needs a button on the notification; without one it removes it, as before. */
    fun effective(a: NotifSwipeAction, hasReadButton: Boolean, clearable: Boolean): NotifSwipeAction = when {
        // Notices the system won't let go of are removed the hard way (see NotificationBridge.forceRemove), so a swipe still works on them.
        a == NotifSwipeAction.READ && !hasReadButton -> NotifSwipeAction.REMOVE
        !clearable && a == NotifSwipeAction.SNOOZE -> NotifSwipeAction.NONE
        else -> a
    }
}

@Serializable
enum class NotifPanelWidth(val maxDp: Int) { NARROW(420), NORMAL(560), WIDE(760) }

@Serializable
enum class NotifCardStyle { FILLED, OUTLINED, FLAT }

@Serializable
enum class NotifDensity { COMPACT, NORMAL, EXPANDED, VERY_EXPANDED }

@Serializable
enum class RuleAction { HIDE, PIN, HIGHLIGHT, AUTO_COPY_CODE, AUTO_REMOVE }

/**
 * "Notifications of [pkg] that contain any of [keywords] get [action]". An empty [pkg] means every app,
 * empty [keywords] means every notification of the app.
 */
@Serializable
data class NotificationRule(
    val id: String,
    val pkg: String = "",
    val keywords: List<String> = emptyList(),
    val action: RuleAction = RuleAction.HIDE,
    /** Hours of the day (0-23) in which the rule is active, [fromHour] to [toHour]; -1 means always. A window may cross midnight. */
    val fromHour: Int = -1,
    val toHour: Int = -1,
) {
    fun activeAt(hour: Int): Boolean = when {
        fromHour !in 0..23 || toHour !in 0..23 || fromHour == toHour -> true
        fromHour < toHour -> hour in fromHour until toHour
        else -> hour >= fromHour || hour < toHour
    }
}

/** Text matching that treats Arabic-Indic digits like ASCII ones and ignores case and Arabic diacritics. */
object NotificationSearch {
    fun normalize(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            in '\u0660'..'\u0669' -> append('0' + (c - '\u0660'))
            in '\u06F0'..'\u06F9' -> append('0' + (c - '\u06F0'))
            in '\u064B'..'\u065F', '\u0640' -> Unit
            else -> append(c.lowercaseChar())
        }
    }

    /** Everything a notification says, normalized, for searching. */
    fun haystack(n: NotifInfo): String = normalize(
        listOf(n.appName, n.title, n.text, n.bigText, n.subText, n.lines.joinToString(" "), n.messages.joinToString(" ") { it.sender + " " + it.text })
            .filter { it.isNotBlank() }.joinToString(" "),
    )

    fun matches(n: NotifInfo, query: String, pkgs: Set<String> = emptySet(), conversationsOnly: Boolean = false): Boolean {
        if (pkgs.isNotEmpty() && n.pkg !in pkgs) return false
        if (conversationsOnly && !n.isConversation) return false
        val words = normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        val h = haystack(n)
        return words.all { it in h }
    }
}

object NotificationRules {
    fun matches(rule: NotificationRule, n: NotifInfo, hour: Int = java.time.LocalTime.now().hour): Boolean {
        if (!rule.activeAt(hour)) return false
        if (rule.pkg.isNotEmpty() && rule.pkg != n.pkg) return false
        if (rule.keywords.isEmpty()) return true
        val h = NotificationSearch.haystack(n)
        return rule.keywords.any { k -> NotificationSearch.normalize(k.trim()).let { it.isNotEmpty() && it in h } }
    }

    /** The notifications that should be acted on automatically when they arrive. */
    fun autoActions(rules: List<NotificationRule>, n: NotifInfo): Set<RuleAction> =
        actionsFor(rules, n).filter { it == RuleAction.AUTO_COPY_CODE || it == RuleAction.AUTO_REMOVE }.toSet()

    fun actionsFor(rules: List<NotificationRule>, n: NotifInfo): Set<RuleAction> =
        rules.filter { matches(it, n) }.map { it.action }.toSet()

    /** Drops hidden ones and puts pinned ones first, keeping the order otherwise. */
    fun apply(list: List<NotifInfo>, rules: List<NotificationRule>): List<NotifInfo> {
        if (rules.isEmpty()) return list
        val kept = list.filter { RuleAction.HIDE !in actionsFor(rules, it) }
        return kept.filter { RuleAction.PIN in actionsFor(rules, it) } + kept.filter { RuleAction.PIN !in actionsFor(rules, it) }
    }
}

/** Quick replies: an entry written "app|text" is offered only for apps whose package or name contains "app". */
object QuickReplies {
    fun forApp(all: List<String>, pkg: String, appName: String): List<String> {
        val p = pkg.lowercase(); val a = appName.lowercase()
        val general = all.filter { '|' !in it }
        val specific = all.filter { '|' in it }.mapNotNull { e ->
            val k = e.substringBefore('|').trim().lowercase(); val t = e.substringAfter('|').trim()
            if (k.isNotEmpty() && t.isNotEmpty() && (k in p || k in a)) t else null
        }
        return (specific + general).distinct()
    }
}

/** Codes, links and phone numbers inside a notification, in Arabic and English texts alike. */
data class Extracted(val codes: List<String>, val links: List<String>, val phones: List<String>) {
    val isEmpty get() = codes.isEmpty() && links.isEmpty() && phones.isEmpty()
}

object NotificationExtract {
    private val codeWords = listOf(
        "otp", "code", "verification", "verify", "passcode", "password", "pin", "one-time", "one time", "security",
        "رمز", "كود", "التحقق", "تحقق", "كلمة المرور", "كلمة السر", "المرور", "الدخول", "تفعيل", "رمز التحقق",
    )
    private val linkRe = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"']+""")
    private val digitsRe = Regex("""(?<![\d.,+])\d{4,8}(?![\d])""")
    private val dashedRe = Regex("""\b\d{3}[- ]\d{3}\b""")
    private val alnumRe = Regex("""\b(?=[A-Z0-9-]*\d)(?=[A-Z0-9-]*[A-Z])[A-Z0-9]{1,4}-\d{4,8}\b""")
    private val phoneRe = Regex("""(?<![\w])\+?\d[\d ()\-]{6,16}\d""")
    private const val TRAILING = ".,;:!?)]}\u060C\u061B\u061F\"'"

    fun extract(text: String): Extracted {
        val t = NotificationSearch.normalize(text).let { normalized ->
            // Keep case of letters for codes like "G-123456" by normalizing only digits.
            buildString { for (c in text) append(if (c in '\u0660'..'\u0669') '0' + (c - '\u0660') else if (c in '\u06F0'..'\u06F9') '0' + (c - '\u06F0') else c) }.also { normalized.length }
        }
        val links = linkRe.findAll(t).map { it.value.trimEnd { ch -> ch in TRAILING } }.filter { it.length > 4 }.distinct().toList()
        val noLinks = linkRe.replace(t, " ")
        val lower = noLinks.lowercase()
        val hasCodeWord = codeWords.any { it in lower }
        // Phone numbers first, so their pieces ("4567" in "+966 50 123 4567") are not taken for codes.
        val phoneSpans = phoneRe.findAll(noLinks).filter { m ->
            val d = m.value.count(Char::isDigit)
            d in 7..15 && (m.value.any { !it.isDigit() } || d >= 9)
        }.toList()
        var scan = noLinks
        phoneSpans.forEach { m -> scan = scan.replaceRange(m.range, " ".repeat(m.value.length)) }
        val codes = LinkedHashSet<String>()
        if (hasCodeWord) {
            alnumRe.findAll(scan).forEach { codes += it.value }
            dashedRe.findAll(scan).forEach { codes += it.value.replace(" ", "-") }
            digitsRe.findAll(scan).forEach { m ->
                val before = scan.getOrNull(m.range.first - 1)
                val after = scan.getOrNull(m.range.last + 1)
                // Skip money ("SAR 1500.00") and dates written 2024/05.
                val money = after == '.' && scan.getOrNull(m.range.last + 2)?.isDigit() == true
                if (!money && before != '/' && after != '/' && before != ':' && after != ':') codes += m.value
            }
        }
        val phones = phoneSpans.map { it.value.trim() }.distinct()
        return Extracted(codes.toList(), links, phones)
    }

    fun extract(n: NotifInfo): Extracted = extract(NotificationShare.plainText(n))
}
