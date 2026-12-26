package com.appname.onehand.core.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import android.widget.FrameLayout
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.appname.onehand.core.actions.ActionExecutor
import com.appname.onehand.core.actions.ActionHost
import com.appname.onehand.core.actions.ActionResolver
import com.appname.onehand.core.actions.Feedback
import com.appname.onehand.core.actions.InstalledApps
import com.appname.onehand.core.actions.MouseInjector
import com.appname.onehand.core.actions.NowPlayingBridge
import com.appname.onehand.core.actions.PermissionChecker
import com.appname.onehand.core.actions.RecentApps
import com.appname.onehand.core.actions.Requirement
import com.appname.onehand.core.actions.SystemControls
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.data.ServiceStatus
import com.appname.onehand.core.model.ActionIds
import com.appname.onehand.core.model.ActionKind
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.ModuleIds
import com.appname.onehand.core.model.RingSource
import com.appname.onehand.core.model.SizeContext
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.HandleConfig
import com.appname.onehand.core.model.SwipeSectors
import androidx.compose.ui.graphics.toArgb
import com.appname.onehand.core.model.SliderTarget
import com.appname.onehand.core.model.QuickSliderLook
import com.appname.onehand.core.model.BarPlace
import com.appname.onehand.core.model.BarBox
import com.appname.onehand.core.model.BarMath
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.actions.OcrBridge
import com.appname.onehand.core.actions.AppLaunchers
import com.appname.onehand.core.actions.OcrEngine
import com.appname.onehand.core.actions.OcrState
import com.appname.onehand.core.model.GestureEngine
import com.appname.onehand.core.model.HandleGesture
import com.appname.onehand.core.model.HandleGestureClassifier
import com.appname.onehand.core.model.HandleGestures
import com.appname.onehand.core.model.GestureListener
import com.appname.onehand.core.model.GestureResult
import com.appname.onehand.core.model.HandleColorMode
import com.appname.onehand.core.model.PieLayout
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.ui.pie.CenterText
import com.appname.onehand.core.ui.pie.withTint
import com.appname.onehand.core.ui.pie.ExtensionUi
import com.appname.onehand.core.ui.pie.PieDimensions
import com.appname.onehand.core.ui.pie.PieItemUi
import com.appname.onehand.core.ui.pie.toPieItem
import com.appname.onehand.core.ui.pie.PieRenderState
import com.appname.onehand.core.ui.pie.PieStyle
import com.appname.onehand.core.ui.pie.SliderUi
import com.appname.onehand.core.ui.pie.SliderVisuals
import com.appname.onehand.core.ui.pie.handleColor
import com.appname.onehand.core.ui.pie.resolvePieStyle
import com.appname.onehand.core.ui.theme.AppShapes
import com.appname.onehand.core.ui.theme.AppTypography
import com.appname.onehand.core.ui.theme.appColorScheme
import com.appname.onehand.core.ui.theme.isDark
import com.appname.onehand.core.ui.theme.systemIsDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

class OverlayDeps(
    val executor: ActionExecutor,
    val resolver: ActionResolver,
    val controls: SystemControls,
    val feedback: Feedback,
    val apps: InstalledApps,
    val permissions: PermissionChecker,
    val recents: RecentApps,
    val mouse: MouseInjector,
    /** Keeps the look of a handle's bar after it was arranged on screen. */
    val saveBar: (String, com.appname.onehand.core.model.QuickSliderLook) -> Unit,
)

/** Window id of the text editor. */
private const val EDITOR = "editor"

/**
 * Owns every overlay window: the two edge handles, the (non-touchable) pie window and the
 * touchable panel window used by modules, sub-rings and the app drawer.
 */
