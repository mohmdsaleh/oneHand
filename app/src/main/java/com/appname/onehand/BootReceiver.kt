package com.appname.onehand

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.appname.onehand.core.data.AppLog

/**
 * Android restarts enabled accessibility services by itself after boot or an update; this
 * receiver records the event for the Reliability log and warms up the process so the service
 * connects quickly.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppLog.init(context.applicationContext)
        AppLog.log("Boot", intent.action ?: "unknown")
    }
}
