package com.appname.onehand.core.actions

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import com.appname.onehand.core.model.AppPairSpec
import com.appname.onehand.core.model.AppTarget
import com.appname.onehand.core.model.AppWindowSpec
import kotlinx.coroutines.delay

/** Opening an app in a free window, or two apps side by side. */
object AppLaunchers {
    /** Android's number for a free-floating window. */
    private const val FREEFORM = 5

    /** Whether the phone says it can show free windows. Some makers allow them without saying so. */
    fun freeformSupported(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT) ||
            runCatching { Settings.Global.getInt(context.contentResolver, "enable_freeform_support", 0) == 1 }.getOrDefault(false)

    /** Turns on the two developer settings free windows need; takes effect after a restart. */
    suspend fun allowFreeform(shell: ShizukuShell): Boolean =
        shell.exec("settings put global enable_freeform_support 1").ok &&
            shell.exec("settings put global force_resizable_activities 1").ok

    private fun intentFor(apps: InstalledApps, target: AppTarget): Intent? =
        apps.launchIntent(target.packageName, target.activity)

    fun openWindow(context: Context, apps: InstalledApps, spec: AppWindowSpec): Boolean {
        val intent = intentFor(apps, spec.app) ?: return false
        // A separate task, so an already running full-screen one is not simply brought forward.
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        val (width, height) = screenSize(context)
        val (l, t, r, b) = spec.bounds(width, height)
        val options = ActivityOptions.makeBasic()
        options.setLaunchBounds(Rect(l, t, r, b))
        val bundle = options.toBundle()
        bundle?.putInt("android.activity.windowingMode", FREEFORM)
        return runCatching { context.startActivity(intent, bundle); true }.getOrDefault(false)
    }

    private fun screenSize(context: Context): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val m = context.resources.displayMetrics
        return m.widthPixels to m.heightPixels
    }

    enum class PairResult { OK, MISSING_APP, NO_SPLIT }

    /** Opens an app in the other half, splitting the screen first. */
    suspend fun openBeside(context: Context, apps: InstalledApps, host: ActionHost, target: AppTarget): PairResult {
        val intent = intentFor(apps, target) ?: return PairResult.MISSING_APP
        if (!host.isSplitScreen()) {
            if (!host.performGlobal(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)) return PairResult.NO_SPLIT
            delay(900)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        if (runCatching { context.startActivity(intent) }.isFailure) return PairResult.MISSING_APP
        delay(1500)
        return if (host.isSplitScreen()) PairResult.OK else PairResult.NO_SPLIT
    }

    /** Opens the first app, turns on split screen, then opens the second beside it. */
    suspend fun openPair(context: Context, apps: InstalledApps, host: ActionHost, spec: AppPairSpec): PairResult {
        val first = intentFor(apps, spec.first) ?: return PairResult.MISSING_APP
        val second = intentFor(apps, spec.second) ?: return PairResult.MISSING_APP
        val alreadySplit = host.isSplitScreen()
        first.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (runCatching { context.startActivity(first) }.isFailure) return PairResult.MISSING_APP
        var waited = 0
        while (host.activePackage() != spec.first.packageName && waited < 2500) {
            delay(100)
            waited += 100
        }
        delay(500)
        // Asking again while already split would leave split screen.
        if (!alreadySplit) {
            if (!host.performGlobal(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)) return PairResult.NO_SPLIT
            delay(900)
        }
        second.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        if (runCatching { context.startActivity(second) }.isFailure) return PairResult.MISSING_APP
        delay(1500)
        return if (host.isSplitScreen()) PairResult.OK else PairResult.NO_SPLIT
    }
}
