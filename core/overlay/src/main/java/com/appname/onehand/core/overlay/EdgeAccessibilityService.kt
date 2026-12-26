package com.appname.onehand.core.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.appname.onehand.core.actions.ActionExecutor
import com.appname.onehand.core.actions.ActionHost
import com.appname.onehand.core.actions.ActionResolver
import com.appname.onehand.core.actions.Feedback
import com.appname.onehand.core.actions.InstalledApps
import com.appname.onehand.core.actions.MouseInjector
import com.appname.onehand.core.actions.PermissionChecker
import com.appname.onehand.core.actions.RecentApps
import com.appname.onehand.core.actions.SystemControls
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.data.ServiceStatus
import com.appname.onehand.core.data.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Core of the app: draws the edge handles and the pie in TYPE_ACCESSIBILITY_OVERLAY windows,
 * runs global actions, and watches the foreground window to pause where it shouldn't work.
 */
@AndroidEntryPoint
class EdgeAccessibilityService : AccessibilityService(), ActionHost {
    @Inject lateinit var repository: SettingsRepository
    @Inject lateinit var executor: ActionExecutor
    @Inject lateinit var resolver: ActionResolver
    @Inject lateinit var controls: SystemControls
    @Inject lateinit var feedback: Feedback
    @Inject lateinit var apps: InstalledApps
    @Inject lateinit var permissions: PermissionChecker
    @Inject lateinit var recents: RecentApps
    @Inject lateinit var mouse: MouseInjector

    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlay: OverlayGroup? = null
    private var inputs = PauseInputs()
    private var currentPackage: String? = null
    private var launcherPackage: String? = null
    private var imePackage: String? = null

