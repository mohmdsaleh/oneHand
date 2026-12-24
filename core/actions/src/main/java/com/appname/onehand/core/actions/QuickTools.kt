package com.appname.onehand.core.actions

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.appname.onehand.core.model.NotifInfo
import com.appname.onehand.core.model.NotifMessage
import android.content.ClipboardManager
import android.content.Context
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.service.notification.NotificationListenerService
import com.appname.onehand.core.model.RecentList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Clipboard history. Android only lets an app read the clipboard while it has focus, so a copy is
 * recorded when the panel opens or the app is in front. The history stays in memory and is never
 * written to disk, because clipboards often hold passwords.
 */
object ClipboardHistory {
    private val _items = MutableStateFlow<List<String>>(emptyList())
    val items: StateFlow<List<String>> = _items.asStateFlow()

    private const val PINS = "clip_pins"
    private val _pinned = MutableStateFlow<List<String>?>(null)

    /** Kept copies. Unlike the history these are saved, because the person asked for each one. */
    fun pinned(context: Context): StateFlow<List<String>?> {
        if (_pinned.value == null) {
            _pinned.value = runCatching {
                val array = org.json.JSONArray(context.getSharedPreferences(PINS, Context.MODE_PRIVATE).getString("list", "[]"))
                (0 until array.length()).map { array.getString(it) }
            }.getOrDefault(emptyList())
        }
        return _pinned.asStateFlow()
    }

    fun togglePin(context: Context, text: String) {
        val now = pinned(context).value.orEmpty()
        val next = if (text in now) now - text else (listOf(text) + now).take(30)
        _pinned.value = next
        context.getSharedPreferences(PINS, Context.MODE_PRIVATE).edit().putString("list", org.json.JSONArray(next).toString()).apply()
    }

    /** Reads the current clip (if Android allows it right now) and adds it. */
    fun capture(context: Context) {
        val text = runCatching {
            context.getSystemService(ClipboardManager::class.java)
                ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull() ?: return
        _items.value = RecentList.add(_items.value, text)
    }

    fun copy(context: Context, text: String) {
        runCatching {
            context.getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
        }
        _items.value = RecentList.add(_items.value, text)
    }

    fun remove(text: String) { _items.value = _items.value.filter { it != text } }
    fun clear() { _items.value = emptyList() }
}

/** Short notes kept on the device, newest first. */
object QuickNotes {
    private const val PREFS = "quick_notes"
    private const val KEY = "notes"
    private const val SEP = '\u0000'
    const val MAX = 50

    private val _notes = MutableStateFlow<List<String>?>(null)

    fun notes(context: Context): StateFlow<List<String>?> {
        if (_notes.value == null) {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
            _notes.value = raw.split(SEP).filter { it.isNotBlank() }
        }
        return _notes.asStateFlow()
    }

    fun add(context: Context, text: String) {
        val clean = text.trim().take(2000)
        if (clean.isEmpty()) return
        save(context, (listOf(clean) + (_notes.value ?: emptyList())).take(MAX))
    }

    fun remove(context: Context, text: String) = save(context, (_notes.value ?: emptyList()).filter { it != text })

    private fun save(context: Context, list: List<String>) {
        _notes.value = list
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, list.joinToString(SEP.toString())).apply()
    }
}

/** Notes with a title, pin and edit time. Older one-line notes from [QuickNotes] are imported once. */
/** Asks the notes window to start a fresh note, optionally filled with the last clipboard item. */
data class NoteRequest(val token: Long, val fromClipboard: Boolean)

object NoteStore {
    private val _request = MutableStateFlow<NoteRequest?>(null)
    val request: StateFlow<NoteRequest?> = _request.asStateFlow()

    fun requestNew(fromClipboard: Boolean) { _request.value = NoteRequest(System.nanoTime(), fromClipboard) }

    /** The window that handled [r] calls this, so reopening the notes later does not start another note. */
    fun consume(r: NoteRequest) { if (_request.value == r) _request.value = null }

    private const val PREFS = "notes_v2"
    private const val KEY = "notes"
    private val _notes = MutableStateFlow<List<com.appname.onehand.core.model.Note>?>(null)