class OverlayController(
    private val service: AccessibilityService,
    private val scope: CoroutineScope,
    private val deps: OverlayDeps,
    private val host: ActionHost,
    /** The display this controller draws on; every display has its own handles, pie and panels. */
    private val displayId: Int = android.view.Display.DEFAULT_DISPLAY,
    /** Context whose windows land on [displayId] (the service itself for the phone screen). */
    private val ui: android.content.Context = service,
    /** Called when a handle of this display is touched, so "the active screen" is known. */
    private val onTouched: (Int) -> Unit = {},
) {
    private val isDefault = displayId == android.view.Display.DEFAULT_DISPLAY
    private fun mine(h: com.appname.onehand.core.model.HandleConfig) = h.display.shownOn(isDefault)
    private fun shown(h: com.appname.onehand.core.model.HandleConfig) =
        mine(h) && h.visibleInApp(currentPackage()) && global.handlesFor(displayKeyNow()).any { it.id == h.id }
    private val wm: WindowManager = ui.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val density: Float get() = ui.resources.displayMetrics.density
    private val lifecycle = OverlayLifecycleOwner().also { it.start() }

    // One window per handle, by handle id.
    private val handles = mutableMapOf<String, EdgeHandleView>()
    private val handleParams = mutableMapOf<String, WindowManager.LayoutParams>()

    private var pieView: ComposeView? = null
    private var pieParams: WindowManager.LayoutParams? = null
    private val pieHolder = PieOverlayHolder()
    private val pieOffset = IntArray(2)

    private var panelFrame: FrameLayout? = null
    private val panelHolder = PanelHolder()
    private val themeState = mutableStateOf(AppSettings())

    /** Everything as stored, with all handles. */
    private var global: AppSettings = AppSettings().normalized()

    /** The handle whose pie is the one in use: set when a handle is touched. */
    private var activeHandleId: String? = null

    /** The settings seen through the active handle: its pie in the flat fields, the rest shared. */
    var settings: AppSettings = global.view()
        private set

    private val mouse by lazy {
        MouseController(
            service, wm, deps.mouse,
            settings = { settings }, scheme = { scheme() }, sizes = { sizes() },
            screen = { screenSize() }, params = { w, h, f -> baseParams(w, h, f) },
            toggleKeyboard = { toggleKeyboard() }, keyMeta = { keyboard.meta },
            currentPackage = { currentPackage() }, onSwipe = { systemSwipe(it) },
            savedPos = { positions.getPoint(displayKeyNow(), "mousepad") },
            savePos = { x, y -> positions.putPoint(displayKeyNow(), "mousepad", x, y) },
            savedSize = { positions.getPoint(displayKeyNow(), "mousepad_size") },
            saveSize = { w, h -> positions.putPoint(displayKeyNow(), "mousepad_size", w, h) },
            savedOpacity = { positions.getPoint(displayKeyNow(), "mousepad_opacity")?.first },
            saveOpacity = { positions.putPoint(displayKeyNow(), "mousepad_opacity", it, 0) },
        )
    }

    private val positions by lazy { WindowPositions(ui) }
    private fun displayKeyNow() = screenSize().let { (w, h) -> com.appname.onehand.core.model.DisplayKey.of(w, h) }

    private val keyboard by lazy {
        KeyboardController(
            ui, wm, deps.mouse,
            settings = { settings }, scheme = { scheme() }, screen = { screenSize() },
            params = { w, h, f -> baseParams(w, h, f) }, lifecycle = lifecycle,
            currentPackage = { currentPackage() }, insertText = { host.insertText(it) },
            savedPos = { positions.getPoint(displayKeyNow(), "keyboard") },
            savePos = { x, y -> positions.putPoint(displayKeyNow(), "keyboard", x, y) },
            savedScale = { positions.getPoint(displayKeyNow(), "keyboard_scale")?.first },
            saveScale = { positions.putPoint(displayKeyNow(), "keyboard_scale", it, 0) },
            savedOpacity = { positions.getPoint(displayKeyNow(), "keyboard_opacity")?.first },
            saveOpacity = { positions.putPoint(displayKeyNow(), "keyboard_opacity", it, 0) },
            edit = { host.editText(it) }, pasteLast = { host.pasteClipboard() },
            noShizukuNotice = { ui.getString(R.string.kb_no_shizuku) },
            onShiftArmed = { host.setShiftSelect(it) },
            transform = { host.transformField(it) },
            fieldCommand = { host.fieldCommand(it) },
            savedSide = { positions.getPoint(displayKeyNow(), "keyboard_side")?.first },
            saveSide = { positions.putPoint(displayKeyNow(), "keyboard_side", it, 0) },
        )
    }


    private val grabber by lazy { ClipboardGrabber(service, wm) { w, h, f -> baseParams(w, h, f) } }
    private val collector by lazy {
        ShelfCollector(ui, service, wm, scheme = { scheme() }, params = { w, h, f -> baseParams(w, h, f) }, lifecycle = lifecycle, grabber = grabber)
    }

    fun toggleCollect() = collector.toggle()

    /** The app in front looks like it copied something: take it while collecting or while the keyboard is up. */
    fun copyDetected() {
        if (CollectMode.active.value) collector.copyDetected()
        else if (keyboard.isShown) main.postDelayed({ grabber.grab {} }, 450)
    }

    val wantsCopies: Boolean get() = CollectMode.active.value || keyboard.isShown

    private val floating by lazy {
        FloatingWindows(
            ui, wm, scheme = { scheme() }, screen = { screenSize() },
            displayKey = { displayKeyNow() },
            params = { w, h, f -> baseParams(w, h, f) }, lifecycle = lifecycle, positions = positions,
            titleOf = { id -> com.appname.onehand.core.actions.Modules[id]?.let { ui.getString(it.titleRes) } ?: id },
            onViewCreated = { id, view ->
                if (id == ModuleIds.SHELF) (view as TrackingComposeView).apply {
                    dragHandler = ShelfDrop.listener(service)
                    earlyKeys = { e -> ShelfBridge.key?.invoke(e) == true }
                }
            },
        ) { id, close ->
            ModulePanelBody(
                id = id, controls = deps.controls, apps = deps.apps, recents = deps.recents,
                foreground = host.activePackage() ?: host.foregroundPackage,
                onCloseApp = { pkg -> closeRecent(pkg) },
                onGrantUsage = { close(); deps.permissions.request(Requirement.USAGE_ACCESS) },
                onClose = close,
                onRun = { ref -> run(ref) },
                onGrantNotifications = { close(); deps.permissions.request(Requirement.NOTIFICATION_ACCESS) },
            )
        }
    }

    /** Shows the options of a snippet near the lower middle of the screen without taking focus from the text field. */
    fun showSnippetOptions(title: String, options: List<String>, onPick: (String) -> Unit) {
        val rows = options.size.coerceAtMost(6)
        floating.showCustom(
            SNIPPET_ID,
            FloatingWindows.Custom(title, 300, 96 + rows * 50, remember = false) { close ->
                SnippetOptionsBody(options) { t -> close(); onPick(t) }
            },
        )
    }

    val keyboardShown: Boolean get() = keyboard.isShown

    /** The service has used the armed Shift to extend a selection. */
    fun shiftUsed() = keyboard.consumeShift()

    fun closeSnippetOptions() = floating.close(SNIPPET_ID)

    /** Opens the user's button window, or closes it when it is already open. */
    fun showButtonPanel(spec: com.appname.onehand.core.model.PanelSpec) {
        val id = "panel:" + spec.toJson().hashCode()
        if (floating.isOpen(id)) { floating.close(id); return }
        val buttons = spec.runnable().map { b -> b to (b.label.ifBlank { deps.resolver.resolve(b.action, settings.rings).title }) }
        val cols = spec.columns.coerceIn(1, 4)
        val rows = (buttons.size + cols - 1) / cols
        floating.showCustom(
            id,
            FloatingWindows.Custom(spec.title.ifBlank { ui.getString(R.string.panel_default_title) }, 120 + cols * 110, 90 + rows * 56, remember = true) {
                ButtonPanelBody(buttons, cols) { b -> run(b.action) }
            },
        )
    }

    /** Three-finger swipes on the mouse pad. */
    private fun systemSwipe(dir: com.appname.onehand.core.model.SwipeDir) {
        when (dir) {
            com.appname.onehand.core.model.SwipeDir.LEFT -> host.swipeAlongBottom(false)
            com.appname.onehand.core.model.SwipeDir.RIGHT -> host.swipeAlongBottom(true)
            com.appname.onehand.core.model.SwipeDir.UP -> host.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS)
            com.appname.onehand.core.model.SwipeDir.DOWN -> host.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME)
        }
    }

    /** Opens the floating keyboard, or closes it when it is open. */
    fun toggleKeyboard() {
        if (!deps.mouse.available && !keyboard.isShown) {
            Toast.makeText(service, service.getString(R.string.mouse_needs_shizuku), Toast.LENGTH_SHORT).show()
            deps.permissions.request(Requirement.SHIZUKU)
            return
        }
        keyboard.toggle()
        // What was copied just before is wanted in the keyboard's clipboard list.
        if (keyboard.isShown) main.postDelayed({ grabber.grab {} }, 300)
    }

    /** Opens the mouse pad, or closes it when it is open. */
    fun toggleMousePad() {
        if (!deps.mouse.available && !mouse.isShown) {
            Toast.makeText(service, service.getString(R.string.mouse_needs_shizuku), Toast.LENGTH_SHORT).show()
            deps.permissions.request(Requirement.SHIZUKU)
            return
        }
        mouse.toggle()
    }
    private var active = false
    private var imeTop: Int? = null

    private var items: List<PieItemUi> = emptyList()
    private var ringItems: List<PieItemUi> = emptyList()
    private var style: PieStyle? = null
    private var topValue = 0f
    private var touchAnchorTop: Float? = null
    private var touchAnchorBottom: Float? = null
    private var startTop = 0f
    private var startBottom = 0f
    private var bottomValue = 0f
    private var lastGeometry: PieLayout? = null
    private var centerCache: Pair<String?, String?> = null to null
    // Keyed by owner: a slice index, or ExtOwner.ring(i) for an outer-ring button.
    private var extRefs: Map<Int, List<ActionRef>> = emptyMap()
    private var extUi: Map<Int, List<PieItemUi>> = emptyMap()
    private var extRecent: Map<Int, Boolean> = emptyMap()

    // Sticky mode: the pie stays open after the finger lifts.
    private var stickyOpen = false
    private var stickyGeo: PieLayout? = null
    private var stickyEdge: Edge = Edge.RIGHT
    private var stickyExt: Int? = null
    private var stickyTracking = false
    private var keepOpenOnClose = false
    private var stepJob: Job? = null
    private var lastWrittenTop = -1
    private var lastWrittenBottom = -1

    /** The opening lock ended: pick up whatever the resting finger is on now and let it be felt. */
    private val lockEnd: Runnable = Runnable {
        if (engine.refresh(android.os.SystemClock.uptimeMillis())) pushRender()
    }

    private val holdCheck: Runnable = Runnable {
        if (engine.onTick(android.os.SystemClock.uptimeMillis())) pushRender()
    }

    private val listener: GestureListener = object : GestureListener {
        override fun onOpen(geometry: PieLayout) {
            resetSticky()
            val t0 = android.os.SystemClock.elapsedRealtime()
            showPie(geometry)
            com.appname.onehand.core.data.PerfStats.recordOpen(android.os.SystemClock.elapsedRealtime() - t0)
            val lock = global.handles.firstOrNull { it.id == activeHandleId }?.openLockMs ?: 0
            main.removeCallbacks(lockEnd)
            if (lock > 0) main.postDelayed(lockEnd, lock.toLong() + 5)
        }

        override fun onHitChanged(hit: PieHit, previous: PieHit) {
            if (hit is PieHit.SliderStep) startStepRepeat(hit.top, hit.plus) else stopStepRepeat()
            if (hit !is PieHit.Slider) { touchAnchorTop = null; touchAnchorBottom = null }
            if (hit is PieHit.Slider) { startTop = topValue; startBottom = bottomValue }
            if (hit != PieHit.None && hit !is PieHit.SliderStep) deps.feedback.tick()
            main.removeCallbacks(holdCheck)
            if (hit is PieHit.Slice) main.postDelayed(holdCheck, settings.holdDelayMs.toLong() + 5)
        }

        override fun onHoldEngaged(sliceIndex: Int) {
            deps.feedback.hold()
        }

        override fun onSliderChanged(top: Boolean, rawValue: Float) {
            val target = if (top) settings.topSlider else settings.bottomSlider
            var value = rawValue
            if (settings.sliderRelative) {
                // Follow the movement, not the position: where the finger lands is only the starting point.
                val anchor = if (top) touchAnchorTop else touchAnchorBottom
                if (anchor == null) {
                    if (top) touchAnchorTop = rawValue else touchAnchorBottom = rawValue
                    value = if (top) topValue else bottomValue
                } else {
                    value = ((if (top) startTop else startBottom) + (rawValue - anchor)).coerceIn(0f, 1f)
                }
            }
            if (top) topValue = value else bottomValue = value
            // Only touch system settings when the value moved by at least 1%.
            val percent = (value * 100).toInt()
            if (percent == (if (top) lastWrittenTop else lastWrittenBottom)) return
            if (top) lastWrittenTop = percent else lastWrittenBottom = percent
            if (!deps.controls.writeSlider(target, value) &&
                target == com.appname.onehand.core.model.SliderTarget.BRIGHTNESS && !deps.controls.canWriteSettings()
            ) {
                // Brightness needs "Modify system settings"; ask once the gesture ends.
                pendingRequirement = Requirement.WRITE_SETTINGS
            }
        }

        override fun onClose() {
            if (!keepOpenOnClose) hidePie()
        }
    }

    private var pendingRequirement: Requirement? = null

    private val engine: GestureEngine = GestureEngine(
        activationPx = 14f * ui.resources.displayMetrics.density,
        geometryFactory = { edge, y -> buildGeometry(edge, y) },
        hasHoldAction = { i -> settings.slices.getOrNull(i)?.hold?.isNone == false },
        holdDelayMs = { settings.holdDelayMs.toLong() },
        listener = listener,
        extensionCount = { extRefs.getOrNull(it)?.size ?: 0 },
        extensionHold = { extRecent.getOrNull(it) == true },
        releaseGuardMs = { style?.takeIf { it.listMode }?.listReleaseGuardMs?.toLong() ?: 0L },
        openLockMs = { global.handles.firstOrNull { it.id == activeHandleId }?.openLockMs?.toLong() ?: 0L },
    )

    // ------------------------------------------------------------------ public API

    private var sensitiveTried = false

    fun apply(newSettings: AppSettings, shouldBeActive: Boolean) {
        val norm = newSettings.normalized()
        global = norm
        NotificationPrefsBridge.set(norm.notificationPrefs)
        deps.recents.showCurrent = norm.recents.showCurrent
        if (Build.VERSION.SDK_INT >= 35 && !sensitiveTried && deps.permissions.refresh().shizukuGranted) {
            sensitiveTried = true
            scope.launch { deps.controls.allowSensitiveNotifications() }
        }
        com.appname.onehand.core.actions.NotificationBridge.channelSilencer = { p, c -> deps.controls.silenceChannel(p, c) }
        // Keep using the handle that is active; if it is gone, fall back to the first one that is on.
        val id = activeHandleId?.takeIf { want -> norm.handles.any { it.id == want && mine(it) } }
            ?: norm.handles.firstOrNull { it.enabled && mine(it) }?.id ?: norm.handles.firstOrNull()?.id
        activeHandleId = id
        val view = viewOf(id, currentPackage())
        activePresetId = norm.appPresetId(id, currentPackage())
        val changed = view != settings
        val itemsChanged = view.slices != settings.slices || view.ringButtons != settings.ringButtons ||
            view.rings != settings.rings || items.isEmpty()
        settings = view
        themeState.value = norm
        if (itemsChanged) { resolveItems(); buildExtensions() }
        if (stickyOpen && (changed || !shouldBeActive)) closePie()
        style = buildStyle()
        active = shouldBeActive && (isDefault || norm.handles.any { it.enabled && mine(it) })
        if (active) {
            ensurePieWindow()
            layoutHandles()
        } else {
            engine.cancel()
            removeAllHandles()
            removePieWindow()
        }
        if (tool?.mode == ServiceStatus.BarToolMode.PREVIEW) showBarTool(tool)
        reportVisible()
    }

    private fun reportVisible() {
        visibleByDisplay[displayId] = active && handles.isNotEmpty()
        ServiceStatus.update { it.copy(handlesVisible = visibleByDisplay.values.any { v -> v }) }
    }

    /** Makes [id] the handle in use: its slices, rings, theme and size are what the pie shows from now on. */
    /** The app in front, used to pick a per-app pie. */
    private fun currentPackage(): String? = host.activePackage() ?: host.foregroundPackage

    private var activePresetId: String? = null

    /** What sizes this screen asks for (the inner and outer screen of a foldable can differ). */
    private fun withTweaks(v: AppSettings): AppSettings {
        val t = global.tweaksFor(displayKeyNow()) ?: return v
        var out = v
        if (t.pieSizePercent != 100) out = out.copy(pieSizeDp = (out.pieSizeDp * t.pieSizePercent / 100).coerceAtLeast(20))
        if (t.listSizePercent != 100 && out.pieTheme == com.appname.onehand.core.model.PieThemeId.LIST) {
            out = out.copy(themeCustomizations = out.themeCustomizations + (out.pieTheme to out.customization().scaledBy(t.listSizePercent)))
        }
        return out
    }

    /** Recent apps settings for this screen. */
    private fun recentsNow(): com.appname.onehand.core.model.RecentsPrefs {
        val t = global.tweaksFor(displayKeyNow())
        val p = global.recents.scaled(t?.recentsSizePercent ?: 100)
        val out = if ((t?.recentsCount ?: 0) > 0) p.copy(count = t!!.recentsCount) else p
        RecentsBridge.prefs.value = out
        return out
    }

    /** The pie settings of handle [id], or a short list of its swipe ring when the handle has one. */
    private fun viewOf(id: String?, pkg: String?): AppSettings = withTweaks(viewOfRaw(id, pkg))

    private fun viewOfRaw(id: String?, pkg: String?): AppSettings {
        val base = global.viewFor(id, pkg)
        val ring = quickRing(id, base) ?: return base
        if (ring.source == RingSource.RECENT_APPS) {
            val refs = deps.recents.view(deps.recents.hiddenFromList(host.activePackage() ?: host.foregroundPackage), recentsNow().count)
                .map { ActionRef.app(it.packageName, it.activity, it.label) }
            return base.asQuickList(refs)
        }
        // A pie ring shows as a pie (its nested rings fan out), a list ring as a list.
        return if (ring.look == com.appname.onehand.core.model.RingLook.LIST) base.asQuickList(ring.items) else base.asQuickPie(ring.items)
    }

    /** The ring a handle's swipe shows as a short list by the finger (pie and list rings, recent apps); grids and other actions open as themselves. */
    private fun quickRing(id: String?, s: AppSettings): com.appname.onehand.core.model.RingConfig? {
        val h = global.handles.firstOrNull { it.id == id } ?: return null
        if (!h.swipeOpens) return null
        val ref = h.swipeRef()
        if (ref.kind != ActionKind.RING) return null
        val ring = s.ring(ref.id) ?: return null
        return if (ring.look == com.appname.onehand.core.model.RingLook.GRID) null else ring
    }

    /** What the swipe opens by itself when the handle is set to something other than a list: a grid, a panel, an app, any action. */
    private fun swipeTrigger(id: String): ActionRef? {
        val h = global.handles.firstOrNull { it.id == id } ?: return null
        if (!h.swipeOpens) return null
        val ref = h.swipeRef()
        if (ref.isNone || h.swipeIsQuickSlider()) return null
        if (ref.kind == ActionKind.RING) {
            val ring = global.ring(ref.id) ?: return null
            return if (ring.look == com.appname.onehand.core.model.RingLook.GRID) ref else null
        }
        return ref
    }

    private var swipeRef: ActionRef? = null
    private var swipeFired = false
    /** The handle being touched splits its swipe into angled sectors. */
    private var sectorHandle: HandleConfig? = null

    private var hintView: android.widget.TextView? = null

    /** A small label by the finger saying what the swipe will open. [ref] null hides it. */
    private fun showHint(ref: ActionRef?, x: Float, y: Float) {
        if (ref == null) { hideHint(); return }
        val text = deps.resolver.resolve(ref, settings.rings).title
        val v = hintView ?: android.widget.TextView(ui).apply {
            setTextColor(android.graphics.Color.WHITE)
            textSize = 15f
            val pad = (12 * density).toInt()
            setPadding(pad * 2, pad, pad * 2, pad)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xE61F2A37.toInt()); cornerRadius = 40f * density
            }
        }.also { hintView = it }
        v.text = text
        v.measure(0, 0)
        val (sw, _) = screenSize()
        val lp = baseParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = (x - v.measuredWidth / 2f).toInt().coerceIn(0, (sw - v.measuredWidth).coerceAtLeast(0))
            this.y = (y - 96 * density).toInt().coerceAtLeast(0)
        }
        runCatching { if (v.parent != null) wm.updateViewLayout(v, lp) else wm.addView(v, lp) }
    }

    private fun hideHint() {
        val v = hintView ?: return
        runCatching { if (v.parent != null) wm.removeViewImmediate(v) }
    }

    /** A handle that lists recent apps needs the list rebuilt at every touch. */
    private fun refreshQuickList(id: String) {
        if (quickRing(id, global)?.source != RingSource.RECENT_APPS) return
        settings = viewOf(id, currentPackage())
        resolveItems()
        style = buildStyle()
    }

    private fun activateHandle(id: String) {
        val pkg = currentPackage()
        val presetId = global.appPresetId(id, pkg)
        if (activeHandleId == id && settings.selectedHandleId == id && presetId == activePresetId) return
        activeHandleId = id
        activePresetId = presetId
        settings = viewOf(id, pkg)
        resolveItems()
        buildExtensions()
        style = buildStyle()
    }

    fun setImeTop(top: Int?) {
        if (top == imeTop) return
        imeTop = top
        browser.setImeTop(top)
        if (active) layoutHandles()
    }

    fun onConfigurationChanged() {
        engine.cancel()
        mouse.hide()
        browser.reclamp()
        screenSearch.close()
        // The screen may be a different one now (a foldable opened or closed): sizes follow it.
        settings = viewOf(activeHandleId, currentPackage())
        resolveItems()
        buildExtensions()
        style = buildStyle()
        if (active) layoutHandles()
    }

    /** Watchdog: re-adds windows the system dropped. */
    fun verify(): Boolean {
        if (!active) return true
        var ok = true
        for ((id, view) in handles) {
            if (!view.isAttachedToWindow) {
                ok = false
                AppLog.log("Watchdog", "Handle $id was detached, re-adding")
            }
        }
        if (!ok) {
            removeAllHandles()
            layoutHandles()
        }
        return ok
    }

    /** Closes the pie if it is being kept open (sticky mode). */
    fun closeSticky() {
        if (stickyOpen) closePie()
    }

    fun setPinsLocked(locked: Boolean) = pins.setLocked(locked)

    /** Closes the floating windows, the panel and the floating keyboard (when the phone locks). Pins are not closed: [setPinsLocked] hides them. */
    fun closeFloatingWindows() {
        longShot.cancel()
        recorder.cancel()
        endBar()
        removeBarTool()
        screenSearch.close()
        dropper.close(null)
        browser.close()
        markup.close()
        pins.hideMenus()
        dock.close()
        floating.closeAll()
        closePanel()
        keyboard.hide()
    }

    fun rebuild() {
        engine.cancel()
        resetSticky()
        removeAllHandles()
        removePieWindow()
        closePanel()
        floating.reclamp()
        pins.reclamp()
        if (active) {
            ensurePieWindow()
            layoutHandles()
        }
    }

    fun destroy() {
        main.removeCallbacksAndMessages(null)
        mouse.hide()
        keyboard.hide()
        longShot.cancel()
        recorder.cancel()
        endBar()
        removeBarTool()
        screenSearch.close()
        dropper.close(null)
        browser.close()
        markup.close()
        pins.closeAll()
        dock.close()
        floating.closeAll()
        removeAllHandles()
        removePieWindow()
        closePanel()
        lifecycle.stop()
        visibleByDisplay.remove(displayId)
        reportVisible()
    }

    /** A gesture on a handle asked for something: Recent apps then appears beside the finger, as an extension would. */
    private var forceBesideUntil = 0L

    private fun besideNow(): Boolean {
        val forced = android.os.SystemClock.uptimeMillis() < forceBesideUntil
        forceBesideUntil = 0L
        return forced || global.recents.beside
    }

    private fun besideRecents() = (panelHolder.content as? PanelContent.RingList)?.recents == true

    /** Recent apps as a list beside the finger, like an extension, with the look chosen for this screen. */
    private fun showRecentsBeside() {
        val prefs = recentsNow()
        val geo = lastGeometry
        scope.launch {
            val list = deps.recents.refresh(deps.recents.hiddenFromList(host.activePackage() ?: host.foregroundPackage), prefs.count)
            val refs = list.map { ActionRef.app(it.packageName, it.activity, it.label) }
            val ui = refs.map { r -> deps.resolver.resolve(r, settings.rings).toPieItem() }
            showPanel(PanelContent.RingList(ui = ui, title = "", refs = refs, side = geo?.side ?: Edge.RIGHT, anchorY = geo?.centerY ?: -1f, recents = true))
        }
    }

    fun showModule(id: String) {
        if (id == ModuleIds.RECENT_APPS) {
            recentsNow()
            if (besideNow()) { showRecentsBeside(); return }
        }
        // The shelf always floats: it stays next to the app you drag into.
        if (id == ModuleIds.SHELF) { closePanel(); if (shelfIsOpen) closeShelf() else openShelf(); return }
        // Floating windows are for panels you want to keep next to your work; Recent apps is a one-shot picker.
        if ((settings.floatingWindows || (id == ModuleIds.NOTIFICATION_LIST && settings.notificationPrefs.keepOpen)) && id != ModuleIds.RECENT_APPS) floating.toggle(id) else showPanel(PanelContent.Module(id))
    }

    /** Opens the notes window (if it is not open yet) and asks it for a fresh note. */
    fun newNote(fromClipboard: Boolean) {
        com.appname.onehand.core.actions.NoteStore.requestNew(fromClipboard)
        if (settings.floatingWindows) {
            if (!floating.isOpen(ModuleIds.NOTES)) floating.show(ModuleIds.NOTES)
        } else if ((panelHolder.content as? PanelContent.Module)?.id != ModuleIds.NOTES) {
            showPanel(PanelContent.Module(ModuleIds.NOTES))
        }
    }

    fun showAppDrawer() = showPanel(PanelContent.AppDrawer)

    // ------------------------------------------------------------------ reading the screen's text

    private val pins by lazy {
        PinnedShots(
            ui, wm, scheme = { scheme() }, screen = { screenSize() },
            params = { w, h, f -> baseParams(w, h, f) }, lifecycle = lifecycle,
            onReadText = { bitmap -> startReading(bitmap) },
            onEdit = { bitmap, home, done -> editPicture(bitmap, home, done) },
            pickColor = { done -> pickScreenColor(done) },
        )
    }

    /** Takes a picture of the screen (after the pie is gone), then lets the user pick all of it or a part. */
    fun startOcr() = pickFromScreen(SnipMode.OCR)

    /** The whole screen or a part of it goes to the shelf. */
    fun shelfScreenshot() = pickFromScreen(SnipMode.SHELF)

    /** Smart screenshot: pick a part, then copy, share, save, read, pin or draw on it. */
    fun startSnip() = pickFromScreen(SnipMode.FULL)

    private val longShot by lazy {
        LongShot(
            ui, service, wm, scope, host, params = { w, h, f -> baseParams(w, h, f) },
            hideOwn = { hidden ->
                handles.values.forEach { it.visibility = if (hidden) android.view.View.GONE else android.view.View.VISIBLE }
                pins.setHidden(hidden)
                hideShelf(hidden)
            },
            // The editor shows it, with copy, share, save, pin, shelf, text and drawing.
            onDone = { editPicture(it) },
        )
    }

    /** A picture from outside (shared, or just taken) goes straight into the editor. */
    fun annotate(picture: android.graphics.Bitmap) {
        if (stickyOpen) closePie()
        closePanel()
        editPicture(picture)
    }

    fun openDrawings() {
        if (stickyOpen) closePie()
        closePanel()
        pins.setHidden(true)
        hideShelf(true)
        if (!markup.openSaved()) {
            pins.setHidden(false)
            hideShelf(false)
            android.widget.Toast.makeText(service, ui.getString(R.string.markup_drawings_empty), android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun hidePins(hidden: Boolean) {
        if (!markup.isOpen) pins.setHidden(hidden)
    }

    fun startLongShot(region: android.graphics.Rect? = null) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            android.widget.Toast.makeText(service, ui.getString(R.string.ocr_capture_failed), android.widget.Toast.LENGTH_LONG).show()
            return
        }
        scope.launch {
            if (stickyOpen) closePie()
            closePanel()
            longShot.start(region)
        }
    }

    private fun pickFromScreen(mode: SnipMode) {
        scope.launch {
            if (stickyOpen) closePie()
            closePanel()
            // Our own windows must not be in the picture.
            val shelfWasOpen = shelfIsOpen
            if (shelfWasOpen) hideShelf(true)
            // Pinned pictures are part of what is on screen, so they stay in the screenshot; their buttons don't.
            pins.hideMenus()
            // The pie and any panel must be off the screen before the picture is taken.
            kotlinx.coroutines.delay(380)
            val shot = host.captureScreen(displayId)
            // Read what the apps on screen are made of before our own window covers them.
            val elements = if (shot != null) host.screenElements(displayId) + pins.bounds() else emptyList()
            if (shelfWasOpen) hideShelf(false)
            if (shot == null) {
                android.widget.Toast.makeText(service, ui.getString(R.string.ocr_capture_failed), android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            showPanel(PanelContent.Snip(shot, mode, elements, settings.snipShowElements))
        }
    }

    private fun onSnipped(result: SnipResult) {
        closePanel()
        val bitmap = result.bitmap
        collector.screenshot(bitmap)
        when (result.action) {
            SnipAction.COPY -> SnipImages.copy(service, bitmap)
            SnipAction.SHARE -> SnipImages.share(service, listOf(bitmap))
            SnipAction.SAVE -> SnipImages.save(service, bitmap)
            SnipAction.TEXT -> startReading(bitmap)
            SnipAction.PIN -> pins.add(bitmap, result.left, result.top)
            SnipAction.LONG -> {
                // A box that is tall enough marks the part that scrolls; a small one is ignored.
                val tall = bitmap.height >= screenSize().second * 3 / 10 && bitmap.height < screenSize().second
                startLongShot(
                    if (tall) android.graphics.Rect(result.left, result.top, result.left + bitmap.width, result.top + bitmap.height) else null,
                )
            }
            SnipAction.SHELF -> saveToShelf(bitmap)
            SnipAction.STEP -> {
                val number = GuideStore.add(service, bitmap)
                val message = if (number == 0) ui.getString(R.string.guide_full) else ui.getString(R.string.guide_added, number)
                android.widget.Toast.makeText(service, message, android.widget.Toast.LENGTH_SHORT).show()
            }
            SnipAction.GUIDE -> openGuide()
            SnipAction.EDIT -> editPicture(
                bitmap,
                android.graphics.RectF(result.left.toFloat(), result.top.toFloat(), (result.left + bitmap.width).toFloat(), (result.top + bitmap.height).toFloat()),
            )
        }
    }

    private fun startReading(bitmap: android.graphics.Bitmap) {
        OcrBridge.inserter = { host.insertText(it) }
        OcrBridge.state.value = OcrState.Working
        if (!floating.isOpen(ModuleIds.OCR_RESULT)) floating.show(ModuleIds.OCR_RESULT)
        scope.launch {
            // A copy of its own: the OCR side may recycle the picture it keeps.
            val copy = bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: bitmap
            // Keep the picture so the language can be switched from the result window.
            OcrBridge.keepImage(copy)
            OcrBridge.rerun = { lang -> readOcr(lang) }
            readOcr(settings.ocrLanguage)
        }
    }

    private fun saveToShelf(bitmap: android.graphics.Bitmap) {
        scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ShelfStore.addBitmap(service, bitmap) }
            android.widget.Toast.makeText(service, ui.getString(if (ok) R.string.shelf_added else R.string.shelf_add_failed), android.widget.Toast.LENGTH_SHORT).show()
            if (ok && !shelfIsOpen) openShelf()
        }
    }

    private val dock by lazy {
        ShelfDock(
            ui, service, wm, scheme = { scheme() }, screen = { screenSize() },
            params = { w, h, f -> baseParams(w, h, f) }, lifecycle = lifecycle,
        )
    }

    private val shelfPrefs by lazy { service.getSharedPreferences("shelf_ui", android.content.Context.MODE_PRIVATE) }

    private fun shelfMode(): ShelfMode =
        ShelfMode.entries.firstOrNull { it.name == shelfPrefs.getString("mode", null) } ?: ShelfMode.FLOATING

    private val shelfIsOpen: Boolean get() = dock.isOpen || floating.isOpen(ModuleIds.SHELF)

    private fun openShelf() {
        ShelfBridge.pin = { bitmap -> pins.add(bitmap) }
        ShelfBridge.screenshot = { shelfScreenshot() }
        ShelfBridge.edit = { bitmap -> editPicture(bitmap) }
        ShelfBridge.openText = { item -> openText(item) }
        ShelfBridge.close = { closeShelf() }
        ShelfBridge.collect = { collector.toggle() }
        ShelfBridge.merge = { items ->
            DocStore.add(service, com.appname.onehand.core.model.DocSet.fromShelf(items))
            openEditor()
        }
        ShelfBridge.hide = { hidden -> hideShelf(hidden) }
        ShelfBridge.typing = { on -> floating.lift(ModuleIds.SHELF, on) }
        ShelfBridge.withFocus = { block -> dock.withFocus(block) }
        ShelfBridge.mode = { mode ->
            shelfPrefs.edit().putString("mode", mode.name).apply()
            // Posted: the button that asked for it lives in the window being replaced.
            main.post { closeShelf(); openShelf() }
        }
        val mode = shelfMode()
        if (mode == ShelfMode.FLOATING) floating.show(ModuleIds.SHELF) else dock.show(mode)
    }

    /** A text of the shelf as a tab of the editor. */
    private fun openText(item: com.appname.onehand.core.model.ShelfItem) {
        DocStore.openShelfText(service, item)
        openEditor()
    }

    fun openEditor() {
        EditorBridge.hide = { hidden ->
            floating.setHidden(EDITOR, hidden)
            if (shelfIsOpen) hideShelf(hidden)
        }
        if (floating.isOpen(EDITOR)) return
        floating.showCustom(
            EDITOR,
            FloatingWindows.Custom(ui.getString(R.string.text_title), 350, 500, remember = true, focusable = true) {
                TextEditor(insert = { host.insertText(it) }, typing = { on -> floating.lift(EDITOR, on) })
            },
        )
    }

    private fun closeShelf() {
        floating.close(ModuleIds.SHELF)
        dock.close()
    }

    private fun hideShelf(hidden: Boolean) {
        floating.setHidden(ModuleIds.SHELF, hidden)
        dock.setHidden(hidden)
    }

    private val markup by lazy {
        MarkupOverlay(
            ui, service, wm, scheme = { scheme() }, params = { w, h, f -> baseParams(w, h, f) }, lifecycle = lifecycle,
            onPin = { pins.add(it) }, onReadText = { startReading(it) },
            onScreenColor = { done -> pickScreenColor(done) },
            onClosed = { pins.setHidden(false); hideShelf(false) },
            // The editor is gone before the first touch is recorded.
            onRecord = { main.postDelayed({ recorder.start() }, 400) },
        )
    }

    private val dropper: ColorDropper by lazy { ColorDropper(ui, wm, params = { w, h, f -> baseParams(w, h, f) }, screen = { screenSize() }) }

    /** Freezes the screen and lets a color be touched anywhere on it; [done] gets null when nothing was taken. */
    private fun pickScreenColor(done: (Int?) -> Unit) {
        scope.launch {
            // The buttons that asked leave the screen first.
            kotlinx.coroutines.delay(250)
            val shot = host.captureScreen(displayId)
            if (shot == null) {
                android.widget.Toast.makeText(service, ui.getString(R.string.ocr_capture_failed), android.widget.Toast.LENGTH_LONG).show()
                done(null)
            } else dropper.show(shot, done)
        }
    }

    private fun sheetColors(): SheetColors {
        val c = scheme()
        return SheetColors(c.surface.toArgb(), c.surfaceContainerHigh.toArgb(), c.onSurface.toArgb(), c.primary.toArgb(), c.onPrimary.toArgb())
    }

    private val browser: MiniBrowser by lazy {
        MiniBrowser(
            ui, wm, colors = { sheetColors() }, screen = { screenSize() }, params = { w, h, f -> baseParams(w, h, f) },
            positions = WindowPositions(service), displayKey = { displayKeyNow() }, displayId = displayId,
        )
    }

    private val screenSearch: CircleSearch by lazy {
        CircleSearch(ui, wm, colors = { sheetColors() }, params = { w, h, f -> baseParams(w, h, f) }, screen = { screenSize() }, browser = browser, displayId = displayId)
    }

    private val recentPeek: RecentPeek by lazy {
        RecentPeek(
            ui, wm, scope, colors = { sheetColors() }, screen = { screenSize() }, params = { w, h, f -> baseParams(w, h, f) },
            enabled = { recentsNow().let { it.peek to it.dragOut } },
            snapshot = { deps.recents.picture(it) }, open = { pkg, zone -> openFromRecents(pkg, zone) },
        )
    }

    private fun openFromRecents(pkg: String, zone: com.appname.onehand.core.model.PeekZone) {
        closePanel()
        if (stickyOpen) closePie()
        val target = com.appname.onehand.core.model.AppTarget(pkg)
        fun tell(text: Int) = android.widget.Toast.makeText(service, ui.getString(text), android.widget.Toast.LENGTH_LONG).show()
        scope.launch {
            // Let the list leave the screen first.
            kotlinx.coroutines.delay(250)
            if (zone == com.appname.onehand.core.model.PeekZone.SPLIT) {
                if ((host.activePackage() ?: host.foregroundPackage) == pkg) { tell(R.string.peek_same_app); return@launch }
                val result = AppLaunchers.openBeside(service, deps.apps, host, target)
                if (result != AppLaunchers.PairResult.OK) tell(R.string.peek_split_failed)
            } else {
                if (!AppLaunchers.freeformSupported(service)) tell(R.string.peek_window_unsupported)
                val spec = com.appname.onehand.core.model.AppWindowSpec(target)
                if (!AppLaunchers.openWindow(service, deps.apps, spec)) tell(R.string.browser_no_app)
            }
            deps.recents.scheduleReload()
        }
    }

    fun toggleQuickBrowser() {
        if (stickyOpen) closePie()
        closePanel()
        browser.toggle()
    }

    /** The screen's own words can be picked at once; what is only in pictures follows when it has been read. */
    fun startScreenSearch() {
        scope.launch {
            if (stickyOpen) closePie()
            closePanel()
            screenSearch.close()
            pins.hideMenus()
            kotlinx.coroutines.delay(350)
            val shot = host.captureScreen(displayId)
            if (shot == null) {
                android.widget.Toast.makeText(service, ui.getString(R.string.ocr_capture_failed), android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            screenSearch.show(shot, host.screenWords(displayId), host.screenElements(displayId) + pins.bounds())
            val seen = OcrEngine(service).words(shot).getOrDefault(emptyList()).flatten().map {
                com.appname.onehand.core.model.ScreenWord(it.text, it.box.left.toFloat(), it.box.top.toFloat(), it.box.right.toFloat(), it.box.bottom.toFloat())
            }
            screenSearch.addSeen(shot, seen)
        }
    }

    private val recorder: GuideRecorder by lazy {
        GuideRecorder(
            ui, service, wm, scope, host, scheme = { scheme() }, params = { w, h, f -> baseParams(w, h, f) }, lifecycle = lifecycle,
            screen = { screenSize() },
            hideOwn = { hidden ->
                handles.values.forEach { it.visibility = if (hidden) android.view.View.GONE else android.view.View.VISIBLE }
                pins.setHidden(hidden)
                hideShelf(hidden)
            },
            onFinished = { openGuide() },
        )
    }

    fun toggleGuideRecording() {
        scope.launch {
            if (stickyOpen) closePie()
            closePanel()
            // The pie must be off the screen before the first picture.
            kotlinx.coroutines.delay(300)
            recorder.toggle()
        }
    }

    /** The editor opens on the newest step with the list of steps showing. */
    private fun openGuide() {
        val last = GuideStore.load(service).steps.lastOrNull()?.file ?: return
        val newest = GuideStore.image(service, last) ?: return
        editPicture(newest)
        if (markup.isOpen) markup.showGuide(last)
    }

    /** Draws on [bitmap] right where it is; with [replace] the changed picture goes back to its owner. */
    private fun editPicture(bitmap: android.graphics.Bitmap, home: android.graphics.RectF? = null, replace: ((android.graphics.Bitmap) -> Unit)? = null) {
        pins.setHidden(true)
        hideShelf(true)
        markup.open(bitmap, home, replace)
        if (!markup.isOpen) { pins.setHidden(false); hideShelf(false) }
    }

    private fun readOcr(lang: com.appname.onehand.core.model.OcrLanguage) {
        val img = OcrBridge.image?.takeIf { !it.isRecycled } ?: return
        OcrBridge.language.value = lang
        OcrBridge.state.value = OcrState.Working
        scope.launch {
            val result = OcrEngine(service).recognize(img, lang)
            OcrBridge.state.value = result.fold(
                onSuccess = { OcrState.Done(it) },
                onFailure = { OcrState.Failed(it.message ?: it.javaClass.simpleName) },
            )
        }
    }

    fun openRing(ringId: String) {
        val ring = settings.ring(ringId) ?: return
        if (ring.source == RingSource.RECENT_APPS) {
            if (ring.look == com.appname.onehand.core.model.RingLook.LIST || besideNow()) showRecentsBeside() else showModule(ModuleIds.RECENT_APPS)
            return
        }
        val st = style ?: return
        val geo = lastGeometry
        val (sw, sh) = screenSize()
        val refs = ring.items
        val ringItemsUi = refs.map { r -> deps.resolver.resolve(r, settings.rings).toPieItem().withTint(0L, r, settings.customization().autoButtonColors) }
        if (ring.look == com.appname.onehand.core.model.RingLook.GRID) {
            showPanel(PanelContent.Grid(ring.name, ringItemsUi, refs, ring.gridColumns.coerceIn(3, 6), ring.gridLabels, ring.gridOpacity / 100f, ring.gridIconDp, ring.gridRoundness, ring.gridPlace, geo?.side ?: Edge.RIGHT, geo?.centerY ?: -1f, ring.id, free = ring.gridFree, freeHeightDp = ring.gridFreeHeightDp, style = ring.gridStyle.sanitized()))
            return
        }
        if (ring.look == com.appname.onehand.core.model.RingLook.LIST) {
            showPanel(PanelContent.RingList(ui = ringItemsUi, title = ring.name, refs = refs, side = geo?.side ?: Edge.RIGHT, anchorY = geo?.centerY ?: -1f))
            return
        }
        showPanel(
            PanelContent.SubRing(
                title = ring.name,
                side = geo?.side ?: Edge.RIGHT,
                rawCenterX = geo?.centerX ?: sw.toFloat(),
                rawCenterY = geo?.centerY ?: sh / 2f,
                radius = (style?.pieSizeDp ?: sizes().dp(settings.pieSizeDp)) * density,
                holeFraction = st.holeFraction,
                items = ringItemsUi,
                refs = refs,
                style = st,
            ),
        )
    }

    // ------------------------------------------------------------------ gestures

    // ------------------------------------------------------------------ the bar of a swipe

    /** A bar being dragged: what it sets, and where the finger was when the dragging of it began. */
    private class Dragging(
        val look: QuickSliderLook,
        val targets: List<SliderTarget>,
        val view: BarView,
        val rightEdge: Boolean,
        val firstX: Float,
        val firstY: Float,
    ) {
        var anchorX = firstX
        var anchorY = firstY
        var start = 0f
        var written = -1
    }

    private var dragging: Dragging? = null
    /** The handle being touched shows a bar for its whole swipe. */
    private var barHandle: HandleConfig? = null
    private var shortOnUp: ActionRef? = null
    private var toolView: View? = null
    private var tool: ServiceStatus.BarTool? = null

    private fun barColors(look: QuickSliderLook): BarColors {
        val c = scheme()
        return BarColors(
            fill = if (look.color != 0L) look.color.toInt() else c.primary.toArgb(),
            back = c.surfaceContainerHigh.toArgb(),
            text = c.onSurface.toArgb(),
        )
    }

    private fun barWindow(touchable: Boolean) = baseParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
    ).apply { gravity = Gravity.TOP or Gravity.LEFT }

    private fun barBoxes(look: QuickSliderLook, targets: List<SliderTarget>, rightEdge: Boolean, x: Float, y: Float): List<BarBox> {
        val (w, h) = screenSize()
        return targets.indices.map { BarMath.box(look, w.toFloat(), h.toFloat(), density, rightEdge, x, y, it) }
    }

    private fun barsFor(look: QuickSliderLook, targets: List<SliderTarget>, boxes: List<BarBox>) =
        targets.mapIndexed { i, t -> BarView.Bar(boxes[i], service.getString(SliderVisuals.labelRes(t)), deps.controls.readSlider(t)) }

    private fun startBar(handle: HandleConfig, actionId: String, x: Float, y: Float) {
        val pair = com.appname.onehand.core.model.ActionIds.quickTargets(actionId)
        val targets = listOf(pair.first, pair.second).filter { it != SliderTarget.NONE }
        if (targets.isEmpty()) return
        val look = BarMath.effective(handle.quickSlider)
        val right = handle.edge == Edge.RIGHT
        val view = BarView(ui, barColors(look))
        view.bars = barsFor(look, targets, barBoxes(look, targets, right, x, y))
        view.showPercent = look.showPercent
        view.finger = if (look.place == BarPlace.FIXED) null else x to y
        if (!runCatching { wm.addView(view, barWindow(false)) }.isSuccess) return
        dragging = Dragging(look, targets, view, right, x, y).also { it.start = view.bars[0].value }
        deps.feedback.tick()
    }

    private fun moveBar(x: Float, y: Float) {
        val drag = dragging ?: return
        val view = drag.view
        val flat = drag.look.style == com.appname.onehand.core.model.SliderStyle.HORIZONTAL
        if (drag.targets.size > 1) {
            // The second bar is picked by moving across: further in for upright bars, higher for flat ones.
            val across = if (flat) drag.firstY - y else if (drag.rightEdge) drag.firstX - x else x - drag.firstX
            val wanted = if (across > 48 * density) 1 else 0
            if (wanted != view.active) {
                view.active = wanted
                drag.anchorX = x
                drag.anchorY = y
                drag.start = view.bars[wanted].value
                drag.written = -1
                deps.feedback.tick()
            }
        }
        if (drag.look.place == BarPlace.FOLLOW) {
            barBoxes(drag.look, drag.targets, drag.rightEdge, x, y).forEachIndexed { i, box -> view.bars[i].box = box }
        }
        if (view.finger != null) view.finger = x to y
        val bar = view.bars[view.active]
        bar.value = BarMath.value(drag.start, x - drag.anchorX, y - drag.anchorY, bar.box, drag.look.speedPercent)
        view.invalidate()
        val percent = (bar.value * 100).toInt()
        if (percent == drag.written) return
        drag.written = percent
        val target = drag.targets[view.active]
        if (!deps.controls.writeSlider(target, bar.value) && target == SliderTarget.BRIGHTNESS && !deps.controls.canWriteSettings()) {
            pendingRequirement = Requirement.WRITE_SETTINGS
        }
    }

    private fun endBar() {
        val drag = dragging ?: return
        dragging = null
        runCatching { wm.removeViewImmediate(drag.view) }
        pendingRequirement?.let { pendingRequirement = null; deps.permissions.request(it) }
    }

    /** What the settings asked to see: the bar as it will look, the bar arranged by hand, or the sectors to practise on. */
    fun showBarTool(wanted: ServiceStatus.BarTool?) {
        removeBarTool()
        tool = wanted
        val now = wanted ?: return
        val handle = global.handles.firstOrNull { it.id == now.handleId } ?: return
        val (w, h) = screenSize()
        val right = handle.edge == Edge.RIGHT
        val homeY = h * handle.positionPercent / 100f
        val look = BarMath.effective(handle.quickSlider)
        val actions = listOf(handle.swipeRef()) + if (handle.sectorsEnabled) handle.sectors.map { it.action } else emptyList()
        val action = actions.firstOrNull { it.kind == ActionKind.ACTION && it.id in com.appname.onehand.core.model.ActionIds.QUICK_SLIDER_IDS }
        val pair = com.appname.onehand.core.model.ActionIds.quickTargets(action?.id ?: com.appname.onehand.core.model.ActionIds.QUICK_VOLUME)
        val targets = listOf(pair.first, pair.second).filter { it != SliderTarget.NONE }
        val close = { ServiceStatus.setBarTool(null) }
        val view: View = when (now.mode) {
            ServiceStatus.BarToolMode.PREVIEW -> BarView(ui, barColors(look)).also {
                val x = if (right) w * 0.7f else w * 0.3f
                it.bars = barsFor(look, targets, barBoxes(look, targets, right, x, homeY))
                it.showPercent = look.showPercent
            }
            ServiceStatus.BarToolMode.EDIT -> BarEditView(
                ui, barColors(look), look, service.getString(SliderVisuals.labelRes(targets.first())), w.toFloat(), h.toFloat(),
                service.getString(R.string.bar_save), service.getString(android.R.string.cancel), service.getString(R.string.bar_edit_help),
                onSave = { deps.saveBar(handle.id, it); close() }, onCancel = close,
            )
            ServiceStatus.BarToolMode.TRY -> {
                fun name(ref: ActionRef) = if (ref.isNone) "—" else deps.resolver.resolve(ref, settings.rings).title
                SectorTryView(
                    ui, barColors(look), handle.sectors, handle.sectors.map { name(it.action) },
                    handle.sectors.map { s -> s.longAction.takeIf { !it.isNone }?.let(::name) },
                    right, homeY, w.toFloat(), needPx(handle), longPx(handle),
                    service.getString(R.string.try_idle), service.getString(R.string.try_outside), service.getString(R.string.try_short),
                    service.getString(R.string.try_close), close,
                )
            }
        }
        if (runCatching { wm.addView(view, barWindow(now.mode != ServiceStatus.BarToolMode.PREVIEW)) }.isSuccess) toolView = view
    }

    private fun removeBarTool() {
        toolView?.let { runCatching { wm.removeViewImmediate(it) } }
        toolView = null
    }

    private fun needPx(handle: HandleConfig) = screenSize().first * handle.sectorDistancePercent / 100f
    private fun longPx(handle: HandleConfig) = max(needPx(handle) * 1.3f, screenSize().first * handle.longSwipePercent / 100f)

    /** A swipe went far enough: whatever it was meant to open opens by the finger. */
    private fun fireSwipe(edge: Edge, ref: ActionRef) {
        hideHint()
        shortOnUp = null
        swipeFired = true
        cancelHandleLongPress()
        lastGeometry = buildGeometry(edge, touchDownY)
        forceBesideUntil = android.os.SystemClock.uptimeMillis() + 1500
        HoverBridge.clear()
        run(ref)
    }

    private fun onHandleTouch(handleId: String, edge: Edge, e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (active) {
                onTouched(displayId)
                // Touching a handle while another one's pie is kept open closes that pie first.
                if (stickyOpen) closePie()
                activateHandle(handleId)
                refreshQuickList(handleId)
                refreshStyleIfScheduleFlipped()
                swipeFired = false
                shortOnUp = null
                sectorHandle = global.handles.firstOrNull { it.id == handleId }?.takeIf { it.swipeOpens && it.sectorsEnabled && it.sectors.any { s -> !s.action.isNone } }
                // Sectors take the place of the handle's usual swipe; otherwise that would open first, after a much shorter swipe.
                swipeRef = if (sectorHandle != null) null else swipeTrigger(handleId)
                hideHint()
                // A handle whose swipe opens a grid, a panel or any other action has no pie to steer, so the engine stays out of it.
                barHandle = global.handles.firstOrNull { it.id == handleId }?.takeIf { sectorHandle == null && it.swipeOpens && it.swipeIsQuickSlider() }
                if (swipeRef == null && sectorHandle == null && barHandle == null && global.handles.firstOrNull { it.id == handleId }?.swipeOpens != false) engine.onDown(edge, e.rawX, e.rawY, e.eventTime)
                refreshRecents()
                beginHandleTouch(handleId, e)
            }

            MotionEvent.ACTION_MOVE -> {
                if (dragging != null) {
                    moveBar(e.rawX, e.rawY)
                    return
                }
                val inward = if (edge == Edge.RIGHT) touchDownX - e.rawX else e.rawX - touchDownX
                val whole = barHandle
                if (whole != null && !longPressFired && inward > 14f * density && inward > kotlin.math.abs(e.rawY - touchDownY)) {
                    cancelHandleLongPress()
                    startBar(whole, whole.swipeRef().id, e.rawX, e.rawY)
                    return
                }
                val trigger = swipeRef
                val sh = sectorHandle
                if (sh != null && !swipeFired) {
                    if (inward > 10f * density) {
                        val sector = SwipeSectors.find(sh.sectors, SwipeSectors.angleDeg(inward, touchDownY - e.rawY))
                        showHint(sector?.action, e.rawX, e.rawY)
                        // Far enough to commit: the sector under the finger now opens.
                        val need = needPx(sh)
                        shortOnUp = null
                        if (sector != null && inward > need) {
                            cancelHandleLongPress()
                            val bar = sector.action.kind == ActionKind.ACTION && sector.action.id in com.appname.onehand.core.model.ActionIds.QUICK_SLIDER_IDS
                            val pie = sector.action.kind == ActionKind.ACTION && sector.action.id == com.appname.onehand.core.model.ActionIds.OPEN_PIE
                            val long = sector.longAction.takeIf { !it.isNone && !bar && !pie }
                            if (pie) {
                                // The sector for the normal pie: hand the swipe over to the pie from where it started.
                                hideHint()
                                sectorHandle = null
                                engine.onDown(edge, touchDownX, touchDownY, e.eventTime)
                                if (engine.onMove(e.rawX, e.rawY, e.eventTime)) pushRender()
                            } else if (bar) {
                                hideHint()
                                sectorHandle = null
                                startBar(sh, sector.action.id, e.rawX, e.rawY)
                                return
                            } else if (long == null) {
                                fireSwipe(sh.edge, sector.action)
                            } else if (inward > longPx(sh)) {
                                fireSwipe(sh.edge, long)
                            } else {
                                // Waiting to see whether the swipe goes on; lifting now opens the usual one.
                                shortOnUp = sector.action
                            }
                        }
                    } else {
                        shortOnUp = null
                        hideHint()
                    }
                }
                if (trigger != null && !swipeFired) {
                    val owner = global.handles.firstOrNull { it.id == touchHandleId }
                    val long = owner?.longSwipeAction?.takeIf { !it.isNone }
                    if (inward > 10f * density) showHint(if (long != null && owner != null && inward > longPx(owner)) long else trigger, e.rawX, e.rawY) else hideHint()
                    val far = inward > 28f * density && inward > kotlin.math.abs(e.rawY - touchDownY)
                    if (long == null) {
                        if (far) fireSwipe(owner?.edge ?: edge, trigger)
                    } else if (owner != null && inward > longPx(owner)) {
                        fireSwipe(owner.edge, long)
                    } else {
                        shortOnUp = if (far) trigger else null
                        if (far) cancelHandleLongPress()
                    }
                }
                if (swipeFired && global.handles.firstOrNull { it.id == handleId }?.swipeLaunchOnRelease == true) {
                    HoverBridge.pointer.value = androidx.compose.ui.geometry.Offset(e.rawX, e.rawY)
                    val under = HoverBridge.hit()
                    if (besideRecents()) recentPeek.hover(under?.takeIf { it.kind == ActionKind.APP }?.id, e.rawX, e.rawY)
                }
                if (engine.onMove(e.rawX, e.rawY, e.eventTime)) pushRender()
                if (engine.phase == GestureEngine.Phase.ACTIVE) cancelHandleLongPress()
            }
            MotionEvent.ACTION_UP -> {
                main.removeCallbacks(holdCheck)
                stopStepRepeat()
                hideHint()
                sectorHandle = null
                barHandle = null
                val short = shortOnUp
                shortOnUp = null
                if (dragging != null) {
                    endBar()
                    engine.cancel()
                    return
                }
                if (short != null && !swipeFired) {
                    swipeRef = null
                    engine.cancel()
                    fireSwipe(edge, short)
                    swipeFired = false
                    return
                }
                val wasActive = engine.phase == GestureEngine.Phase.ACTIVE
                if (!wasActive && swipeFired) {
                    swipeFired = false
                    swipeRef = null
                    engine.cancel()
                    // Lifting the finger over an item of the opened panel opens it, like the quick launcher.
                    // An app dragged out of the list goes where it was dropped, not where the list would open it.
                    val dropped = recentPeek.holding && recentPeek.release(e.rawX, e.rawY)
                    val picked = if (!dropped && global.handles.firstOrNull { it.id == handleId }?.swipeLaunchOnRelease == true) HoverBridge.hit() else null
                    recentPeek.end()
                    HoverBridge.clear()
                    if (picked != null) { run(picked); closeIfFinal(picked); closePanel() }
                    return
                }
                if (!wasActive) {
                    val h = global.handles.firstOrNull { it.id == touchHandleId }
                    // A tap-only handle gives its swipe back to the phone. When the phone doesn't do it itself
                    // (the touch would have been cancelled), do what an edge swipe does: go back.
                    val inward = if (edge == Edge.RIGHT) touchDownX - e.rawX else e.rawX - touchDownX
                    val sideways = kotlin.math.abs(e.rawY - touchDownY)
                    if (h != null && !h.swipeOpens && h.swipeToSystem && !longPressFired && inward > 40f * density && inward > sideways * 1.5f) {
                        cancelHandleLongPress()
                        run(ActionRef.action(com.appname.onehand.core.model.ActionIds.BACK))
                    } else endHandleTouch(e)
                    engine.cancel()
                    return
                }
                // Sticky mode: the action fires as usual, but the pie stays open afterwards.
                keepOpenOnClose = settings.stickyMode && wasActive
                val geo = engine.geometry
                val owner = engine.extOwner
                val result = engine.onUp(e.rawX, e.rawY, e.eventTime)
                if (keepOpenOnClose && geo != null) {
                    keepOpenOnClose = false
                    pendingRequirement?.let { pendingRequirement = null; deps.permissions.request(it) }
                    enterSticky(geo, engine.edge, owner)
                    afterStickyUp(result)
                } else {
                    keepOpenOnClose = false
                    handleResult(result)
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                recentPeek.end()
                cancelHandleLongPress()
                main.removeCallbacks(holdCheck)
                stopStepRepeat()
                hideHint()
                sectorHandle = null
                barHandle = null
                shortOnUp = null
                endBar()
                engine.cancel()
            }
        }
    }

    // ------------------------------------------------------------------ gestures on the handle itself

    private var touchHandleId: String? = null
    private var touchDownX = 0f
    private var touchDownY = 0f
    private var touchDownTime = 0L
    private var longPressFired = false
    private var lastTapUp: Long? = null
    private var pendingTap: Runnable? = null
    private val longPressRunnable = Runnable {
        val g = gesturesOf(touchHandleId)?.longPress
        if (g != null && !g.isNone && engine.phase != GestureEngine.Phase.ACTIVE) {
            longPressFired = true
            deps.feedback.tick()
            runHandleGesture(g)
        }
    }

    private fun gesturesOf(id: String?): HandleGestures? = global.handles.firstOrNull { it.id == id }?.gestures

    private fun beginHandleTouch(handleId: String, e: MotionEvent) {
        touchHandleId = handleId
        touchDownX = e.rawX
        touchDownY = e.rawY
        touchDownTime = e.eventTime
        longPressFired = false
        if (gesturesOf(handleId)?.longPress?.isNone == false) {
            main.postDelayed(longPressRunnable, HandleGestureClassifier.LONG_PRESS_MS)
        }
    }

    /** A gesture on the handle: "Open pie" opens the pie right here, next to the finger; anything else just runs. */
    private fun runHandleGesture(ref: ActionRef) {
        if (ref.kind == ActionKind.ACTION && ref.id == com.appname.onehand.core.model.ActionIds.OPEN_PIE) {
            val handle = global.handles.firstOrNull { it.id == touchHandleId }
            if (handle != null) {
                openPieAt(handle.id, handle.edge, touchDownY)
                return
            }
        }
        // A ring or list opened from the handle appears next to the finger, not where the last pie was.
        if (ref.kind == ActionKind.RING || ref.kind == ActionKind.MODULE) {
            forceBesideUntil = android.os.SystemClock.uptimeMillis() + 1500
            global.handles.firstOrNull { it.id == touchHandleId }?.let { h -> lastGeometry = buildGeometry(h.edge, touchDownY) }
        }
        run(ref)
    }

    private fun openPieAt(handleId: String, edge: Edge, rawY: Float) {
        if (stickyOpen) closePie()
        activateHandle(handleId)
        if (resolveItemsNeeded()) resolveItems()
        ensurePieWindow()
        engine.cancel()
        resetSticky()
        val geo = buildGeometry(edge, rawY)
        showPie(geo)
        enterSticky(geo, edge, null)
        refreshRecents()
    }

    private fun cancelHandleLongPress() = main.removeCallbacks(longPressRunnable)

    /** A touch that never became a pie swipe: tap, double tap, long press or a vertical swipe. */
    private fun endHandleTouch(e: MotionEvent) {
        cancelHandleLongPress()
        val g = gesturesOf(touchHandleId) ?: return
        if (longPressFired) return
        val slop = 14f * density
        val gesture = HandleGestureClassifier.classify(e.rawX - touchDownX, e.rawY - touchDownY, e.eventTime - touchDownTime, slop) ?: return
        when (gesture) {
            HandleGesture.SWIPE_UP -> if (!g.swipeUp.isNone) runHandleGesture(g.swipeUp)
            HandleGesture.SWIPE_DOWN -> if (!g.swipeDown.isNone) runHandleGesture(g.swipeDown)
            HandleGesture.LONG_PRESS -> if (!g.longPress.isNone) runHandleGesture(g.longPress)
            HandleGesture.DOUBLE_TAP, HandleGesture.TAP -> onHandleTap(g, e.eventTime)
        }
    }

    private fun onHandleTap(g: HandleGestures, upTime: Long) {
        if (g.doubleTap.isNone) {
            if (!g.tap.isNone) runHandleGesture(g.tap)
            return
        }
        if (HandleGestureClassifier.isDoubleTap(lastTapUp, upTime)) {
            pendingTap?.let { main.removeCallbacks(it) }
            pendingTap = null
            lastTapUp = null
            runHandleGesture(g.doubleTap)
            return
        }
        lastTapUp = upTime
        if (!g.tap.isNone) {
            val r = Runnable { pendingTap = null; runHandleGesture(g.tap) }
            pendingTap = r
            main.postDelayed(r, HandleGestureClassifier.DOUBLE_TAP_MS)
        }
    }

    private fun handleResult(result: GestureResult) {
        pendingRequirement?.let {
            pendingRequirement = null
            deps.permissions.request(it)
        }
        when (result) {
            is GestureResult.Slice -> runSlice(result)
            is GestureResult.RingButton -> settings.ringButtons.getOrNull(result.index)?.let { run(it) }
            is GestureResult.Extension -> runExtension(result)
            is GestureResult.ExtensionClose -> runExtensionClose(result)
            is GestureResult.SliderReleased, GestureResult.Cancelled, GestureResult.None -> Unit
        }
    }

    private fun sliceRef(result: GestureResult.Slice): ActionRef? {
        val slice = settings.slices.getOrNull(result.index) ?: return null
        return if (result.hold && !slice.hold.isNone) slice.hold else slice.tap
    }

    private fun runSlice(result: GestureResult.Slice) {
        sliceRef(result)?.let { run(it) }
    }

    /** Opening a ring, an extension or a module is not the final action; everything else is. */
    private fun isFinal(ref: ActionRef?): Boolean =
        ref != null && ref.kind != ActionKind.RING && ref.kind != ActionKind.MODULE

    /** Sticky mode with "close after action" on: shut the pie once [ref], a final action, ran. */
    private fun closeIfFinal(ref: ActionRef?) {
        if (stickyOpen && settings.closePieAfterAction && isFinal(ref)) closePie()
    }

    private fun startStepRepeat(top: Boolean, plus: Boolean) {
        stopStepRepeat()
        stepSlider(top, plus)
        stepJob = scope.launch {
            delay(STEP_REPEAT_DELAY_MS)
            while (isActive) {
                stepSlider(top, plus)
                delay(STEP_REPEAT_MS)
            }
        }
    }

    private fun stopStepRepeat() {
        stepJob?.cancel()
        stepJob = null
    }

    /** One press of a slider's + or -; also what repeats while the finger rests on the button. */
    private fun stepSlider(top: Boolean, plus: Boolean) {
        val target = if (top) settings.topSlider else settings.bottomSlider
        val next = deps.controls.stepSlider(target, plus, settings.sliderStepPercent)
        if (next == null) {
            pendingRequirement = Requirement.WRITE_SETTINGS
            stopStepRepeat()
            return
        }
        if (top) topValue = next else bottomValue = next
        deps.feedback.tick()
        pushRender()
    }

    /** Runs an extension tile. Holding a recent app closes it instead. @return true when the pie should stay open. */
    private fun runExtension(result: GestureResult.Extension): Boolean {
        val ref = extRefs.getOrNull(result.owner)?.getOrNull(result.index) ?: return false
        if (result.hold && extRecent.getOrNull(result.owner) == true) {
            scope.launch {
                if (closeRecent(ref.id)) {
                    buildExtensions()
                    if (stickyOpen) pushRender()
                }
            }
            return true
        }
        run(ref)
        return false
    }

    /** The X on a recent app in the list: closes it, and keeps the pie open so several can be closed. */
    private fun runExtensionClose(result: GestureResult.ExtensionClose): Boolean {
        val ref = extRefs.getOrNull(result.owner)?.getOrNull(result.index) ?: return false
        scope.launch {
            if (closeRecent(ref.id)) {
                buildExtensions()
                if (stickyOpen) pushRender()
            }
        }
        return true
    }

    private suspend fun closeRecent(packageName: String): Boolean {
        if (!deps.permissions.refresh().shizukuGranted) {
            Toast.makeText(service, service.getString(R.string.panel_close_needs_shizuku), Toast.LENGTH_SHORT).show()
            deps.permissions.request(Requirement.SHIZUKU)
            return false
        }
        return deps.recents.close(packageName)
    }

    private fun refreshRecents() {
        if (extRecent.values.none { it } && (settings.slices.map { it.tap } + settings.ringButtons).none { t -> t.kind == ActionKind.RING && settings.ring(t.id)?.source == RingSource.RECENT_APPS }) return
        scope.launch {
            deps.recents.reload()
            buildExtensions()
            if (engine.phase == GestureEngine.Phase.ACTIVE || stickyOpen) pushRender()
        }
    }

    // ------------------------------------------------------------------ sticky mode

    private fun enterSticky(geo: PieLayout, edge: Edge, owner: Int?) {
        stickyOpen = true
        stickyGeo = geo
        stickyEdge = edge
        stickyExt = owner
        setPieTouchable(true)
        pushRender()
    }

    private fun resetSticky() {
        stickyOpen = false
        stickyGeo = null
        stickyExt = null
        stickyTracking = false
        setPieTouchable(false)
    }

    private fun closePie() {
        resetSticky()
        engine.cancel()
        hidePie()
    }

    /** Blurs what is behind the pie window (glass theme). Only while the pie is visible, Android 12+. */
    private fun applyPieBlur(radiusPx: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val view = pieView ?: return
        val lp = pieParams ?: return
        val on = radiusPx > 0 && runCatching { wm.isCrossWindowBlurEnabled }.getOrDefault(false)
        val flags = if (on) lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND else lp.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        val radius = if (on) radiusPx else 0
        if (flags == lp.flags && lp.blurBehindRadius == radius) return
        lp.flags = flags
        lp.blurBehindRadius = radius
        runCatching { wm.updateViewLayout(view, lp) }
    }

    private fun setPieTouchable(touchable: Boolean) {
        val view = pieView ?: return
        val lp = pieParams ?: return
        val flags = if (touchable) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (flags == lp.flags) return
        lp.flags = flags
        runCatching { wm.updateViewLayout(view, lp) }
    }

    private fun insidePie(g: PieLayout, x: Float, y: Float): Boolean = g.contains(x, y, 16f * density)

    @SuppressLint("ClickableViewAccessibility")
    private fun onStickyTouch(e: MotionEvent): Boolean {
        if (!stickyOpen) return false
        val g = stickyGeo ?: return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!insidePie(g, e.rawX, e.rawY)) {
                    closePie()
                    return true
                }
                stickyTracking = true
                engine.resume(stickyEdge, g, stickyExt, e.rawX, e.rawY, e.eventTime)
                pushRender()
                main.postDelayed(holdCheck, settings.holdDelayMs.toLong() + 5)
            }

            MotionEvent.ACTION_MOVE -> if (stickyTracking && engine.onMove(e.rawX, e.rawY, e.eventTime)) pushRender()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (stickyTracking) {
                stickyTracking = false
                main.removeCallbacks(holdCheck)
                stopStepRepeat()
                keepOpenOnClose = true
                val result = if (e.actionMasked == MotionEvent.ACTION_UP) engine.onUp(e.rawX, e.rawY, e.eventTime)
                else GestureResult.Cancelled.also { engine.cancel() }
                keepOpenOnClose = false
                afterStickyUp(result)
            }
        }
        return true
    }

    /**
     * Sticky mode: fire what was picked. The pie then stays open for the next pick, or closes when
     * "Close after an action" is on and the action was a final one (not a ring, extension or module).
     */
    private fun afterStickyUp(result: GestureResult) {
        when (result) {
            is GestureResult.Slice -> {
                val hasExt = (extRefs.getOrNull(result.index)?.size ?: 0) > 0
                if (hasExt && !result.hold) {
                    // A slice with an extension opens it instead of running, so the tiles can be picked.
                    stickyExt = result.index
                } else {
                    stickyExt = null
                    val ref = sliceRef(result)
                    runSlice(result)
                    closeIfFinal(ref)
                }
            }

            is GestureResult.RingButton -> {
                val owner = com.appname.onehand.core.model.ExtOwner.ring(result.index)
                if ((extRefs[owner]?.size ?: 0) > 0) {
                    // A button that opens a ring fans it out first, like a slice does.
                    stickyExt = owner
                } else {
                    stickyExt = null
                    val ref = settings.ringButtons.getOrNull(result.index)
                    ref?.let { run(it) }
                    closeIfFinal(ref)
                }
            }

            is GestureResult.Extension -> {
                stickyExt = result.owner
                val so = com.appname.onehand.core.model.ExtOwner.sub(result.owner, result.index, extRefs[result.owner]?.size ?: 0)
                if (!com.appname.onehand.core.model.ExtOwner.isSub(result.owner) && (extRefs[so]?.size ?: 0) > 0 && !result.hold) {
                    // A tile that opens a ring fans it out instead of running, so its tiles can be picked.
                    stickyExt = so
                    if (stickyOpen) pushRender()
                    return
                }
                val ref = extRefs.getOrNull(result.owner)?.getOrNull(result.index)
                val staysOpen = runExtension(result)
                // Closing a recent app keeps the pie open so several can be closed in a row.
                if (!staysOpen) closeIfFinal(ref)
            }

            is GestureResult.ExtensionClose -> {
                stickyExt = result.owner
                runExtensionClose(result)
            }

            is GestureResult.SliderReleased, GestureResult.Cancelled, GestureResult.None -> Unit
        }
        if (stickyOpen) pushRender()
    }

    /** Opens the pie without a swipe (home-screen shortcut), anchored at the handle, and keeps it open. */
    fun showFromShortcut() {
        val handle = global.handles.firstOrNull { it.enabled } ?: global.handles.firstOrNull() ?: return
        if (stickyOpen) closePie()
        activateHandle(handle.id)
        if (resolveItemsNeeded()) resolveItems()
        ensurePieWindow()
        engine.cancel()
        resetSticky()
        val (_, sh) = screenSize()
        val geo = buildGeometry(handle.edge, sh * handle.positionPercent / 100f)
        showPie(geo)
        enterSticky(geo, handle.edge, null)
        refreshRecents()
    }

    private fun resolveItemsNeeded() = items.isEmpty()

    private fun run(ref: ActionRef) {
        scope.launch { deps.executor.execute(ref, host) }
    }

    private fun buildGeometry(edge: Edge, touchY: Float): PieLayout {
        val (sw, sh) = screenSize()
        val st = style ?: buildStyle().also { style = it }
        return PieDimensions.anchored(settings, st, edge, touchY, sw.toFloat(), sh.toFloat(), density, 24f * density)
    }

    private fun showPie(geometry: PieLayout) {
        lastGeometry = geometry
        buildExtensions()
        pieView?.getLocationOnScreen(pieOffset)
        if (settings.slidersShown || style?.listMode == true) {
            topValue = deps.controls.readSlider(settings.topSlider)
            bottomValue = deps.controls.readSlider(settings.bottomSlider)
        }
        centerCache = CenterText.compute(service, settings, NowPlayingBridge.state.value)
        lastWrittenTop = -1
        lastWrittenBottom = -1
        applyPieBlur(((style?.windowBlurDp ?: 0f) * density).toInt())
        pieView?.visibility = View.VISIBLE
        pieHolder.animSpeed = style?.animSpeed ?: 1f
        pushRender()
        pieHolder.visible = true
        pieHolder.openToken++
    }

    private fun hidePie() {
        main.removeCallbacks(holdCheck)
        stopStepRepeat()
        applyPieBlur(0)
        pieHolder.visible = false
    }

    private fun pushRender() {
        val active = engine.phase == GestureEngine.Phase.ACTIVE
        val g = (if (active) engine.geometry else stickyGeo) ?: return
        val st = style ?: return
        val local = g.translated(-pieOffset[0].toFloat(), -pieOffset[1].toFloat())
        val ringOn = PieDimensions.ringButtonsVisible(settings, st)
        val slidersOn = PieDimensions.slidersVisible(settings, st)
        val hit = if (active) engine.hit else PieHit.None
        val holdActive = active && engine.holdActive
        val owner = if (active) engine.extOwner else stickyExt
        val holdLabel = when (hit) {
            is PieHit.Slice -> settings.slices.getOrNull(hit.index)?.hold?.takeIf { !it.isNone }
                ?.let { deps.resolver.resolve(it, settings.rings).title }

            is PieHit.Ext -> if (owner != null && extRecent.getOrNull(owner) == true) {
                extUi.getOrNull(owner)?.getOrNull(hit.index)?.let { service.getString(R.string.ext_close_app, it.label) }
            } else null

            is PieHit.ExtClose -> owner?.let { o -> extUi.getOrNull(o)?.getOrNull(hit.index)?.let { service.getString(R.string.ext_close_app, it.label) } }

            else -> null
        }
        val center = centerCache
        pieHolder.render = PieRenderState(
            geometry = local,
            items = items,
            style = st,
            ringItems = if (ringOn) ringItems else emptyList(),
            hit = hit,
            holdActive = holdActive,
            holdLabel = holdLabel,
            topSlider = if (slidersOn && settings.topSlider != com.appname.onehand.core.model.SliderTarget.NONE) SliderUi(service.getString(SliderVisuals.labelRes(settings.topSlider)), SliderVisuals.icon(settings.topSlider), topValue) else null,
            bottomSlider = if (slidersOn && settings.bottomSlider != com.appname.onehand.core.model.SliderTarget.NONE) SliderUi(service.getString(SliderVisuals.labelRes(settings.bottomSlider)), SliderVisuals.icon(settings.bottomSlider), bottomValue) else null,
            centerTitle = center.first,
            centerSubtitle = center.second,
            ringStyle = settings.ringStyle,
            drawScrim = true,
            ext = owner?.let { o -> extensionUi(o) },
            hitOwner = if (active) engine.hitExtOwner else owner,
        )
    }

    /** The extension of [owner] with the ones it grew out of, for drawing. */
    private fun extensionUi(owner: Int): ExtensionUi? {
        val items = extUi.getOrNull(owner)?.takeIf { it.isNotEmpty() } ?: return null
        val parent = if (com.appname.onehand.core.model.ExtOwner.isSub(owner)) extensionUi(com.appname.onehand.core.model.ExtOwner.parentOf(owner)) else null
        return ExtensionUi(owner, items, closable = extRecent.getOrNull(owner) == true, parent = parent)
    }

    /** Resolves what every slice's extension shows (ring items, or the recent apps). */
    private fun buildExtensions() {
        val refs = HashMap<Int, List<ActionRef>>()
        val ui = HashMap<Int, List<PieItemUi>>()
        val recent = HashMap<Int, Boolean>()
        fun add(owner: Int, tap: ActionRef) {
            val ring = if (tap.kind == ActionKind.RING) settings.ring(tap.id) else null
            if (ring == null || !ring.fans) return
            val list = if (ring.source == RingSource.RECENT_APPS) {
                deps.recents.view(deps.recents.hiddenFromList(host.activePackage() ?: host.foregroundPackage), recentsNow().count)
                    .map { ActionRef.app(it.packageName, it.activity, it.label) }
            } else {
                ring.items.take(RecentApps.MAX_ITEMS)
            }
            refs[owner] = list
            ui[owner] = list.map { r -> deps.resolver.resolve(r, settings.rings).toPieItem().withTint(0L, r, settings.customization().autoButtonColors) }
            recent[owner] = ring.source == RingSource.RECENT_APPS
        }
        settings.slices.forEachIndexed { i, s -> add(i, s.tap) }
        settings.ringButtons.forEachIndexed { i, b -> add(com.appname.onehand.core.model.ExtOwner.ring(i), b) }
        // Third level: a tile of an extension that is itself a ring fans out its own tiles one band further.
        refs.entries.toList().forEach { (owner, list) ->
            if (recent[owner] == true) return@forEach
            list.forEachIndexed { i, r -> add(com.appname.onehand.core.model.ExtOwner.sub(owner, i, list.size), r) }
        }
        extRefs = refs
        extUi = ui
        extRecent = recent
    }

    // ------------------------------------------------------------------ windows

    /** Resolves the stored lengths (dp or percent of the screen) for the display being drawn on now. */
    private fun sizes(): SizeContext {
        val (w, h) = screenSize()
        return SizeContext.of(settings, w, h, density)
    }

    private var lastDark: Boolean? = null

    /** "Night" mode changes the pie's colors at the set times without anything else touching the settings. */
    private fun refreshStyleIfScheduleFlipped() {
        if (settings.themeMode != com.appname.onehand.core.model.ThemeMode.SCHEDULE) { lastDark = null; return }
        val dark = isDark(settings, systemIsDark(service))
        if (lastDark != null && lastDark != dark) style = buildStyle()
        lastDark = dark
    }

    private fun buildStyle(): PieStyle =
        resolvePieStyle(settings.pieTheme, settings.customization(), scheme(), sizes(), settings.pieSizeDp)

    private fun scheme() = appColorScheme(service, settings, isDark(settings, systemIsDark(service)))

    private fun resolveItems() {
        val auto = settings.customization().autoButtonColors
        items = settings.slices.map { s -> deps.resolver.resolve(s.tap, settings.rings).toPieItem().withTint(s.color, s.tap, auto).copy(header = s.header) }
        ringItems = settings.ringButtons.map { b -> deps.resolver.resolve(b, settings.rings).toPieItem().withTint(0L, b, auto) }
    }

    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { wm.currentWindowMetrics.bounds }.getOrNull()?.let { return it.width() to it.height() }
        }
        val display = service.getSystemService(android.hardware.display.DisplayManager::class.java)
            ?.getDisplay(displayId)
        val point = android.graphics.Point()
        @Suppress("DEPRECATION")
        display?.getRealSize(point)
        if (point.x > 0 && point.y > 0) return point.x to point.y
        val m = ui.resources.displayMetrics
        return m.widthPixels to m.heightPixels
    }

    private fun baseParams(width: Int, height: Int, flags: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            width, height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                fitInsetsTypes = 0
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

    private fun layoutHandles() {
        val (sw, sh) = screenSize()
        val scheme = scheme()
        val sizes = sizes()
        val wanted = if (active) global.handles.filter { shown(it) } else emptyList()
        // Handles that were turned off or deleted lose their window.
        handles.keys.filter { id -> wanted.none { it.id == id } }.forEach { removeHandle(it) }
        for (h in wanted) {
            // A handle moved to the other edge needs a new window: the edge is fixed for a view.
            if (handles[h.id]?.edge?.let { it != h.edge } == true) removeHandle(h.id)
            val lay = h.layoutFor(com.appname.onehand.core.model.DisplayKey.of(sw, sh))
            val lengthPx = (sizes.edgeLengthDp(lay.lengthDp) * density).toInt().coerceIn(1, sh)
            val thicknessPx = max(1f, sizes.dp(lay.thicknessDp) * density)
            val touchWidth = max(thicknessPx * 3.6f, 22f * density).toInt()
            var y = (sh * lay.positionPercent / 100f - lengthPx / 2f).toInt().coerceIn(0, max(0, sh - lengthPx))
            val ime = imeTop
            if (settings.stayAboveKeyboard && ime != null && y + lengthPx > ime) {
                y = (ime - lengthPx - (8 * density).toInt()).coerceAtLeast(0)
            }
            val view = handles.getOrPut(h.id) {
                // Dropping something on a handle puts it on the shelf.
                EdgeHandleView(ui, h.id, h.edge, ::onHandleTouch).also { it.setOnDragListener(ShelfDrop.listener(service)) }
            }
            view.shape = h.shape
            view.color = handleColor(h, scheme)
            view.contrastOutline = h.colorMode == HandleColorMode.CONTRAST
            view.leaveToSystem = !h.swipeOpens && h.swipeToSystem
            view.thicknessPx = thicknessPx
            view.handleAlpha = h.opacity / 100f
            val lp = handleParams.getOrPut(h.id) {
                baseParams(
                    touchWidth, lengthPx,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                ).apply { gravity = Gravity.TOP or (if (h.edge == Edge.LEFT) Gravity.LEFT else Gravity.RIGHT) }
            }
            lp.width = touchWidth
            lp.height = lengthPx
            lp.x = 0
            lp.y = y
            runCatching {
                if (view.isAttachedToWindow || view.parent != null) wm.updateViewLayout(view, lp) else wm.addView(view, lp)
            }.onFailure { AppLog.log("Overlay", "Handle ${h.name} failed: ${it.message}") }
            view.refresh()
        }
        reportVisible()
    }

    private fun removeHandle(id: String) {
        val v = handles.remove(id) ?: return
        handleParams.remove(id)
        runCatching { wm.removeViewImmediate(v) }
    }

    private fun removeAllHandles() {
        handles.keys.toList().forEach { removeHandle(it) }
    }

    private fun ensurePieWindow() {
        if (pieView != null) return
        val view = ComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { PieOverlayContent(pieHolder) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        lifecycle.attach(view)
        view.setOnTouchListener { _, e -> onStickyTouch(e) }
        val lp = baseParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT }
        runCatching { wm.addView(view, lp); pieView = view; pieParams = lp }
            .onFailure { AppLog.log("Overlay", "Pie window failed: ${it.message}") }
    }

    private fun removePieWindow() {
        val v = pieView ?: return
        pieView = null
        pieParams = null
        stickyOpen = false
        stickyGeo = null
        pieHolder.render = null
        pieHolder.visible = false
        runCatching { wm.removeViewImmediate(v) }
    }

    @SuppressLint("ViewConstructor")
    private class PanelFrame(context: Context, private val onBack: () -> Unit) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                if (event.action == KeyEvent.ACTION_UP) onBack()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private fun showPanel(content: PanelContent) {
        panelHolder.content = content
        PeekBridge.peek = recentPeek
        if (panelFrame != null) return
        val frame = PanelFrame(ui) { closePanel() }
        val compose = ComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val s by themeState
                MaterialTheme(
                    colorScheme = appColorScheme(service, s, isDark(s, systemIsDark(service))),
                    typography = AppTypography,
                    shapes = AppShapes,
                ) {
                    PanelRoot(
                        holder = panelHolder,
                        controls = deps.controls,
                        apps = deps.apps,
                        recents = deps.recents,
                        foreground = host.activePackage() ?: host.foregroundPackage,
                        onCloseApp = { pkg -> closeRecent(pkg) },
                        onGrantUsage = {
                            closePanel()
                            deps.permissions.request(Requirement.USAGE_ACCESS)
                        },
                        onClose = { closePanel() },
                        onRun = { ref -> run(ref); closeIfFinal(ref) },
                        onGrantNotifications = {
                            closePanel()
                            deps.permissions.request(Requirement.NOTIFICATION_ACCESS)
                        },
                        onSnip = { result -> onSnipped(result) },
                    )
                }
            }
        }
        frame.addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        lifecycle.attach(frame)
        val lp = baseParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        runCatching { wm.addView(frame, lp); panelFrame = frame }
            .onFailure { AppLog.log("Overlay", "Panel failed: ${it.message}") }
    }

    private fun closePanel() {
        val f = panelFrame ?: return
        recentPeek.end()
        panelFrame = null
        panelHolder.content = null
        runCatching { wm.removeViewImmediate(f) }
    }
}

private val visibleByDisplay = java.util.concurrent.ConcurrentHashMap<Int, Boolean>()

private const val STEP_REPEAT_DELAY_MS = 380L
private const val STEP_REPEAT_MS = 110L

private fun <V> Map<Int, V>.getOrNull(key: Int): V? = this[key]

private const val SNIPPET_ID = "snippet_options"
