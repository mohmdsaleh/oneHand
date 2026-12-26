package com.appname.onehand.core.actions

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import com.appname.onehand.core.data.AppLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** One card of the system Recents screen. [visible] is true for the app that is on screen. */
data class RecentTask(val packageName: String, val taskId: Int?, val visible: Boolean = false)

/**
 * The apps in Recents, newest first.
 *
 * With Shizuku the list is read from the system's own task list (`dumpsys activity recents`), so it has
 * exactly the order and content of the Recents screen, every task id is known, and the app that is on
 * screen is known from the system and not guessed. Without Shizuku it falls back to the usage log
 * (needs Usage access), which is only an approximation.
 *
 * Design rules that keep it correct:
 *  - There is one snapshot of the system's list, and it is never filtered when stored. Every reader
 *    filters it when it reads ([view]), so one reader's "leave out this app" can't leak into another's.
 *  - Reloads run one at a time ([reload] is serialized), so a slow old reload can't overwrite a newer one.
 *  - Anything that needs the truth right now (Previous app, opening the pie) reloads first. Changes of
 *    the foreground app trigger a debounced reload so the snapshot is also fresh in between.
 */
@Singleton
class RecentApps @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apps: InstalledApps,
    private val shell: ShizukuShell,
    private val permissions: PermissionChecker,
) {
    private class Snapshot(
        val tasks: List<RecentTask> = emptyList(),
        val launchable: Map<String, AppEntry> = emptyMap(),
    ) {
        /** The app on screen according to the system, when known. */
        val topVisible: String? get() = tasks.firstOrNull { it.visible }?.packageName
    }

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scheduled: Job? = null

    @Volatile
    private var snapshot = Snapshot()

    /** Set from the settings: lists include the app that is on screen. */
    @Volatile var showCurrent: Boolean = true

    /** True when some source of recents is available. */
    fun hasAccess(): Boolean = shell.isGranted() || permissions.hasUsageAccess()

    /** True when the list has exactly the order of the Recents screen. */
    fun isExact(): Boolean = shell.isGranted()

    /** Reads the system's list again. Calls queue up and run one after the other. */
    suspend fun reload() {
        mutex.withLock {
            val tasks = runCatching { load() }
                .onFailure { AppLog.log("Recents", "Load failed: ${it.message}") }
                .getOrDefault(emptyList())
            snapshot = Snapshot(tasks, apps.launchable().associateBy { it.packageName })
        }
    }

    /** Reloads soon, once, however many times it is asked: right after a change and again a moment later. */
    fun scheduleReload() {
        scheduled?.cancel()
        scheduled = scope.launch {
            delay(DEBOUNCE_MS)
            reload()
            delay(SETTLE_MS)
            reload()
        }
    }

    /**
     * Packages to leave out of a list: the app that is on screen. The system's own answer wins over
     * [active], which comes from the accessibility service.
     */
    fun excludeFor(active: String?): Set<String> = setOfNotNull(snapshot.topVisible ?: active)

    /** What a shown list leaves out. "Previous app" always leaves out the app on screen, see [excludeFor]. */
    fun hiddenFromList(active: String?): Set<String> = if (showCurrent) emptySet() else excludeFor(active)

    /** The list as it is now, without [exclude], launchable apps only, one entry per app. */
    fun view(exclude: Set<String> = hiddenFromList(null), limit: Int = MAX_ITEMS): List<AppEntry> {
        val snap = snapshot
        return snap.tasks.asSequence()
            .map { it.packageName }
            .distinct()
            .filter { it !in exclude }
            .mapNotNull { snap.launchable[it] }
            .take(limit)
            .toList()
    }

    /** Latest list, as it is shown. */
    val cached: List<AppEntry> get() = view()

    /** Reloads, then returns the list without [exclude]. */
    suspend fun refresh(exclude: Set<String> = hiddenFromList(null), limit: Int = MAX_ITEMS): List<AppEntry> {
        reload()
        return view(exclude, limit)
    }

    private suspend fun load(): List<RecentTask> {
        if (shell.isGranted()) {
            val exact = parseDumpsys(shell.exec("dumpsys activity recents").out)
            if (exact.isNotEmpty()) return exact
        }
        return if (permissions.hasUsageAccess()) fromUsage() else emptyList()
    }

    @Suppress("DEPRECATION")
    private fun fromUsage(): List<RecentTask> {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - WINDOW_MS, now) ?: return emptyList()
        val last = HashMap<String, Long>()
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) last[e.packageName] = e.timeStamp
        }
        return last.entries.sortedByDescending { it.value }.map { RecentTask(it.key, null) }
    }

    /**
     * The app to switch to for "Previous app": the newest recent that isn't the one on screen.
     * Reloads first, so it is always the truth of this moment.
     */
    suspend fun previous(active: String?): AppEntry? {
        reload()
        return view(excludeFor(active)).firstOrNull()
    }

    /** A small picture of the app as it was last seen; only with Shizuku. */
    suspend fun picture(packageName: String): android.graphics.Bitmap? =
        snapshot.tasks.firstOrNull { it.packageName == packageName }?.taskId?.let { shell.taskSnapshot(it) }

    /** Brings [entry] to the front without resetting its task. */
    fun launch(entry: AppEntry, start: (Intent) -> Boolean): Boolean {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(entry.packageName, entry.activity)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = start(intent) || apps.launchIntent(entry.packageName, entry.activity)?.let(start) == true
        if (ok) scheduleReload()
        return ok
    }

    /**
     * Closes the app: removes its card from Recents and force-stops it. Needs Shizuku.
     * @return true when the app was closed
     */
    suspend fun close(packageName: String): Boolean {
        if (!shell.isGranted()) return false
        reload()
        val id = snapshot.tasks.firstOrNull { it.packageName == packageName }?.taskId
        val removed = id?.let { shell.removeTask(it) } ?: false
        val stopped = shell.exec("am force-stop $packageName").ok
        if (removed || stopped) {
            val snap = snapshot
            snapshot = Snapshot(snap.tasks.filterNot { it.packageName == packageName }, snap.launchable)
        }
        scheduleReload()
        return removed || stopped
    }

    companion object {
        const val MAX_ITEMS = 20
        private const val WINDOW_MS = 3L * 24 * 60 * 60 * 1000
        private const val DEBOUNCE_MS = 120L
        private const val SETTLE_MS = 600L

        private val blockSplit = Regex("""\* Recent #\d+:""")
        private val taskIdRegex = Regex("""Task\{\S+ #(\d+)""")
        private val typeRegex = Regex("""\btype=(\w+)""")
        private val visibleRegex = Regex("""\bvisible=(true|false)""")
        private val realActivity = Regex("""realActivity=([\w.]+)/""")
        private val actorRegex = Regex("""\bA=\d+:([\w.]+)""")
        private val cmpRegex = Regex("""\bcmp=([\w.]+)/""")

        /** Parses `dumpsys activity recents` into tasks, newest first, without the home screen. */
        fun parseDumpsys(dump: String): List<RecentTask> {
            if (dump.isBlank()) return emptyList()
            val blocks = dump.split(blockSplit).drop(1)
            return blocks.mapNotNull { block ->
                val head = block.lineSequence().firstOrNull().orEmpty()
                val type = typeRegex.find(head)?.groupValues?.get(1)
                if (type == "home" || type == "recents") return@mapNotNull null
                val pkg = realActivity.find(block)?.groupValues?.get(1)
                    ?: actorRegex.find(head)?.groupValues?.get(1)
                    ?: cmpRegex.find(block)?.groupValues?.get(1)
                    ?: return@mapNotNull null
                RecentTask(
                    pkg,
                    taskIdRegex.find(head)?.groupValues?.get(1)?.toIntOrNull(),
                    visibleRegex.find(head)?.groupValues?.get(1) == "true",
                )
            }
        }
    }
}