    fun notes(context: Context): StateFlow<List<com.appname.onehand.core.model.Note>?> {
        if (_notes.value == null) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY, null)
            _notes.value = if (raw != null) com.appname.onehand.core.model.NotesJson.decode(raw) else {
                val now = System.currentTimeMillis()
                val old = QuickNotes.notes(context).value.orEmpty()
                val migrated = old.mapIndexed { i, t ->
                    com.appname.onehand.core.model.Note(id = java.util.UUID.randomUUID().toString(), text = t, createdAt = now - i, updatedAt = now - i)
                }
                persist(context, migrated)
                migrated
            }
        }
        return _notes.asStateFlow()
    }

    fun newNote(): com.appname.onehand.core.model.Note {
        val now = System.currentTimeMillis()
        return com.appname.onehand.core.model.Note(id = java.util.UUID.randomUUID().toString(), createdAt = now, updatedAt = now)
    }

    /** Saves [note]; a note with neither title nor text is not kept. */
    fun save(context: Context, note: com.appname.onehand.core.model.Note) {
        val current = notes(context).value.orEmpty()
        val list = if (note.title.isBlank() && note.text.isBlank()) current.filter { it.id != note.id }
        else com.appname.onehand.core.model.NoteList.upsert(current, note)
        persist(context, list)
    }

    fun delete(context: Context, id: String) = persist(context, notes(context).value.orEmpty().filter { it.id != id })

    private fun persist(context: Context, list: List<com.appname.onehand.core.model.Note>) {
        _notes.value = list
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, com.appname.onehand.core.model.NotesJson.encode(list)).apply()
    }
}

/** A countdown that vibrates and rings when it ends. It lives as long as the service process. */
object QuickTimer {
    private val main = Handler(Looper.getMainLooper())
    private val _endsAt = MutableStateFlow<Long?>(null)

    /** SystemClock.elapsedRealtime() when the timer ends, or null when none runs. */
    val endsAt: StateFlow<Long?> = _endsAt.asStateFlow()
    private var finish: Runnable? = null

    fun start(context: Context, durationMs: Long) {
        cancel()
        val app = context.applicationContext
        _endsAt.value = SystemClock.elapsedRealtime() + durationMs
        val r = Runnable { _endsAt.value = null; finish = null; ring(app) }
        finish = r
        main.postDelayed(r, durationMs)
    }

    fun cancel() {
        finish?.let { main.removeCallbacks(it) }
        finish = null
        _endsAt.value = null
    }

    private fun ring(context: Context) {
        runCatching {
            context.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 600), -1))
        }
        runCatching {
            RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        }
        android.widget.Toast.makeText(context, context.getString(R.string.timer_done), android.widget.Toast.LENGTH_LONG).show()
    }
}

/** One button under a notification ("Reply", "Mark as read" …). [remoteInputs] is set for typed replies. */
class NotifAction(
    val title: String,
    val intent: PendingIntent?,
    val remoteInputs: Array<RemoteInput>?,
) {
    val isReply: Boolean get() = !remoteInputs.isNullOrEmpty() && remoteInputs.any { it.allowFreeFormInput }
}

class NotifEntry(
    val info: NotifInfo,
    val contentIntent: PendingIntent?,
    val actions: List<NotifAction>,
    /** Large icon: the sender's picture for conversations, an attached image for others. */
    val avatar: ImageBitmap?,
    val accent: Int,
)

/** Active notifications with everything the panel shows, fed by [MediaNotificationListener]; needs notification access. */
object NotificationBridge {
    private val _items = MutableStateFlow<List<NotifEntry>>(emptyList())
    val items: StateFlow<List<NotifEntry>> = _items.asStateFlow()
    private var listener: NotificationListenerService? = null

    internal fun attach(service: NotificationListenerService) { listener = service; refresh() }
    internal fun detach() { listener = null; _items.value = emptyList() }

    /** A notification that went away, kept for a while so it can be read again. */
    class Removed(val entry: NotifEntry, val removedAt: Long)

    private val _history = MutableStateFlow<List<Removed>>(emptyList())
    val history: StateFlow<List<Removed>> = _history.asStateFlow()

    /** Minutes to keep removed notifications; 0 keeps none. Set from the settings. */
    @Volatile var historyMinutes: Int = 0
        set(v) { field = v; if (v <= 0) _history.value = emptyList() else pruneHistory() }

    fun clearHistory() { _history.value = emptyList() }
    fun removeFromHistory(key: String) { _history.value = _history.value.filter { it.entry.info.key != key } }

    private fun pruneHistory() {
        val limit = System.currentTimeMillis() - historyMinutes * 60_000L
        val kept = _history.value.filter { it.removedAt >= limit }
        if (kept.size != _history.value.size) _history.value = kept
    }

    /** Rules that act on arrival (copy the code, remove); pushed in from the settings. */
    @Volatile var autoRules: List<com.appname.onehand.core.model.NotificationRule> = emptyList()
    private val handled = HashSet<String>()
    @Volatile var removeSystemNotices: Boolean = false

