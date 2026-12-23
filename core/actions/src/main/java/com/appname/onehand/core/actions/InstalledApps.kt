package com.appname.onehand.core.actions

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class AppEntry(val label: String, val packageName: String, val activity: String)

/** Installed launchable apps, shortcut providers and their icons. */
@Singleton
class InstalledApps @Inject constructor(@ApplicationContext private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val icons = LruCache<String, ImageBitmap>(160)

    @Volatile
    private var cache: List<AppEntry>? = null

    suspend fun launchable(refresh: Boolean = false): List<AppEntry> = withContext(Dispatchers.IO) {
        cache?.takeIf { !refresh }?.let { return@withContext it }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(intent, 0)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name) }
            .distinctBy { it.packageName + "/" + it.activity }
            .sortedBy { it.label.lowercase() }
        cache = list
        list
    }

    suspend fun shortcutProviders(): List<AppEntry> = withContext(Dispatchers.IO) {
        pm.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0)
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name) }
            .sortedBy { it.label.lowercase() }
    }

    fun label(packageName: String): String? = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrNull()

    fun icon(packageName: String, sizePx: Int = 96): ImageBitmap? {
        icons.get(packageName)?.let { return it }
        return runCatching {
            pm.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap()
        }.getOrNull()?.also { icons.put(packageName, it) }
    }

    /** Both icons in one picture, one up and to the start, one down and to the end. */
    fun pairIcon(first: String, second: String, sizePx: Int = 96): ImageBitmap? {
        val key = "$first+$second"
        icons.get(key)?.let { return it }
        return runCatching {
            val part = sizePx * 62 / 100
            val out = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            canvas.drawBitmap(pm.getApplicationIcon(first).toBitmap(part, part), 0f, 0f, null)
            val at = (sizePx - part).toFloat()
            canvas.drawBitmap(pm.getApplicationIcon(second).toBitmap(part, part), at, at, null)
            out.asImageBitmap()
        }.getOrNull()?.also { icons.put(key, it) }
    }

    /** True when the app declares itself a game (category or legacy flag). */
    @Suppress("DEPRECATION")
    fun isGame(packageName: String): Boolean = runCatching {
        val info = pm.getApplicationInfo(packageName, 0)
        info.category == ApplicationInfo.CATEGORY_GAME || (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    }.getOrDefault(false)

    fun launchIntent(packageName: String, activity: String?): Intent? {
        val explicit = activity?.let {
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(packageName, it)
        }
        return (explicit ?: pm.getLaunchIntentForPackage(packageName))
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    }
}
