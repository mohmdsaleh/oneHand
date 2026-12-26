package com.appname.onehand.core.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.WindowManager
import com.appname.onehand.core.actions.ActionHost
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.data.ServiceStatus
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.PanelDisplay
import kotlinx.coroutines.CoroutineScope

/**
 * One [OverlayController] for the phone screen plus one for every connected external display (DeX, HDMI,
 * cast) that has a handle assigned to it. Windows such as notifications open on the screen that was used last,
 * or always on the phone or the external display, as set in the settings.
 */
class OverlayGroup(
    private val service: AccessibilityService,
    private val scope: CoroutineScope,
    private val deps: OverlayDeps,
    private val host: ActionHost,
) {
    private val displays = service.getSystemService(DisplayManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val controllers = mutableMapOf<Int, OverlayController>()
    private var lastSettings: AppSettings = AppSettings().normalized()
    private var lastActive = false
    private var lastTouched = Display.DEFAULT_DISPLAY
    /** External screens without a handle that something has been opened on. */
    private val asked = HashSet<Int>()
    private var imeTop: Int? = null

    private val default = OverlayController(service, scope, deps, host, onTouched = ::touched).also { controllers[Display.DEFAULT_DISPLAY] = it }

    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = resync()
        override fun onDisplayRemoved(displayId: Int) = resync()
        override fun onDisplayChanged(displayId: Int) = resync()
    }

    init {
        displays?.registerDisplayListener(listener, main)
    }

    private fun touched(displayId: Int) { lastTouched = displayId }

    /** Displays the app may draw on besides the phone's: on, and not private to another app. */
    private fun externalDisplays(): List<Display> =
        displays?.displays.orEmpty().filter { it.displayId != Display.DEFAULT_DISPLAY && it.isValid && it.flags and Display.FLAG_PRIVATE == 0 && it.state != Display.STATE_OFF }

    private fun uiContextFor(display: Display): Context {
        val base = service.createDisplayContext(display)
        return when {
            Build.VERSION.SDK_INT >= 34 -> runCatching { service.createWindowContext(display, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null) }.getOrNull() ?: base
            Build.VERSION.SDK_INT >= 30 -> runCatching { base.createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null) }.getOrNull() ?: base
            else -> base
        }
    }

    /** Creates or removes controllers so that exactly the external displays that have a handle assigned have one. */
    private fun resync() {
        val ext = externalDisplays()
        val keys = (listOfNotNull(displays?.getDisplay(Display.DEFAULT_DISPLAY)) + ext).map { d ->
            val pt = android.graphics.Point()
            @Suppress("DEPRECATION") d.getRealSize(pt)
            com.appname.onehand.core.model.DisplayKey.of(pt.x, pt.y)
        }
        if (ServiceStatus.state.value.let { it.displayKeys != keys || it.externalDisplays != ext.size }) {
            ServiceStatus.update { it.copy(externalDisplays = ext.size, displayKeys = keys) }
        }
        val wantsExternal = lastSettings.handles.any { it.enabled && it.display != com.appname.onehand.core.model.HandleDisplay.PHONE }
        asked.retainAll(ext.map { it.displayId }.toSet())
        val wanted = if (lastActive) ext.filter { wantsExternal || it.displayId in asked } else emptyList()
        controllers.keys.filter { it != Display.DEFAULT_DISPLAY && wanted.none { d -> d.displayId == it } }.forEach { id ->
            controllers.remove(id)?.destroy()
            AppLog.log("Display", "Removed overlays of display $id")
        }
        for (d in wanted) {
            if (controllers.containsKey(d.displayId)) continue
            val c = runCatching {
                OverlayController(service, scope, deps, host, displayId = d.displayId, ui = uiContextFor(d), onTouched = ::touched)
            }.onFailure { AppLog.log("Display", "Display ${d.displayId} failed: ${it.message}") }.getOrNull() ?: continue
            controllers[d.displayId] = c
            AppLog.log("Display", "Overlays on display ${d.displayId} (${d.name})")
            c.apply(lastSettings, lastActive)
        }
        if (lastTouched !in controllers) lastTouched = Display.DEFAULT_DISPLAY
    }

    /** The next thing opened belongs on this screen (the one being typed on). */
    fun prefer(displayId: Int) {
        if (displayId != Display.DEFAULT_DISPLAY && displayId !in controllers) {
            asked.add(displayId)
            resync()
        }
        if (displayId in controllers) lastTouched = displayId
    }

    fun apply(newSettings: AppSettings, shouldBeActive: Boolean) {
        lastSettings = newSettings.normalized()
        lastActive = shouldBeActive
        resync()
        controllers.values.forEach { it.apply(newSettings, shouldBeActive) }
    }

    /** The controller windows should open on, per the "windows open on" setting. */
    private fun target(): OverlayController {
        val external = controllers.entries.firstOrNull { it.key != Display.DEFAULT_DISPLAY }?.value
        return when (lastSettings.panelDisplay) {
            PanelDisplay.PHONE -> default
            // Chosen to open there even when no handle put anything on that screen yet.
            PanelDisplay.EXTERNAL -> external ?: externalDisplays().firstOrNull()?.let { prefer(it.displayId); controllers[it.displayId] }
                ?: controllers[lastTouched] ?: default
            PanelDisplay.ACTIVE -> controllers[lastTouched] ?: default
        }
    }

    fun showModule(id: String) = target().showModule(id)

    fun newNote(fromClipboard: Boolean) = target().newNote(fromClipboard)
    fun showAppDrawer() = target().showAppDrawer()
    fun openRing(ringId: String) = (controllers[lastTouched] ?: default).openRing(ringId)
    fun showSnippetOptions(title: String, options: List<String>, onPick: (String) -> Unit) = target().showSnippetOptions(title, options, onPick)
    fun shiftUsed() = controllers.values.forEach { if (it.keyboardShown) it.shiftUsed() }
    fun closeSnippetOptions() = controllers.values.forEach { it.closeSnippetOptions() }
    fun showButtonPanel(spec: com.appname.onehand.core.model.PanelSpec) = target().showButtonPanel(spec)
    fun toggleMousePad() = default.toggleMousePad()
    fun toggleKeyboard() = default.toggleKeyboard()
    fun showFromShortcut() = (controllers[lastTouched] ?: default).showFromShortcut()

    fun startOcr() = target().startOcr()
    fun shelfScreenshot() = target().shelfScreenshot()
    fun startSnip() = target().startSnip()
    fun startLongShot() = default.startLongShot()
    fun openDrawings() = target().openDrawings()
    fun toggleCollect() = default.toggleCollect()
    fun startScreenSearch() = target().startScreenSearch()
    fun toggleQuickBrowser() = target().toggleQuickBrowser()
    fun showBarTool(tool: com.appname.onehand.core.data.ServiceStatus.BarTool?) = default.showBarTool(tool)
    fun toggleGuideRecording() = default.toggleGuideRecording()
    fun openEditor() = target().openEditor()
    val wantsCopies: Boolean get() = controllers.values.any { it.wantsCopies }
    fun copyDetected() = (controllers.values.firstOrNull { it.wantsCopies } ?: default).copyDetected()
    fun annotate(picture: android.graphics.Bitmap) = target().annotate(picture)
    fun hidePins(hidden: Boolean) = controllers.values.forEach { it.hidePins(hidden) }
    fun closeSticky() = controllers.values.forEach { it.closeSticky() }
    fun closeFloatingWindows() = controllers.values.forEach { it.closeFloatingWindows() }
    fun setPinsLocked(locked: Boolean) = controllers.values.forEach { it.setPinsLocked(locked) }
    fun rebuild() = controllers.values.forEach { it.rebuild() }
    fun verify(): Boolean = controllers.values.map { it.verify() }.all { it }
    fun onConfigurationChanged() = controllers.values.forEach { it.onConfigurationChanged() }

    /** The keyboard shows on the phone's screen only. */
    fun setImeTop(top: Int?) {
        imeTop = top
        default.setImeTop(top)
    }

    fun destroy() {
        displays?.unregisterDisplayListener(listener)
        controllers.values.forEach { it.destroy() }
        controllers.clear()
        ServiceStatus.update { it.copy(externalDisplays = 0) }
    }
}