    private fun runAutoRules(l: NotificationListenerService) {
        val rules = autoRules.filter { it.action == com.appname.onehand.core.model.RuleAction.AUTO_COPY_CODE || it.action == com.appname.onehand.core.model.RuleAction.AUTO_REMOVE }
        val current = _items.value.map { it.info.key }.toSet()
        handled.retainAll(current)
        if (rules.isEmpty()) { handled.addAll(current); return }
        for (e in _items.value) {
            if (!handled.add(e.info.key)) continue
            val acts = com.appname.onehand.core.model.NotificationRules.autoActions(rules, e.info)
            if (com.appname.onehand.core.model.RuleAction.AUTO_COPY_CODE in acts) {
                com.appname.onehand.core.model.NotificationExtract.extract(e.info).codes.firstOrNull()?.let { code ->
                    runCatching {
                        val cm = l.getSystemService(android.content.ClipboardManager::class.java)
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("code", code))
                    }
                }
            }
            if (com.appname.onehand.core.model.RuleAction.AUTO_REMOVE in acts && e.info.clearable) runCatching { l.cancelNotification(e.info.key) }
        }
    }

    internal fun refresh() {
        val l = listener ?: return
        val before = _items.value
        refreshItems(l)
        runAutoRules(l)
        if (removeSystemNotices) _items.value.filter { it.info.pkg == "android" }.forEach { runCatching { l.cancelNotification(it.info.key) } }
        if (historyMinutes > 0) {
            val now = _items.value.map { it.info.key }.toSet()
            val gone = before.filter { it.info.key !in now && !it.info.ongoing }.map { Removed(it, System.currentTimeMillis()) }
            if (gone.isNotEmpty()) _history.value = (gone + _history.value).take(200)
            pruneHistory()
        }
    }

    /** Notifications the system would not let go of, hidden from the panel instead. */
    private val hidden = HashSet<String>()

    private fun refreshItems(l: NotificationListenerService) {
        _items.value = runCatching {
            l.activeNotifications.orEmpty().also { act -> hidden.retainAll(act.map { it.key }.toSet()) }.filter { it.key !in hidden }
                .filter { it.packageName != l.packageName && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
                .sortedByDescending { it.postTime }
                .take(60)
                .mapNotNull { sbn -> runCatching { build(l, sbn) }.getOrNull() }
                .let { list ->
                    // Separate notifications from the same sender count together.
                    val same = list.filter { it.info.isConversation && it.info.title.isNotBlank() }
                        .groupingBy { it.info.pkg + "|" + it.info.title }.eachCount()
                    list.map { e ->
                        val c = same[e.info.pkg + "|" + e.info.title] ?: 1
                        if (c > 1 && e.info.isConversation) NotifEntry(e.info.copy(sameSender = c), e.contentIntent, e.actions, e.avatar, e.accent) else e
                    }
                }
        }.getOrDefault(emptyList())
    }

    @Suppress("DEPRECATION")
    private fun build(l: NotificationListenerService, sbn: StatusBarNotification): NotifEntry {
        val n = sbn.notification
        val x = n.extras
        fun str(key: String) = x.getCharSequence(key)?.toString().orEmpty()
        val appName = runCatching { l.packageManager.getApplicationLabel(l.packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }
            .getOrDefault(sbn.packageName)

        val messages = runCatching {
            val raw = x.getParcelableArray(Notification.EXTRA_MESSAGES)
            if (raw == null) emptyList() else Notification.MessagingStyle.Message.getMessagesFromBundleArray(raw).map { m ->
                val sender = runCatching { m.senderPerson?.name?.toString() }.getOrNull() ?: m.sender?.toString().orEmpty()
                NotifMessage(sender, m.text?.toString().orEmpty(), m.timestamp)
            }.filter { it.text.isNotBlank() }
        }.getOrDefault(emptyList())

        val template = x.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        val conversation = messages.isNotEmpty() || template.endsWith("MessagingStyle") || n.category == Notification.CATEGORY_MESSAGE
        val title = str(Notification.EXTRA_CONVERSATION_TITLE).ifBlank { str(Notification.EXTRA_TITLE) }
        val lines = runCatching { x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() } }.getOrNull().orEmpty()

        val info = NotifInfo(
            key = sbn.key, pkg = sbn.packageName, appName = appName,
            title = title, text = str(Notification.EXTRA_TEXT), bigText = str(Notification.EXTRA_BIG_TEXT),
            subText = str(Notification.EXTRA_SUB_TEXT), lines = lines, messages = messages,
            isConversation = conversation, isGroupChat = x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION),
            timeMs = if (n.`when` > 0) n.`when` else sbn.postTime,
            ongoing = sbn.isOngoing, clearable = sbn.isClearable, channelId = n.channelId.orEmpty(), number = n.number,
        )
        val actions = n.actions.orEmpty().map { NotifAction(it.title?.toString().orEmpty(), it.actionIntent, it.remoteInputs) }
            .filter { it.title.isNotBlank() }
        val avatar = runCatching {
            n.getLargeIcon()?.loadDrawable(l)?.toBitmap(96, 96)?.asImageBitmap()
        }.getOrNull()
        return NotifEntry(info, n.contentIntent, actions, avatar, n.color)
    }

    /** Sends [text] through the reply field of [action]. @return false when the app refused or the action is gone. */
    fun reply(context: Context, key: String, actionIndex: Int, text: String): Boolean {
        val entry = _items.value.firstOrNull { it.info.key == key } ?: return false
        val action = entry.actions.getOrNull(actionIndex) ?: return false
        val inputs = action.remoteInputs ?: return false
        val pending = action.intent ?: return false
        if (text.isBlank()) return false
        return runCatching {
            val intent = android.content.Intent().addFlags(android.content.Intent.FLAG_RECEIVER_FOREGROUND)
            val results = android.os.Bundle()
            inputs.forEach { results.putCharSequence(it.resultKey, text) }
            RemoteInput.addResultsToIntent(inputs, intent, results)
            pending.send(context, 0, intent)
            true
        }.getOrDefault(false)
    }

    /** Presses the button called [title] on every entry that has one; typed-reply buttons are skipped. @return how many ran. */
    fun runAction(context: Context, keys: Collection<String>, title: String): Int {
        var n = 0
        val wanted = title.trim().lowercase()
        _items.value.filter { it.info.key in keys }.forEach { e ->
            val a = e.actions.firstOrNull { !it.isReply && it.title.trim().lowercase() == wanted } ?: return@forEach
            val ok = runCatching {
                val opts = if (android.os.Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                    ).toBundle()
                } else null
                a.intent?.send(context, 0, null, null, null, null, opts)
            }.isSuccess
            if (ok) n++
        }
        return n
    }

    fun dismissKeys(keys: Collection<String>) {
        val all = _items.value.filter { it.info.key in keys }
        val k = all.filter { it.info.clearable }.map { it.info.key }
        runCatching { if (k.isNotEmpty()) listener?.cancelNotifications(k.toTypedArray()) }
        hideStubborn(all.filter { !it.info.clearable }.map { it.info.key })
    }

    /** Ongoing notices the system keeps: try to cancel them, and hide what stays so "clear all" leaves the panel empty. */
    private fun hideStubborn(keys: List<String>) {
        if (keys.isEmpty()) return
        keys.forEach { k -> runCatching { listener?.cancelNotification(k) } }
        hidden.addAll(keys)
        refresh()
    }

    fun dismiss(key: String) { runCatching { listener?.cancelNotification(key) } }

    enum class RemoveResult { REMOVED, SILENCED, HIDDEN }

    /** Set by the overlay: switches a notification channel off through Shizuku; returns how many channels changed, negative on failure. */
    @Volatile var channelSilencer: (suspend (pkg: String, channelId: String?) -> Int)? = null

    private fun stillThere(key: String): Boolean = runCatching { listener?.activeNotifications.orEmpty().any { it.key == key } }.getOrDefault(false)

    /**
     * Removes a notification the normal way, and when the system refuses (ongoing notices such as a file manager's
     * or "displaying over other apps"): switches its channel off with Shizuku, and if that is not possible hides it
     * from the panel and opens the app's notification settings so it can be turned off there.
     */
    suspend fun forceRemove(context: android.content.Context, info: com.appname.onehand.core.model.NotifInfo): RemoveResult {
        val l = listener
        runCatching { l?.cancelNotification(info.key) }
        kotlinx.coroutines.delay(350)
        if (!stillThere(info.key)) return RemoveResult.REMOVED
        val n = channelSilencer?.invoke(info.pkg, info.channelId.ifBlank { null }) ?: -1
        if (n > 0) {
            kotlinx.coroutines.delay(500)
            runCatching { l?.cancelNotification(info.key) }
            kotlinx.coroutines.delay(200)
            if (!stillThere(info.key)) return RemoveResult.SILENCED
        }
        hidden.add(info.key)
        refresh()
        runCatching {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, info.pkg)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        return RemoveResult.HIDDEN
    }
    fun dismissApp(pkg: String) {
        val mine = _items.value.filter { it.info.pkg == pkg }
        val keys = mine.filter { it.info.clearable }.map { it.info.key }
        runCatching { if (keys.isNotEmpty()) listener?.cancelNotifications(keys.toTypedArray()) }
        hideStubborn(mine.filter { !it.info.clearable }.map { it.info.key })
    }
    fun clearAll() { runCatching { listener?.cancelAllNotifications() } }
    val connected: Boolean get() = listener != null
}
