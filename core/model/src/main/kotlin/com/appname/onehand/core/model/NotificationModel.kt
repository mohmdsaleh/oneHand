package com.appname.onehand.core.model

/** One message of a conversation notification (WhatsApp, Snapchat, Telegram, SMS …). */
data class NotifMessage(val sender: String, val text: String, val timeMs: Long)

/**
 * What the panel needs to know about a notification, without anything Android specific so the
 * grouping and text rules can be unit-tested.
 */
data class NotifInfo(
    val key: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val text: String,
    val bigText: String = "",
    val subText: String = "",
    val lines: List<String> = emptyList(),
    val messages: List<NotifMessage> = emptyList(),
    val isConversation: Boolean = false,
    val isGroupChat: Boolean = false,
    val timeMs: Long = 0L,
    val ongoing: Boolean = false,
    val clearable: Boolean = true,
)

/** An app's notifications, newest first, for one section of the panel. */
data class NotifGroup(val pkg: String, val appName: String, val items: List<NotifInfo>) {
    val latest: Long get() = items.maxOfOrNull { it.timeMs } ?: 0L
}

object NotificationText {
    /** What to show collapsed: the last message of a conversation, else the plain text. */
    fun collapsed(n: NotifInfo): String = when {
        n.messages.isNotEmpty() -> n.messages.last().let { m -> if (n.isGroupChat && m.sender.isNotBlank()) "${m.sender}: ${m.text}" else m.text }
        n.text.isNotBlank() -> n.text
        else -> n.bigText.lineSequence().firstOrNull().orEmpty()
    }

    /**
     * Everything the notification says, for the expanded view. Conversations are shown as separate
     * messages by the panel, so this is for the other kinds: the big text, an inbox list, or the plain text.
     */
    fun expanded(n: NotifInfo): String = when {
        n.bigText.isNotBlank() -> n.bigText
        n.lines.isNotEmpty() -> n.lines.joinToString("\n")
        else -> n.text
    }

    /** Whether expanding would show more than the collapsed view does. */
    fun canExpand(n: NotifInfo): Boolean = when {
        n.messages.size > 1 -> true
        n.messages.size == 1 -> n.messages.single().text.length > 90
        else -> expanded(n).let { it.length > collapsed(n).length || it.contains('\n') }
    }

    /** The conversation as it is shown, oldest first, capped so a chatty group doesn't fill the panel. */
    fun conversation(n: NotifInfo, max: Int = 8): List<NotifMessage> = n.messages.takeLast(max)
}

object NotificationGrouping {
    /**
     * Groups by app, apps with the newest notification first, and inside an app conversations and
     * messages before ongoing ones, newest first. Ongoing notifications (music, VPN …) go last when
     * [hideOngoing] is false and disappear when it is true.
     */
    fun byApp(list: List<NotifInfo>, hideOngoing: Boolean = false): List<NotifGroup> {
        val kept = if (hideOngoing) list.filter { !it.ongoing } else list
        return kept.groupBy { it.pkg }.map { (pkg, items) ->
            NotifGroup(pkg, items.first().appName, items.sortedWith(compareBy<NotifInfo> { it.ongoing }.thenByDescending { it.timeMs }))
        }.sortedWith(compareBy<NotifGroup> { g -> g.items.all { it.ongoing } }.thenByDescending { it.latest })
    }
}