    private val snippets by lazy {
        SnippetEngine(
            ownPackage = packageName,
            settings = { repository.settings.value },
            focused = { runCatching { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull() },
            showOptions = { t, opts, pick -> overlay?.showSnippetOptions(t, opts, pick) },
            closeOptions = { overlay?.closeSnippetOptions() },
            title = { getString(R.string.snippet_pick_title) },
        )
    }

    private val pinCheck = android.os.Handler(android.os.Looper.getMainLooper())

    /** Pinned pictures are not shown while the screen is off or locked, unless asked for. */
    private fun syncPins() {
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val on = getSystemService(android.os.PowerManager::class.java)?.isInteractive != false
        overlay?.setPinsLocked(!repository.settings.value.pinsOnLockScreen && (locked || !on))
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) overlay?.closeSticky()
            updateKeyguard()
            // Windows left open would otherwise sit over the lock screen.
            if (repository.settings.value.closeFloatingOnLock &&
                (intent.action == Intent.ACTION_SCREEN_OFF || (intent.action == Intent.ACTION_SCREEN_ON && inputs.keyguardLocked))
            ) overlay?.closeFloatingWindows()
            syncPins()
            // The lock screen can be reported a moment late, so look again.
            pinCheck.removeCallbacksAndMessages(null)
            pinCheck.postDelayed(::syncPins, 400)
            pinCheck.postDelayed(::syncPins, 1500)
            reevaluate()
        }
    }

    /** Hardware-keyboard shortcuts: a matching Ctrl/Alt/Win/F-key combination runs its action and is swallowed. */
    override fun onKeyEvent(event: android.view.KeyEvent): Boolean {
        val list = repository.settings.value.keyShortcuts
        if (list.isEmpty()) return false
        val hit = com.appname.onehand.core.model.KeyShortcuts.find(list, event.keyCode, event.metaState) ?: return false
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            // What the shortcut opens goes to the screen being typed on.
            keyboardDisplay()?.let { overlay?.prefer(it) }
            scope.launch { executor.execute(hit.action, this@EdgeAccessibilityService) }
        }
        return true
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        runCatching {
            val b = registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val lv = b?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val sc = b?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
            com.appname.onehand.core.data.PerfStats.markStart(System.currentTimeMillis(), if (lv < 0) -1 else lv * 100 / sc)
        }
        RingReorderBridge.handler = { ringId, refs ->
            repository.edit { st -> st.copy(rings = st.rings.map { if (it.id == ringId) it.copy(items = refs) else it }) }
        }
        AppLog.init(this)
        // What goes on the shelf remembers which app it came from.
        ShelfStore.currentSource = {
            currentPackage?.let { pkg ->
                runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
            }.orEmpty()
        }
        AppLog.log("Service", "Connected")
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        launcherPackage = resolveLauncher()
        imePackage = currentImePackage()
        val now = System.currentTimeMillis()
        ServiceStatus.update { it.copy(running = true, startedAt = now, lastHeartbeat = now) }

        overlay = OverlayGroup(
            this, scope,
            OverlayDeps(executor, resolver, controls, feedback, apps, permissions, recents, mouse) { id, look ->
                scope.launch { repository.update { s -> s.copy(handles = s.handles.map { if (it.id == id) it.copy(quickSlider = look) else it }) } }
            },
            this,
        )
        OverlayBridge.annotate = { overlay?.annotate(it) }
        OverlayBridge.hidePins = { overlay?.hidePins(it) }
        ContextCompat.registerReceiver(
            this, screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        updateKeyguard()
        inputs = inputs.copy(landscape = isLandscape())

        scope.launch {
            // Dragging a slider in the app changes settings dozens of times a second; applying once per 40 ms is enough.
            @OptIn(kotlinx.coroutines.FlowPreview::class)
            combine(repository.settings, ServiceStatus.suppressed, repository.loaded) { _, sup, loaded -> sup to loaded }
                .debounce(40)
                .collectLatest { (sup, loaded) ->
                    inputs = inputs.copy(suppressed = sup)
                    if (loaded) reevaluate()
                }
        }
        scope.launch { ServiceStatus.barTool.collect { overlay?.showBarTool(it) } }
        scope.launch {
            ServiceStatus.commands.collect { cmd ->
                // Asked from a tile or the app: it opens on the screen in use (DeX).
                keyboardDisplay()?.let { overlay?.prefer(it) }
                when (cmd) {
                    ServiceStatus.Command.RESTART_OVERLAYS -> {
                        AppLog.log("Service", "Restarting overlays")
                        overlay?.rebuild()
                        reevaluate()
                    }

                    ServiceStatus.Command.SHOW_PIE -> overlay?.showFromShortcut()
                    ServiceStatus.Command.TOGGLE_MOUSE_PAD -> overlay?.toggleMousePad()
                    ServiceStatus.Command.TOGGLE_KEYBOARD -> overlay?.toggleKeyboard()
                    ServiceStatus.Command.NEW_NOTE -> overlay?.newNote(false)
                    ServiceStatus.Command.NEW_NOTE_PASTE -> overlay?.newNote(true)
                    ServiceStatus.Command.SHOW_NOTIFICATIONS -> overlay?.showModule(com.appname.onehand.core.model.ModuleIds.NOTIFICATION_LIST)
                }
            }
        }
        // Heartbeat + watchdog.
        scope.launch {
            while (isActive) {
                delay(HEARTBEAT_MS)
                ServiceStatus.update { it.copy(lastHeartbeat = System.currentTimeMillis()) }
                if (repository.settings.value.watchdog) {
                    val ok = overlay?.verify() ?: true
                    if (!ok) ServiceStatus.update { it.copy(recoveries = it.recoveries + 1) }
                }
            }
        }
        permissions.refresh()
        recents.scheduleReload()
    }

    private fun reevaluate() {
        if (!repository.loaded.value) return
        val s = repository.settings.value
        val reason = PauseEvaluator.reason(s, inputs)
        overlay?.apply(s, reason == null)
        ServiceStatus.update { it.copy(pauseReason = reason, foregroundPackage = currentPackage) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                // Whatever window changed (an app, the launcher, Recents), the system's list may have moved.
                recents.scheduleReload()
                val pkg = event.packageName?.toString()
                if (pkg != null && pkg != packageName && pkg != imePackage && pkg != "com.android.systemui") {
                    if (pkg != currentPackage) {
                        currentPackage = pkg
                        inputs = inputs.copy(
                            foregroundPackage = pkg,
                            foregroundIsGame = apps.isGame(pkg),
                            isLauncher = pkg == launcherPackage,
                        )
                    }
                }
                updateWindows()
                updateKeyguard()
                syncPins()
                reevaluate()
            }

            AccessibilityEvent.TYPE_VIEW_CLICKED, AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                val group = overlay ?: return
                if (group.wantsCopies && event.packageName?.toString() != packageName &&
                    com.appname.onehand.core.model.CopyWords.isCopy(event.text + event.contentDescription)
                ) group.copyDetected()
            }

            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> snippets.onTextChanged(event)
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> extendSelection()

            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                updateWindows()
                reevaluate()
            }
        }
    }

    /** Reads IME position and whether the foreground app is fullscreen (no status bar visible). */
    private fun updateWindows() {
        val list = runCatching { windows }.getOrNull() ?: return
        var imeTop: Int? = null
        var statusBarVisible = false
        val rect = Rect()
        val screenH = resources.displayMetrics.heightPixels
        for (w in list) {
            w.getBoundsInScreen(rect)
            when (w.type) {
                AccessibilityWindowInfo.TYPE_INPUT_METHOD -> if (rect.height() > 0) imeTop = rect.top
                AccessibilityWindowInfo.TYPE_SYSTEM ->
                    if (rect.top <= 0 && rect.height() in 1..(screenH / 8) && rect.width() > rect.height() * 3) statusBarVisible = true
            }
        }
        overlay?.setImeTop(imeTop)
        val activeIsApp = list.any { it.isActive && it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        inputs = inputs.copy(fullscreen = activeIsApp && !statusBarVisible)
    }

    private fun updateKeyguard() {
        val km = getSystemService(KeyguardManager::class.java)
        inputs = inputs.copy(keyguardLocked = km?.isKeyguardLocked == true)
    }

    private fun isLandscape() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        inputs = inputs.copy(landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
        overlay?.onConfigurationChanged()
        reevaluate()
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        teardown("Unbound")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown("Destroyed")
        super.onDestroy()
    }

    private fun teardown(reason: String) {
        if (overlay == null) return
        AppLog.log("Service", reason)
        runCatching { unregisterReceiver(screenReceiver) }
        overlay?.destroy()
        overlay = null
        OverlayBridge.annotate = null
        OverlayBridge.hidePins = null
        scope.cancel()
        ServiceStatus.update { it.copy(running = false, handlesVisible = false) }
    }

    private fun resolveLauncher(): String? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }.getOrNull()

    private fun currentImePackage(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')

    // ------------------------------------------------------------------ ActionHost

    override val foregroundPackage: String? get() = currentPackage

    override fun activePackage(): String? {
        val pkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() ?: return null
        return pkg.takeIf { it != "com.android.systemui" && it != imePackage }
    }

    override fun performGlobal(action: Int): Boolean = performGlobalAction(action)

    override fun rootNode(): AccessibilityNodeInfo? = rootInActiveWindow

    override fun scroll(forward: Boolean, toEnd: Boolean): Boolean {
        val node = findScrollable(rootInActiveWindow)
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        if (node == null) return swipeScroll(forward, toEnd)
        if (!toEnd) return node.performAction(action)
        scope.launch {
            repeat(MAX_SCROLL_STEPS) {
                if (!node.performAction(action)) return@launch
                delay(60)
            }
        }
        return true
    }

    private fun findScrollable(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        root ?: return null
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val r = Rect()
        var visited = 0
        while (queue.isNotEmpty() && visited < 600) {
            val n = queue.removeFirst()
            visited++
            if (n.isScrollable && n.isVisibleToUser) {
                n.getBoundsInScreen(r)
                val area = r.width() * r.height()
                if (area > bestArea) {
                    bestArea = area
                    best = n
                }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        return best
    }

    private fun swipeScroll(forward: Boolean, toEnd: Boolean): Boolean {
        val m = resources.displayMetrics
        val x = m.widthPixels / 2f
        val top = m.heightPixels * 0.25f
        val bottom = m.heightPixels * 0.75f
        val path = Path().apply {
            if (forward) { moveTo(x, bottom); lineTo(x, top) } else { moveTo(x, top); lineTo(x, bottom) }
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, if (toEnd) 60 else 250))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    override fun swipeAlongBottom(rightward: Boolean): Boolean {
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
        } else {
            Rect(0, 0, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        }
        val d = resources.displayMetrics.density
        val y = bounds.bottom - 6f * d
        val from = bounds.left + bounds.width() * if (rightward) 0.22f else 0.78f
        val to = bounds.left + bounds.width() * if (rightward) 0.80f else 0.20f
        val path = Path().apply { moveTo(from, y); lineTo(to, y) }
        // A short, quick swipe: the system treats it like a finger on the gesture bar.
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 90))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    override fun switchToNextKeyboard(): Boolean {
        val imm = getSystemService(InputMethodManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val enabled = imm.enabledInputMethodList.map { it.id }
            if (enabled.size < 2) return false
            val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            val next = enabled[(enabled.indexOf(current) + 1).mod(enabled.size)]
            return softKeyboardController.switchToInputMethod(next)
        }
        imm.showInputMethodPicker()
        return true
    }

    override fun showModule(moduleId: String) {
        overlay?.showModule(moduleId)
    }

    override fun openRing(ringId: String) {
        overlay?.openRing(ringId)
    }

    override suspend fun captureScreen(displayId: Int): android.graphics.Bitmap? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return null
        return kotlinx.coroutines.suspendCancellableCoroutine { cont -> screenshotApi30(displayId) { cont.resume(it) {} } }
    }

    @Suppress("NewApi")
    private fun screenshotApi30(displayId: Int, done: (android.graphics.Bitmap?) -> Unit) {
        runCatching {
            takeScreenshot(displayId, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    val bmp = runCatching {
                        val hb = result.hardwareBuffer
                        try {
                            android.graphics.Bitmap.wrapHardwareBuffer(hb, result.colorSpace)?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                        } finally {
                            hb.close()
                        }
                    }.getOrNull()
                    done(bmp)
                }

                override fun onFailure(errorCode: Int) = done(null)
            })
        }.onFailure { done(null) }
    }

    override fun startOcr() {
        overlay?.startOcr()
    }

    override fun shelfScreenshot() {
        overlay?.shelfScreenshot()
    }

    override fun startSnip() {
        overlay?.startSnip()
    }

    override fun isSplitScreen(): Boolean = runCatching {
        windows.any { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER }
    }.getOrDefault(false)

    override fun takePhoto() {
        runCatching {
            startActivity(Intent(this, CameraAnnotateActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun openDrawings() {
        overlay?.openDrawings()
    }

    override fun toggleCollect() {
        overlay?.toggleCollect()
    }

    override fun toggleQuickBrowser() {
        overlay?.toggleQuickBrowser()
    }

    override fun startScreenSearch() {
        overlay?.startScreenSearch()
    }

    override suspend fun screenWords(displayId: Int): List<com.appname.onehand.core.model.ScreenWord> = kotlinx.coroutines.withContext(Dispatchers.Default) {
        val out = ArrayList<com.appname.onehand.core.model.ScreenWord>()
        var visited = 0
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (visited++ > 2500 || depth > 50 || out.size > 3000 || !node.isVisibleToUser) return
            val text = node.text?.toString()
            if (!node.isPassword && !text.isNullOrBlank()) wordsOf(node, text.take(2000), out)
            for (i in 0 until node.childCount) walk(node.getChild(i) ?: continue, depth + 1)
        }
        // Every app on screen, not only the one in front (split screen).
        runCatching {
            val roots = windowsOf(displayId).filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }.mapNotNull { it.root }
            (roots.ifEmpty { listOfNotNull(rootInActiveWindow.takeIf { displayId == android.view.Display.DEFAULT_DISPLAY }) }).forEach { walk(it, 0) }
        }
        out
    }

    /** Where each word of a node is; nodes that can't say are left to the reading of the picture. */
    private fun wordsOf(node: AccessibilityNodeInfo, text: String, out: MutableList<com.appname.onehand.core.model.ScreenWord>) {
        val key = AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY
        val args = android.os.Bundle().apply {
            putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 0)
            putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, text.length)
        }
        if (!runCatching { node.refreshWithExtraData(key, args) }.getOrDefault(false)) return
        @Suppress("DEPRECATION")
        val boxes = node.extras.getParcelableArray(key) ?: return
        for (span in com.appname.onehand.core.model.ScreenText.wordSpans(text)) {
            var l = Float.MAX_VALUE
            var t = Float.MAX_VALUE
            var r = -Float.MAX_VALUE
            var b = -Float.MAX_VALUE
            for (i in span) {
                val box = boxes.getOrNull(i) as? android.graphics.RectF ?: continue
                l = minOf(l, box.left); t = minOf(t, box.top); r = maxOf(r, box.right); b = maxOf(b, box.bottom)
            }
            if (r > l && b > t) out.add(com.appname.onehand.core.model.ScreenWord(text.substring(span.first, span.last + 1), l, t, r, b))
        }
    }

    override fun toggleGuideRecording() {
        overlay?.toggleGuideRecording()
    }

    /** The words of the smallest thing at that place, to describe a recorded step. */
    override fun labelAt(x: Int, y: Int): String? = runCatching {
        val bounds = android.graphics.Rect()
        var best: String? = null
        var smallest = Long.MAX_VALUE
        var visited = 0
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (visited++ > 800 || depth > 40 || !node.isVisibleToUser) return
            node.getBoundsInScreen(bounds)
            if (bounds.contains(x, y) && !node.isPassword && !node.isEditable) {
                val words = (node.text ?: node.contentDescription)?.toString()?.trim()
                val area = bounds.width().toLong() * bounds.height()
                if (!words.isNullOrEmpty() && area < smallest) {
                    best = words
                    smallest = area
                }
            }
            for (i in 0 until node.childCount) walk(node.getChild(i) ?: continue, depth + 1)
        }
        rootInActiveWindow?.let { walk(it, 0) }
        best
    }.getOrNull()

    override fun openTextEditor() {
        overlay?.openEditor()
    }

    override fun startLongShot() {
        overlay?.startLongShot()
    }

    override suspend fun dragScroll(x: Float, fromY: Float, toY: Float): Boolean =
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            fun finish(ok: Boolean) { if (cont.isActive) cont.resume(ok) {} }
            val move = GestureDescription.StrokeDescription(Path().apply { moveTo(x, fromY); lineTo(x, toY) }, 0, 450, true)
            // Resting at the end before lifting keeps the page from flying on by itself.
            val rest = move.continueStroke(Path().apply { moveTo(x, toY); lineTo(x, toY - 1f) }, 0, 160, false)
            fun send(stroke: GestureDescription.StrokeDescription, then: () -> Unit) {
                val sent = dispatchGesture(
                    GestureDescription.Builder().addStroke(stroke).build(),
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) = then()
                        override fun onCancelled(gestureDescription: GestureDescription?) = finish(false)
                    },
                    null,
                )
                if (!sent) finish(false)
            }
            send(move) { send(rest) { finish(true) } }
        }

    override suspend fun screenElements(displayId: Int): List<com.appname.onehand.core.model.SelBox> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val out = ArrayList<com.appname.onehand.core.model.SelBox>()
            val bounds = android.graphics.Rect()
            var visited = 0
            fun walk(node: AccessibilityNodeInfo, depth: Int) {
                if (visited++ > 1500 || depth > 40 || !node.isVisibleToUser) return
                node.getBoundsInScreen(bounds)
                if (bounds.width() > 0 && bounds.height() > 0) {
                    out.add(com.appname.onehand.core.model.SelBox(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat()))
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { walk(it, depth + 1) }
            }
            runCatching {
                windowsOf(displayId).filter { it.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
                    .sortedByDescending { it.layer }
                    .forEach { w -> w.root?.let { walk(it, 0) } }
            }
            out
        }

    /** The windows of one screen; [windows] alone only knows the phone's. */
    private fun windowsOf(displayId: Int): List<android.view.accessibility.AccessibilityWindowInfo> = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) windowsOnAllDisplays.get(displayId).orEmpty() else windows.orEmpty()
    }.getOrDefault(emptyList())

    /** An external screen whose app has the keyboard, else the phone. */
    private fun keyboardDisplay(): Int? = runCatching {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return null
        val all = windowsOnAllDisplays
        (0 until all.size()).map { all.keyAt(it) }.firstOrNull { id ->
            id != android.view.Display.DEFAULT_DISPLAY && all.get(id).any { it.isFocused && it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
        } ?: android.view.Display.DEFAULT_DISPLAY
    }.getOrNull()

    override fun showMousePad() {
        overlay?.toggleMousePad()
    }

    /** The focused text field: in the active window, else in an app window behind a floating window that took focus. */
    private fun focusedField(): AccessibilityNodeInfo? {
        val active = runCatching { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        if (active != null && active.isEditable) return active
        return runCatching {
            windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
                .sortedByDescending { it.layer }
                .firstNotNullOfOrNull { w -> w.root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable } }
        }.getOrNull()
    }

    override fun insertText(text: String): Boolean {
        val node = focusedField()
        // A password field reports dots instead of its letters, so rewriting it would destroy the password.
        if (node != null && node.isEditable && !node.isPassword) {
            val current = node.text?.toString().orEmpty()
            // A hint is reported as the text of an empty field; treat it as empty.
            val shown = if (node.isShowingHintText) "" else current
            val a = (node.textSelectionStart.takeIf { it >= 0 } ?: shown.length).coerceIn(0, shown.length)
            val b = (node.textSelectionEnd.takeIf { it >= 0 } ?: a).coerceIn(0, shown.length)
            val from = minOf(a, b)
            val to = maxOf(a, b)
            val args = android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, shown.substring(0, from) + text + shown.substring(to))
            }
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                val caret = android.os.Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, from + text.length)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, from + text.length)
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, caret)
                return true
            }
        }
        // Fallback: put the text on the clipboard and paste it with a real Ctrl+V.
        if (!mouse.available) return false
        val cm = getSystemService(android.content.ClipboardManager::class.java)
        cm.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
        mouse.key(com.appname.onehand.core.model.Keys.CTRL_LEFT, true, 0x1000 or 0x2000)
        mouse.key(com.appname.onehand.core.model.Keys.letter('v'), true, 0x1000 or 0x2000)
        mouse.key(com.appname.onehand.core.model.Keys.letter('v'), false, 0x1000 or 0x2000)
        mouse.key(com.appname.onehand.core.model.Keys.CTRL_LEFT, false, 0)
        return true
    }

    /** Caret position and text length when Shift was armed: [0] = where the selection starts, [1] = the text length. */
    private var shiftAnchor: IntArray? = null

    override fun setShiftSelect(armed: Boolean) {
        if (!armed) { shiftAnchor = null; return }
        val node = runCatching { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        if (node == null || !node.isEditable || node.isShowingHintText) { shiftAnchor = null; return }
        val len = node.text?.length ?: 0
        val start = node.textSelectionStart
        shiftAnchor = if (start in 0..len) intArrayOf(start, len) else null
    }

    /** Shift was armed, then the caret was tapped somewhere else without typing: select everything in between. */
    private fun extendSelection() {
        val a = shiftAnchor ?: return
        val node = runCatching { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull() ?: return
        if (!node.isEditable || (node.text?.length ?: 0) != a[1]) { shiftAnchor = null; return }
        val s = node.textSelectionStart
        val e = node.textSelectionEnd
        // Ignore our own selection, an unchanged caret, and anything that is not a plain caret.
        if (s < 0 || s != e || e == a[0]) return
        shiftAnchor = null
        val args = android.os.Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, minOf(a[0], e))
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, maxOf(a[0], e))
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args)) overlay?.shiftUsed()
    }

    override fun showButtonPanel(spec: com.appname.onehand.core.model.PanelSpec) {
        overlay?.showButtonPanel(spec)
    }

    override fun newNote(fromClipboard: Boolean) {
        overlay?.newNote(fromClipboard)
    }

    override fun editText(op: com.appname.onehand.core.model.TextEdit): Boolean {
        val node = runCatching { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull() ?: return false
        if (!node.isEditable) return false
        val shown = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
        val a = (node.textSelectionStart.takeIf { it >= 0 } ?: shown.length).coerceIn(0, shown.length)
        val b = (node.textSelectionEnd.takeIf { it >= 0 } ?: a).coerceIn(0, shown.length)
        val from = minOf(a, b)
        val to = maxOf(a, b)
        fun setText(t: String, caret: Int): Boolean {
            val args = android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, t) }
            if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return false
            return select(node, caret)
        }
        return when (op) {
            com.appname.onehand.core.model.TextEdit.BACKSPACE -> when {
                to > from -> setText(shown.removeRange(from, to), from)
                from > 0 -> {
                    // Remove a whole emoji / surrogate pair, not half of it.
                    val start = if (Character.isLowSurrogate(shown[from - 1]) && from > 1) from - 2 else from - 1
                    setText(shown.removeRange(start, from), start)
                }
                else -> true
            }
            com.appname.onehand.core.model.TextEdit.DELETE -> when {
                to > from -> setText(shown.removeRange(from, to), from)
                to < shown.length -> setText(shown.removeRange(to, to + 1), to)
                else -> true
            }
            com.appname.onehand.core.model.TextEdit.ENTER ->
                if (android.os.Build.VERSION.SDK_INT >= 30 && node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) true
                else insertText("\n")
            com.appname.onehand.core.model.TextEdit.LEFT -> select(node, if (to > from) from else (from - 1).coerceAtLeast(0))
            com.appname.onehand.core.model.TextEdit.RIGHT -> select(node, if (to > from) to else (to + 1).coerceAtMost(shown.length))
            com.appname.onehand.core.model.TextEdit.HOME -> select(node, shown.lastIndexOf('\n', (from - 1).coerceAtLeast(0)).let { if (it < 0 || from == 0) 0 else it + 1 })
            com.appname.onehand.core.model.TextEdit.END -> select(node, shown.indexOf('\n', to).let { if (it < 0) shown.length else it })
        }
    }

    private fun select(node: AccessibilityNodeInfo, caret: Int): Boolean {
        val args = android.os.Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, caret)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, caret)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args)
    }

    override fun transformField(change: (com.appname.onehand.core.model.EditState) -> com.appname.onehand.core.model.EditState?): Boolean {
        val node = focusedField() ?: return false
        // The cached copy may be a step behind after a quick series of moves.
        node.refresh()
        if (!node.isEditable) return false
        val text = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
        val start = node.textSelectionStart.takeIf { it in 0..text.length } ?: text.length
        val end = node.textSelectionEnd.takeIf { it in 0..text.length } ?: start
        val out = change(com.appname.onehand.core.model.EditState(text, start, end)) ?: return false
        if (out.text != text) {
            if (node.isPassword) return false
            val args = android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, out.text) }
            if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return false
        }
        val selection = android.os.Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, out.start)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, out.end)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
    }

    override fun fieldCommand(letter: Char): Boolean {
        if (letter == 'a') {
            return transformField { com.appname.onehand.core.model.TextMoves.select(it, com.appname.onehand.core.model.SelectUnit.ALL) }
        }
        val node = focusedField() ?: return false
        val action = when (letter) {
            'c' -> AccessibilityNodeInfo.ACTION_COPY
            'x' -> AccessibilityNodeInfo.ACTION_CUT
            'v' -> AccessibilityNodeInfo.ACTION_PASTE
            else -> return false
        }
        return node.performAction(action)
    }

    override fun pasteClipboard(): Boolean {
        val node = runCatching { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        if (node != null && node.isEditable && node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return true
        if (!mouse.available) return false
        mouse.key(com.appname.onehand.core.model.Keys.CTRL_LEFT, true, 0x1000 or 0x2000)
        mouse.key(com.appname.onehand.core.model.Keys.letter('v'), true, 0x1000 or 0x2000)
        mouse.key(com.appname.onehand.core.model.Keys.letter('v'), false, 0x1000 or 0x2000)
        mouse.key(com.appname.onehand.core.model.Keys.CTRL_LEFT, false, 0)
        return true
    }

    override fun showPie() {
        overlay?.showFromShortcut()
    }

    override fun showKeyboard() {
        overlay?.toggleKeyboard()
    }

    override fun showAppDrawer() {
        overlay?.showAppDrawer()
    }

    companion object {
        private const val HEARTBEAT_MS = 30_000L
        private const val MAX_SCROLL_STEPS = 40
    }
}
