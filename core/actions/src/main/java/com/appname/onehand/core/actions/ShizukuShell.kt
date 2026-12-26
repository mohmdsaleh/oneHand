package com.appname.onehand.core.actions

import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import com.appname.onehand.core.data.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

data class ShellResult(val code: Int, val out: String, val err: String) {
    val ok: Boolean get() = code == 0
}

/** Optional privileged tier. Runs shell commands as the shell user through Shizuku. */
@Singleton
class ShizukuShell @Inject constructor() {
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private val binderReceived = Shizuku.OnBinderReceivedListener { notifyListeners() }
    private val binderDead = Shizuku.OnBinderDeadListener { notifyListeners() }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { _, _ -> notifyListeners() }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceived)
            Shizuku.addBinderDeadListener(binderDead)
            Shizuku.addRequestPermissionResultListener(permissionResult)
        }
    }

    fun addStateListener(listener: () -> Unit) {
        listeners += listener
    }

    private fun notifyListeners() = listeners.forEach { runCatching { it() } }

    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)

    fun isGranted(): Boolean = isRunning() &&
        runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    fun requestPermission(): Boolean {
        if (!isRunning()) return false
        if (isGranted()) return true
        return runCatching {
            if (Shizuku.shouldShowRequestPermissionRationale()) return false
            Shizuku.requestPermission(REQUEST_CODE)
            true
        }.getOrDefault(false)
    }

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (!isGranted()) return@withContext ShellResult(-1, "", "Shizuku is not available")
        runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val out = process.inputStream.bufferedReader().use { it.readText() }
            val err = process.errorStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            ShellResult(code, out.trim(), err.trim())
        }.getOrElse {
            AppLog.log("Shizuku", "Command failed: ${it.message}")
            ShellResult(-1, "", it.message.orEmpty())
        }
    }

    private fun activityTaskManager(): Any {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) HiddenApiBypass.addHiddenApiExemptions("")
        val serviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "activity_task" else "activity"
        val stubName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "android.app.IActivityTaskManager\$Stub" else "android.app.IActivityManager\$Stub"
        val binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService(serviceName))
        return Class.forName(stubName).getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    @Volatile
    private var inputManager: Any? = null

    private fun inputManager(): Any {
        inputManager?.let { return it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) HiddenApiBypass.addHiddenApiExemptions("")
        val binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("input"))
        val service = Class.forName("android.hardware.input.IInputManager\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        inputManager = service
        return service
    }

    /**
     * Injects an input event as the shell user (which holds INJECT_EVENTS). This is how the virtual
     * mouse sends real mouse events, which an accessibility gesture cannot do.
     */
    fun injectInputEvent(event: android.view.InputEvent): Boolean = runCatching {
        val im = inputManager()
        val result = try {
            im.javaClass.getMethod("injectInputEvent", android.view.InputEvent::class.java, Int::class.javaPrimitiveType)
                .invoke(im, event, INJECT_ASYNC)
        } catch (_: NoSuchMethodException) {
            im.javaClass.getMethod(
                "injectInputEventToTarget", android.view.InputEvent::class.java,
                Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            ).invoke(im, event, INJECT_ASYNC, -1)
        }
        result as? Boolean ?: true
    }.getOrElse {
        inputManager = null
        AppLog.log("Shizuku", "inject failed: ${it.message}")
        false
    }

    /** The picture the system keeps of a task, the one Recents shows. The shell user may read it. */
    suspend fun taskSnapshot(taskId: Int): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !isGranted()) return@withContext null
        runCatching {
            val service = activityTaskManager()
            // The arguments differ between Android versions; the first yes/no one asks for the small picture.
            val method = service.javaClass.methods.filter { it.name == "getTaskSnapshot" }.minByOrNull { it.parameterTypes.size } ?: return@runCatching null
            fun ask(small: Boolean): Any? {
                var flags = 0
                val args = method.parameterTypes.map { type ->
                    if (type == Int::class.javaPrimitiveType) taskId else if (flags++ == 0) small else false
                }
                return method.invoke(service, *args.toTypedArray())
            }
            val shot = ask(true) ?: ask(false) ?: return@runCatching null
            val buffer = shot.javaClass.getMethod("getHardwareBuffer").invoke(shot) as? android.hardware.HardwareBuffer ?: return@runCatching null
            val space = shot.javaClass.getMethod("getColorSpace").invoke(shot) as? android.graphics.ColorSpace
            android.graphics.Bitmap.wrapHardwareBuffer(buffer, space).also { buffer.close() }
        }.getOrElse {
            AppLog.log("Shizuku", "getTaskSnapshot($taskId) failed: ${it.message}")
            null
        }
    }

    /** Removes a task from Recents and finishes it (what swiping its card away does). */
    suspend fun removeTask(taskId: Int): Boolean = withContext(Dispatchers.IO) {
        if (!isGranted()) return@withContext false
        runCatching {
            val service = activityTaskManager()
            service.javaClass.getMethod("removeTask", Int::class.javaPrimitiveType).invoke(service, taskId) as? Boolean ?: true
        }.getOrElse {
            AppLog.log("Shizuku", "removeTask($taskId) failed: ${it.message}")
            false
        }
    }

    /**
     * Calls IActivityTaskManager.removeAllVisibleRecentTasks() through Shizuku's binder,
     * which is exactly what "Clear all" in Recents does.
     */
    suspend fun removeAllRecentTasks(): Boolean = withContext(Dispatchers.IO) {
        if (!isGranted()) return@withContext false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) HiddenApiBypass.addHiddenApiExemptions("")
            val serviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "activity_task" else "activity"
            val stubName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "android.app.IActivityTaskManager\$Stub"
            } else {
                "android.app.IActivityManager\$Stub"
            }
            val binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService(serviceName))
            val service = Class.forName(stubName).getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            service!!.javaClass.getMethod("removeAllVisibleRecentTasks").invoke(service)
            true
        }.getOrElse {
            AppLog.log("Shizuku", "Clear recents failed: ${it.message}")
            false
        }
    }

    /**
     * Sets the importance of every notification channel of [pkg] (default: the Android system itself, which posts
     * "... is displaying over other apps"). IMPORTANCE_NONE (0) hides them; 2 puts them back to quiet.
     * Needs a privileged caller: it works when Shizuku runs with root and may be refused when it runs through ADB.
     * @return how many channels were changed, or a negative number when nothing could be done.
     */
    suspend fun setChannelImportance(importance: Int, pkg: String = "android", uid: Int = 1000, channelId: String? = null): Int = withContext(Dispatchers.IO) {
        if (!isGranted()) return@withContext -1
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) HiddenApiBypass.addHiddenApiExemptions("")
            val binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("notification"))
            val nm = Class.forName("android.app.INotificationManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
            val get = nm.javaClass.methods.first { it.name == "getNotificationChannelsForPackage" }
            val args = get.parameterTypes.map { t -> when (t) { String::class.java -> pkg; Int::class.javaPrimitiveType -> uid; Boolean::class.javaPrimitiveType -> true; else -> null } }
            val slice = get.invoke(nm, *args.toTypedArray())!!
            @Suppress("UNCHECKED_CAST")
            val channels = slice.javaClass.getMethod("getList").invoke(slice) as List<android.app.NotificationChannel>
            val update = nm.javaClass.methods.first { it.name == "updateNotificationChannelForPackage" }
            var n = 0
            for (ch in channels) {
                if (ch.importance == importance || (channelId != null && ch.id != channelId)) continue
                ch.importance = importance
                update.invoke(nm, pkg, uid, ch)
                n++
            }
            AppLog.log("Shizuku", "Channels of $pkg set to importance $importance: $n of ${channels.size}")
            n
        }.getOrElse {
            AppLog.log("Shizuku", "Channel change failed: ${it.cause?.message ?: it.message}")
            -2
        }
    }

    /**
     * Android 15+ replaces the text of "sensitive" notifications (codes, SMS) with "Sensitive notification content hidden"
     * for notification listeners. This lets our app see them again. Needs Shizuku.
     * @return true when the setting was applied.
     */
    suspend fun allowSensitiveNotifications(pkg: String): Boolean {
        if (!isGranted()) return false
        val a = exec("appops set --uid $pkg RECEIVE_SENSITIVE_NOTIFICATIONS allow").ok
        val b = exec("appops set $pkg RECEIVE_SENSITIVE_NOTIFICATIONS allow").ok
        return a || b
    }

    companion object {
        const val REQUEST_CODE = 4242
        private const val INJECT_ASYNC = 0
    }
}
