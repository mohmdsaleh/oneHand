package com.appname.onehand.core.actions

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.appname.onehand.core.data.ServiceStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** A permission or capability an action needs before it can run. */
enum class Requirement(@StringRes val badgeRes: Int) {
    ACCESSIBILITY(R.string.req_accessibility),
    WRITE_SETTINGS(R.string.req_write_settings),
    NOTIFICATION_ACCESS(R.string.req_notification_access),
    DND_ACCESS(R.string.req_dnd_access),
    SHIZUKU(R.string.req_shizuku),
    ADVANCED(R.string.req_advanced),
    USAGE_ACCESS(R.string.req_usage_access),
}

object ComponentNames {
    const val ACCESSIBILITY_SERVICE = "com.appname.onehand.core.overlay.EdgeAccessibilityService"
    const val NOTIFICATION_LISTENER = "com.appname.onehand.core.actions.MediaNotificationListener"
}

@Singleton
class PermissionChecker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shell: ShizukuShell,
) {
    data class State(
        val accessibility: Boolean = false,
        val writeSettings: Boolean = false,
        val batteryUnrestricted: Boolean = false,
        val notificationAccess: Boolean = false,
        val dndAccess: Boolean = false,
        val shizukuRunning: Boolean = false,
        val shizukuGranted: Boolean = false,
        val secureSettings: Boolean = false,
        val usageAccess: Boolean = false,
    ) {
        fun satisfied(r: Requirement): Boolean = when (r) {
            Requirement.ACCESSIBILITY -> accessibility
            Requirement.WRITE_SETTINGS -> writeSettings
            Requirement.NOTIFICATION_ACCESS -> notificationAccess
            Requirement.DND_ACCESS -> dndAccess
            Requirement.SHIZUKU -> shizukuGranted
            Requirement.ADVANCED -> secureSettings || shizukuGranted
            Requirement.USAGE_ACCESS -> usageAccess || shizukuGranted
        }

        fun missing(reqs: List<Requirement>): List<Requirement> = reqs.filterNot { satisfied(it) }
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        shell.addStateListener { refresh() }
        refresh()
    }

    fun refresh(): State {
        val s = State(
            accessibility = isAccessibilityEnabled(),
            writeSettings = Settings.System.canWrite(context),
            batteryUnrestricted = context.getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) == true,
            notificationAccess = NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName),
            dndAccess = context.getSystemService(NotificationManager::class.java)
                ?.isNotificationPolicyAccessGranted == true,
            shizukuRunning = shell.isRunning(),
            shizukuGranted = shell.isGranted(),
            secureSettings = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) ==
                PackageManager.PERMISSION_GRANTED,
            usageAccess = hasUsageAccess(),
        )
        _state.value = s
        return s
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(): Boolean = runCatching {
        val ops = context.getSystemService(android.app.AppOpsManager::class.java)
        val mode = ops.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
        mode == android.app.AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun isAccessibilityEnabled(): Boolean {
        if (ServiceStatus.state.value.running) return true
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val me = ComponentName(context.packageName, ComponentNames.ACCESSIBILITY_SERVICE)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** Intent that lets the user grant [r], or null when it is granted another way (Shizuku/adb). */
    fun intentFor(r: Requirement): Intent? = when (r) {
        Requirement.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        Requirement.WRITE_SETTINGS -> Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )

        Requirement.NOTIFICATION_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        Requirement.DND_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        Requirement.USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
        Requirement.SHIZUKU, Requirement.ADVANCED -> null
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    @android.annotation.SuppressLint("BatteryLife")
    fun batteryIntent(): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Starts the grant flow for [r]. Returns false when manual steps are needed (adb). */
    fun request(r: Requirement): Boolean {
        if (r == Requirement.SHIZUKU || (r == Requirement.ADVANCED && shell.isRunning())) {
            return shell.requestPermission()
        }
        val intent = intentFor(r) ?: return false
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }

    companion object {
        fun adbSecureCommand(packageName: String) =
            "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
    }
}
