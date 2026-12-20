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

/** "Remind me about this in N minutes": an alarm that posts the notification's text again. */
object NotificationReminders {
    private const val CHANNEL = "reminders"
    const val ACTION = "com.appname.onehand.REMIND"

    /** @return false when notifications are blocked, so the reminder could not be shown later. */
    fun schedule(context: Context, pkg: String, title: String, text: String, minutes: Int): Boolean {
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
        val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        // Explicit: the receiver has no intent filter, so a plain action broadcast would never reach it.
        val intent = Intent(context, ReminderReceiver::class.java).setAction(ACTION)
            .putExtra("pkg", pkg).putExtra("title", title).putExtra("text", text).putExtra("id", id)
        val pi = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val at = System.currentTimeMillis() + minutes * 60_000L
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
        return true
    }

    internal fun show(context: Context, intent: Intent) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.reminders_channel), NotificationManager.IMPORTANCE_HIGH))
        }
        val pkg = intent.getStringExtra("pkg").orEmpty()
        val open = context.packageManager.getLaunchIntentForPackage(pkg)?.let {
            PendingIntent.getActivity(context, pkg.hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val title = intent.getStringExtra("title").orEmpty().ifBlank { context.getString(R.string.reminder_title) }
        val text = intent.getStringExtra("text").orEmpty()
        val n = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(intent.getIntExtra("id", 0), n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == NotificationReminders.ACTION) NotificationReminders.show(context, intent)
    }
}
