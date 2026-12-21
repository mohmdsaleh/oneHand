package com.appname.onehand.core.overlay

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.appname.onehand.core.model.NotificationPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The panel's look settings, pushed in by the controller whenever settings change. */
object NotificationPrefsBridge {
    private val _prefs = MutableStateFlow(NotificationPrefs())
    val prefs: StateFlow<NotificationPrefs> = _prefs
    internal fun set(p: NotificationPrefs) {
        _prefs.value = p
        com.appname.onehand.core.actions.NotificationBridge.historyMinutes = p.historyMinutes
        com.appname.onehand.core.actions.NotificationBridge.autoRules = p.rules
        com.appname.onehand.core.actions.NotificationBridge.removeSystemNotices = p.removeSystemNotices
    }
}

/** "Remind me about this": an alarm that posts the notification's text again, once or repeatedly. */
object NotificationReminders {
    private const val CHANNEL = "reminders"
    const val ACTION = "com.appname.onehand.REMIND"
    const val ACTION_DONE = "com.appname.onehand.REMIND_DONE"
    const val ACTION_SNOOZE = "com.appname.onehand.REMIND_SNOOZE"
    private const val SNOOZE_MIN = 10

    /**
     * A reminder that has been set and not yet finished. [repeatMin] above 0 makes it come back that many minutes later
     * while the last one is still showing (not tapped or swiped away), up to [repeatsLeft] more times.
     */
    data class Pending(
        val id: Int, val due: Long, val pkg: String, val title: String, val text: String,
        val repeatMin: Int = 0, val repeatsLeft: Int = 0, val fired: Boolean = false,
    )

    private val _pending = MutableStateFlow<Map<String, Pending>>(emptyMap())

    /** Reminders still to come, by notification key, so the panel can mark those notifications and list them. */
    val pending: StateFlow<Map<String, Pending>> = _pending

