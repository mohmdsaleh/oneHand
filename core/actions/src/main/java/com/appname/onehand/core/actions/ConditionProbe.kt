package com.appname.onehand.core.actions

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.appname.onehand.core.model.ConditionEnv
import java.util.Calendar

/** Reads the device state that conditions look at. Every read is guarded: a failure counts as "no". */
object ConditionProbe {
    fun read(context: Context, host: ActionHost?): ConditionEnv {
        val cal = Calendar.getInstance()
        return ConditionEnv(
            minutesOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE),
            charging = charging(context),
            wifi = wifi(context),
            landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
            headphones = headphones(context),
            foregroundPackage = host?.activePackage() ?: host?.foregroundPackage,
        )
    }

    private fun charging(context: Context): Boolean = runCatching {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }.getOrDefault(false)

    private fun wifi(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrDefault(false)

    private fun headphones(context: Context): Boolean = runCatching {
        val am = context.getSystemService(AudioManager::class.java)
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            when (it.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_USB_HEADSET -> true
                else -> false
            }
        }
    }.getOrDefault(false)
}