    private fun prefs(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private fun enc(v: String) = java.net.URLEncoder.encode(v, "UTF-8")
    private fun dec(v: String) = java.net.URLDecoder.decode(v, "UTF-8")

    /** Reads the saved reminders (the app may have been restarted since they were set) and drops those that are over. */
    fun load(context: Context) {
        val now = System.currentTimeMillis()
        _pending.value = prefs(context).all.mapNotNull { (k, v) ->
            val p = (v as? String)?.split("|") ?: return@mapNotNull null
            if (p.size < 8) return@mapNotNull null
            runCatching {
                val e = Pending(p[0].toInt(), p[1].toLong(), dec(p[4]), dec(p[5]), dec(p[6]), p[2].toInt(), p[3].toInt(), p[7] == "1")
                if (e.due > now - 60_000L) k to e else null
            }.getOrNull()
        }.toMap()
    }

    private fun save(context: Context) {
        prefs(context).edit().clear().apply {
            _pending.value.forEach { (k, e) ->
                putString(k, listOf(e.id, e.due, e.repeatMin, e.repeatsLeft, enc(e.pkg), enc(e.title), enc(e.text), if (e.fired) "1" else "0").joinToString("|"))
            }
        }.apply()
    }

    private fun alarmIntent(context: Context, id: Int, flags: Int): PendingIntent? =
        PendingIntent.getBroadcast(context, id, Intent(context, ReminderReceiver::class.java).setAction(ACTION).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or flags)

    private fun setAlarm(context: Context, id: Int, at: Long) {
        val pi = alarmIntent(context, id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
    }

    private fun cancelAlarm(context: Context, id: Int) {
        val pi = alarmIntent(context, id, PendingIntent.FLAG_NO_CREATE) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pi)
        pi.cancel()
    }

    /** Takes back a reminder that was set for the notification [key]. */
    fun cancel(context: Context, key: String) {
        val p = _pending.value[key] ?: return
        cancelAlarm(context, p.id)
        context.getSystemService(NotificationManager::class.java).cancel(p.id)
        _pending.value = _pending.value - key
        save(context)
    }

    /** Moves a reminder later (or sooner, with a negative number) by [deltaMin] minutes. */
    fun postpone(context: Context, key: String, deltaMin: Int) {
        val p = _pending.value[key] ?: return
        val at = (p.due + deltaMin * 60_000L).coerceAtLeast(System.currentTimeMillis() + 60_000L)
        setAlarm(context, p.id, at)
        _pending.value = _pending.value + (key to p.copy(due = at))
        save(context)
    }

    /** Reminder in [minutes] minutes. */
    fun schedule(context: Context, key: String, pkg: String, title: String, text: String, minutes: Int, repeatMin: Int = 0): Boolean =
        scheduleAt(context, key, pkg, title, text, System.currentTimeMillis() + minutes * 60_000L, repeatMin)

    /**
     * Reminder at the moment [at]. With [repeatMin] above 0 it repeats while it is ignored.
     * @return false when notifications are blocked, so the reminder could not be shown later.
     */
    fun scheduleAt(context: Context, key: String, pkg: String, title: String, text: String, at: Long, repeatMin: Int = 0): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) {
            // Switched off (on Android 13+ the permission was never granted): take the user to the switch.
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return false
        }
        _pending.value[key]?.let { cancelAlarm(context, it.id) }
        val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        _pending.value = _pending.value + (key to Pending(id, at, pkg, title, text, repeatMin, if (repeatMin > 0) MAX_REPEATS else 0))
        save(context)
        setAlarm(context, id, at)
        return true
    }

    const val MAX_REPEATS = 12

    private fun action(context: Context, act: String, id: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, id * 4 + if (act == ACTION_DONE) 1 else 2,
            Intent(context, ReminderReceiver::class.java).setAction(act).putExtra("id", id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    internal fun show(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        load(context)
        val entry = _pending.value.entries.firstOrNull { it.value.id == id }
        val nm = context.getSystemService(NotificationManager::class.java)
        // A repeat only comes if the previous reminder is still on the screen; if it was tapped or swiped away, we are done.
        if (entry != null && entry.value.fired && nm.activeNotifications.none { it.id == id }) {
            _pending.value = _pending.value - entry.key
            save(context)
            return
        }
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.reminders_channel), NotificationManager.IMPORTANCE_HIGH))
        }
        val p = entry?.value
        val pkg = p?.pkg ?: intent.getStringExtra("pkg").orEmpty()
        val open = context.packageManager.getLaunchIntentForPackage(pkg)?.let {
            PendingIntent.getActivity(context, pkg.hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val title = (p?.title ?: intent.getStringExtra("title").orEmpty()).ifBlank { context.getString(R.string.reminder_title) }
        val text = p?.text ?: intent.getStringExtra("text").orEmpty()
        val n = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(android.app.Notification.Action.Builder(null, context.getString(R.string.reminder_snooze, SNOOZE_MIN), action(context, ACTION_SNOOZE, id)).build())
            .addAction(android.app.Notification.Action.Builder(null, context.getString(R.string.reminder_done), action(context, ACTION_DONE, id)).build())
            .build()
        runCatching { nm.notify(id, n) }
        if (entry != null) {
            val e = entry.value
            if (e.repeatMin > 0 && e.repeatsLeft > 0) {
                val next = System.currentTimeMillis() + e.repeatMin * 60_000L
                _pending.value = _pending.value + (entry.key to e.copy(due = next, repeatsLeft = e.repeatsLeft - 1, fired = true))
                setAlarm(context, id, next)
            } else {
                _pending.value = _pending.value - entry.key
            }
            save(context)
        }
    }

    /** "Done" and "+10 min" on the reminder notification itself. */
    internal fun handleAction(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        load(context)
        val entry = _pending.value.entries.firstOrNull { it.value.id == id }
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.cancel(id)
        cancelAlarm(context, id)
        when (intent.action) {
            ACTION_DONE -> entry?.let { _pending.value = _pending.value - it.key }
            ACTION_SNOOZE -> entry?.let {
                val e = it.value
                _pending.value = _pending.value + (it.key to e.copy(due = System.currentTimeMillis() + SNOOZE_MIN * 60_000L, fired = false))
                setAlarm(context, id, System.currentTimeMillis() + SNOOZE_MIN * 60_000L)
            }
        }
        save(context)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            NotificationReminders.ACTION -> NotificationReminders.show(context, intent)
            NotificationReminders.ACTION_DONE, NotificationReminders.ACTION_SNOOZE -> NotificationReminders.handleAction(context, intent)
        }
    }
}
