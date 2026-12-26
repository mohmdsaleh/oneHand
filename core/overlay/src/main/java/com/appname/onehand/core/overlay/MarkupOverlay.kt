package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.InsertPhoto
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.SquareFoot
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.AlignVerticalTop
import androidx.compose.material.icons.rounded.AlignVerticalCenter
import androidx.compose.material.icons.rounded.AlignVerticalBottom
import androidx.compose.material.icons.rounded.AlignHorizontalRight
import androidx.compose.material.icons.rounded.AlignHorizontalLeft
import androidx.compose.material.icons.rounded.AlignHorizontalCenter
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LineStyle
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.Button
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.appname.onehand.core.actions.OcrEngine
import com.appname.onehand.core.model.MarkAlign
import com.appname.onehand.core.model.Sensitive
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.model.MarkTool
import androidx.compose.runtime.rememberUpdatedState
import com.appname.onehand.core.model.MostUsed

/**
 * The picture editor, drawn over the screen you are on: the picture stays where it was and the tools float
 * around it. Pens, shapes, arrows, text, numbering, hiding, spotlight, crop.
 */
internal class MarkupOverlay(
    private val ui: Context,
    private val service: Context,
    private val wm: WindowManager,
    private val scheme: () -> ColorScheme,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val lifecycle: OverlayLifecycleOwner,
    private val onPin: (Bitmap) -> Unit,
    private val onReadText: (Bitmap) -> Unit,
    /** Lets a color be taken from anywhere on the screen. */
    private val onScreenColor: ((Int?) -> Unit) -> Unit,
    private val onClosed: () -> Unit,
    private val onRecord: () -> Unit,
) {
    private var frame: FrameLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var editor: MarkupView? = null

    /** Set while the editor changes a picture that already lives somewhere (a pin): the check mark hands it back. */
    private var replace: ((Bitmap) -> Unit)? = null

    /** Words are being typed on the picture, with the keyboard open. */
    private var typing by mutableStateOf(false)
    private var confirmingClose by mutableStateOf(false)
    private var guideOpen by mutableStateOf(false)
    /** The step of the guide being drawn on; what is drawn goes back into it. */
    private var stepFile by mutableStateOf<String?>(null)
    /** The saved drawing behind each picture, so saving again replaces it. */
    private val drawingIds = HashMap<MarkupView, String>()
    /** The pictures being worked on; [editor] is the one in front. */
    private val pages = mutableStateListOf<MarkupView>()
    private var page by mutableStateOf(0)

    val isOpen: Boolean get() = frame != null

    /** [home] is where the picture is on the screen right now. */
    fun open(picture: Bitmap, home: RectF?, replace: ((Bitmap) -> Unit)? = null) {
        remove()
        this.replace = replace
        typing = false
        confirmingClose = false
        guideOpen = false
        stepFile = null
        toolStyles = MarkStore.toolStyles(service)
        val view = newView(picture)
        view.home = home
        drawingIds.clear()
        pages.clear()
        pages.add(view)
        page = 0
        editor = view
        val container = object : FrameLayout(ui) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) when {
                        guideOpen -> closeGuide()
                        typing -> editor?.endText(true)
                        else -> requestClose()
                    }
                    return true
                }
                return super.dispatchKeyEvent(event) || shortcut(event)
            }

            override fun dispatchGenericMotionEvent(event: android.view.MotionEvent): Boolean {
                val view = editor
                if (event.actionMasked == android.view.MotionEvent.ACTION_SCROLL && view != null && view.isShown) {
                    val at = IntArray(2)
                    view.getLocationOnScreen(at)
                    val x = event.rawX - at[0]
                    val y = event.rawY - at[1]
                    // Over the picture the wheel zooms; over the tools it scrolls them.
                    if (x >= 0 && y >= 0 && x < view.width && y < view.height) {
                        view.wheel(x, y, event.getAxisValue(android.view.MotionEvent.AXIS_VSCROLL))
                        return true
                    }
                }
                return super.dispatchGenericMotionEvent(event)
            }
        }
        val compose = ComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { pages.getOrNull(page)?.let { Editor(it) } } }
        }
        container.addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        lifecycle.attach(container)
        val p = params(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply { gravity = android.view.Gravity.TOP or android.view.Gravity.LEFT }
        runCatching { wm.addView(container, p); frame = container; lp = p }
            .onFailure { AppLog.log("Markup", "Editor failed: ${it.message}") }
    }

    /** Keys of a hardware keyboard: the usual ones for undo and delete, and a letter for each tool. */
    private fun shortcut(event: KeyEvent): Boolean {
        val view = editor ?: return false
        if (typing || guideOpen || event.action != KeyEvent.ACTION_DOWN) return false
        val ctrl = event.isCtrlPressed
        val tool = if (ctrl) null else when (event.keyCode) {
            KeyEvent.KEYCODE_V -> MarkTool.SELECT
            KeyEvent.KEYCODE_P -> MarkTool.PEN
            KeyEvent.KEYCODE_H -> MarkTool.MARKER
            KeyEvent.KEYCODE_L -> MarkTool.LINE
            KeyEvent.KEYCODE_A -> MarkTool.ARROW
            KeyEvent.KEYCODE_R -> MarkTool.RECT
            KeyEvent.KEYCODE_O -> MarkTool.OVAL
            KeyEvent.KEYCODE_T -> MarkTool.TEXT
            KeyEvent.KEYCODE_N -> MarkTool.NUMBER
            KeyEvent.KEYCODE_E -> MarkTool.ERASER
            KeyEvent.KEYCODE_B -> MarkTool.BLUR
            KeyEvent.KEYCODE_C -> MarkTool.CROP
            else -> null
        }
        when {
            tool != null -> view.tool = tool
            event.keyCode == KeyEvent.KEYCODE_ESCAPE -> requestClose()
            ctrl && event.keyCode == KeyEvent.KEYCODE_Z -> if (event.isShiftPressed) view.redo() else view.undo()
            ctrl && event.keyCode == KeyEvent.KEYCODE_Y -> view.redo()
            ctrl && event.keyCode == KeyEvent.KEYCODE_D -> view.duplicateSelected()
            ctrl && event.keyCode == KeyEvent.KEYCODE_0 -> view.fit()
            event.keyCode == KeyEvent.KEYCODE_FORWARD_DEL || event.keyCode == KeyEvent.KEYCODE_DEL -> view.deleteSelected()
            !ctrl && event.keyCode == KeyEvent.KEYCODE_I -> view.picking = !view.picking
            event.keyCode == KeyEvent.KEYCODE_PLUS || event.keyCode == KeyEvent.KEYCODE_EQUALS -> view.weight = (view.shownWeight + 1f).coerceAtMost(60f)
            event.keyCode == KeyEvent.KEYCODE_MINUS -> view.weight = (view.shownWeight - 1f).coerceAtLeast(1f)
            else -> return false
        }
        view.onChange?.invoke()
        return true
    }

    /** The editor steps aside while a color is touched somewhere on the screen. */
    private fun fromScreen(view: MarkupView) {
        val window = frame ?: return
        window.visibility = android.view.View.GONE
        onScreenColor { color ->
            window.visibility = android.view.View.VISIBLE
            if (color != null && editor === view) {
                view.color = color
                MarkStore.addRecentColor(service, color)
                view.onChange?.invoke()
            }
        }
    }

    private var toolStyles: MutableMap<MarkTool, com.appname.onehand.core.model.MarkStyle> = HashMap()

    private fun newView(picture: Bitmap) = MarkupView(ui, picture).also { view ->
        view.toolStyles = toolStyles
        view.recallStyle()
        view.ringTools = {
            MostUsed.top(MarkStore.usage(service, "tool").mapNotNull { (name, n) -> MarkTool.entries.firstOrNull { it.name == name }?.let { it to n } }.toMap(), USUAL_TOOLS, 6)
        }
        view.ringColors = {
            MostUsed.top(MarkStore.usage(service, "color").mapNotNull { (name, n) -> name.toIntOrNull()?.let { it to n } }.toMap(), USUAL_COLORS, 6)
        }
        view.onUsed = { tool, color ->
            MarkStore.countUse(service, "tool", tool.name)
            MarkStore.countUse(service, "color", color.toString())
        }
        view.stampLoader = { MarkStore.stamp(service, it) }
        val loaded = HashMap<String, Bitmap?>()
        view.pictureLoader = { loaded.getOrPut(it) { MarkStore.overlay(service, it) } }
        view.onTyping = { resizeForKeyboard(it) }
    }

    private fun insertPicture(view: MarkupView, picture: Bitmap) {
        val name = MarkStore.addOverlay(service, picture)
        if (name == null) Toast.makeText(service, R.string.snip_failed, Toast.LENGTH_SHORT).show()
        else view.addPicture(name, picture.width, picture.height)
    }

    private fun addStep(picture: Bitmap) {
        val number = GuideStore.add(service, picture)
        val message = if (number == 0) ui.getString(R.string.guide_full) else ui.getString(R.string.guide_added, number)
        Toast.makeText(service, message, Toast.LENGTH_SHORT).show()
    }

    private fun keepStep() {
        val file = stepFile ?: return
        val view = editor ?: return
        view.endText(true)
        if (view.canUndo) GuideStore.setImage(service, file, view.export())
    }

    /** The list of steps over the editor. */
    fun showGuide(showing: String? = null) {
        keepStep()
        if (showing != null) stepFile = showing
        guideOpen = true
    }

    private fun closeGuide() {
        guideOpen = false
        resizeWindow(false)
        // A removed step is no longer the one being drawn on.
        if (stepFile != null && GuideStore.load(service).steps.none { it.file == stepFile }) stepFile = null
    }

    private fun drawStep(file: String) {
        val picture = GuideStore.image(service, file) ?: return
        // Unsaved work on other pictures is kept as drawings; a step keeps its own.
        keepStep()
        if (stepFile == null) pages.toList().forEach { if (it.canUndo) saveDrawing(it) }
        val view = newView(picture)
        pages.clear()
        pages.add(view)
        page = 0
        editor = view
        stepFile = file
        closeGuide()
    }

    private fun exportGuide(format: GuideFormat, save: Boolean) {
        val guide = GuideStore.load(service)
        val title = guide.title.ifBlank { name() }
        closeGuide()
        // The guide is kept; only the editor steps aside.
        when (format) {
            GuideFormat.PDF -> produce("application/pdf", save) { Exporter.guidePdf(service, guide, title) }
            GuideFormat.IMAGE -> produce("image/png", save) { Exporter.guideImage(service, guide, title) }
            GuideFormat.GIF -> produce("image/gif", save) { Exporter.guideGif(service, guide, title) }
        }
    }

    private fun show(index: Int) {
        val next = pages.getOrNull(index) ?: return
        page = index
        editor = next
    }

    /** Another picture to work on beside the ones already open, with the same pen. */
    private fun addPage(picture: Bitmap) {
        val from = editor ?: return
        if (pages.size >= MAX_PAGES) {
            Toast.makeText(service, R.string.pages_full, Toast.LENGTH_SHORT).show()
            return
        }
        val view = newView(picture)
        view.tool = from.tool
        view.color = from.color
        view.weight = from.weight
        pages.add(view)
        show(pages.lastIndex)
    }

    private fun removePage() {
        if (pages.size < 2) return
        // Drawings on a page that is taken out are not lost.
        editor?.let { if (it.canUndo) saveDrawing(it) }
        pages.removeAt(page)
        show(page.coerceAtMost(pages.lastIndex))
    }

    /** What leaves the editor: the drawing, with the watermark and signature when those are on. */
    private fun output(view: MarkupView): Bitmap = MarkStore.branded(service, view.export())

    private fun name() = "OneHand-" + java.text.SimpleDateFormat("MMdd-HHmm", java.util.Locale.US).format(java.util.Date())

    /** Makes a file in the background, then shares it or lets the user choose where to save it. */
    private fun produce(mime: String, save: Boolean, make: () -> java.io.File?) {
        Toast.makeText(service, R.string.markup_working, Toast.LENGTH_SHORT).show()
        val app = service.applicationContext
        Thread {
            val file = make()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                when {
                    file == null -> Toast.makeText(app, R.string.snip_failed, Toast.LENGTH_SHORT).show()
                    save -> {
                        // The file chooser is an ordinary screen under this window.
                        EditorBridge.hide = { hidden -> frame?.visibility = if (hidden) android.view.View.GONE else android.view.View.VISIBLE }
                        EditorBridge.save(app, file, mime)
                    }
                    else -> { close(); Exporter.share(app, file, mime) }
                }
            }
        }.start()
    }

    private fun shareSteps(view: MarkupView) {
        if (view.marks.none { !it.hidden }) {
            Toast.makeText(service, R.string.gif_nothing, Toast.LENGTH_SHORT).show()
            return
        }
        val frames = view.steps()
        val title = name()
        produce("image/gif", save = false) { Exporter.gif(service, frames, title) }
    }

    private var reading = false

    /** The highlighter and the text replacer need to know where the words are. */
    private suspend fun readText(view: MarkupView) {
        if (reading || view.textLines != null) return
        reading = true
        Toast.makeText(service, R.string.markup_reading, Toast.LENGTH_SHORT).show()
        val base = view.base
        val lines = OcrEngine(service).words(base).getOrNull()
        reading = false
        if (lines == null) {
            Toast.makeText(service, R.string.snip_failed, Toast.LENGTH_SHORT).show()
            return
        }
        view.setText(
            base,
            lines.map { line -> line.map { com.appname.onehand.core.model.SelBox(it.box.left.toFloat(), it.box.top.toFloat(), it.box.right.toFloat(), it.box.bottom.toFloat()) } },
            lines.map { line -> line.map { it.text } },
        )
        Toast.makeText(service, R.string.markup_read_done, Toast.LENGTH_SHORT).show()
    }

    private var listDrawings = false

    /** Opens the newest saved drawing with the list of the others showing. */
    fun openSaved(): Boolean {
        val id = MarkStore.drawings(service).firstOrNull() ?: return false
        listDrawings = true
        return load(id)
    }

    private fun load(id: String): Boolean {
        val (base, marks) = MarkStore.drawing(service, id) ?: return false
        // Unsaved work is kept as a drawing of its own before another one takes its place.
        pages.toList().forEach { if (it.canUndo) saveDrawing(it) }
        open(base, null)
        val view = editor ?: return false
        view.load(marks)
        drawingIds[view] = id
        return isOpen
    }

    private fun saveDrawing(view: MarkupView) {
        val id = MarkStore.saveDrawing(service, drawingIds[view], view.base, view.marks)
        if (id != null) drawingIds[view] = id
        Toast.makeText(service, if (id != null) R.string.markup_saved_editable else R.string.snip_failed, Toast.LENGTH_SHORT).show()
    }

    /** The phone's picture chooser is an ordinary screen, so the editor steps aside while it is open. */
    private fun pickFromPhone(view: MarkupView, use: (Bitmap) -> Unit) {
        OverlayBridge.picked = { if (editor === view) use(it) }
        OverlayBridge.pickClosed = {
            frame?.visibility = android.view.View.VISIBLE
            OverlayBridge.picked = null
            OverlayBridge.pickClosed = null
        }
        frame?.visibility = android.view.View.GONE
        val waiting = frame
        waiting?.postDelayed({ if (frame === waiting) waiting?.visibility = android.view.View.VISIBLE }, 90_000)
        val intent = android.content.Intent(service, PickPictureActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { service.startActivity(intent) }.isFailure) OverlayBridge.pickClosed?.invoke()
    }

    /** Reads the words on the picture and covers what looks like an address or a long number. */
    private suspend fun redact(view: MarkupView) {
        Toast.makeText(service, R.string.markup_redact_working, Toast.LENGTH_SHORT).show()
        val lines = OcrEngine(service).words(view.base).getOrNull()
        if (editor !== view) return
        if (lines == null) {
            Toast.makeText(service, R.string.snip_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val areas = lines.flatMap { line -> Sensitive.words(line.map { it.text }).map { line[it].box } }
        view.cover(areas)
        val message = if (areas.isEmpty()) ui.getString(R.string.markup_redact_none) else ui.getString(R.string.markup_redact_done, areas.size)
        Toast.makeText(service, message, Toast.LENGTH_LONG).show()
    }

    fun close() {
        if (remove()) onClosed()
    }

    private fun remove(): Boolean {
        val f = frame ?: return false
        keepStep()
        stepFile = null
        guideOpen = false
        editor?.rememberStyle()
        MarkStore.saveToolStyles(service, toolStyles)
        frame = null
        lp = null
        editor = null
        pages.clear()
        drawingIds.clear()
        runCatching { wm.removeViewImmediate(f) }
        return true
    }

    private fun requestClose() {
        // What is drawn on a step of the guide goes back into it, so there is nothing to lose.
        if (stepFile == null && pages.any { it.canUndo }) confirmingClose = true else close()
    }

    /** The keyboard is drawn under overlay windows, so the editor takes only the top half while text is typed. */
    private fun resizeForKeyboard(on: Boolean) {
        typing = on
        resizeWindow(on)
    }

    private fun resizeWindow(half: Boolean) {
        val f = frame ?: return
        val p = lp ?: return
        p.height = if (half) (ui.resources.displayMetrics.heightPixels * 0.52f).toInt() else ViewGroup.LayoutParams.MATCH_PARENT
        runCatching { wm.updateViewLayout(f, p) }
    }

    private fun systemBar(name: String): Int {
        val id = ui.resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) ui.resources.getDimensionPixelSize(id) else 0
    }

    private fun finishPlain(use: (Bitmap) -> Unit) {
        val out = editor?.export() ?: return
        close()
        use(out)
    }

    private fun finishWith(use: (Bitmap) -> Unit) {
        val out = editor?.let { output(it) } ?: return
        close()
        use(out)
    }

    @Composable
    private fun Editor(view: MarkupView) {
        var version by remember { mutableStateOf(0) }
        var palette by remember { mutableStateOf(false) }
        var more by remember { mutableStateOf(false) }
        var folded by remember { mutableStateOf(false) }
        var join by remember { mutableStateOf(false) }
        var drawings by remember { mutableStateOf(listDrawings.also { listDrawings = false }) }
        var stampsChanged by remember { mutableStateOf(0) }
        var layers by remember { mutableStateOf(false) }
        var frames by remember { mutableStateOf(false) }
        var branding by remember { mutableStateOf(false) }
        var adding by remember { mutableStateOf(false) }
        var inserting by remember { mutableStateOf(false) }
        fun only(open: () -> Unit) { join = false; drawings = false; layers = false; frames = false; branding = false; adding = false; inserting = false; more = false; open() }
        val scope = rememberCoroutineScope()
        view.onNeedText = { scope.launch { readText(view) } }
        view.onChange = { version++ }
        val density = ui.resources.displayMetrics.density
        val top = systemBar("status_bar_height") / density
        val bottom = systemBar("navigation_bar_height") / density

        fun refresh() { version++ }

        if (guideOpen) {
            GuidePanel(service, onTyping = { resizeWindow(it) }, onDraw = { drawStep(it) }, onExport = ::exportGuide, onRecord = { close(); onRecord() }, onClose = { closeGuide() })
            return
        }

        Box(Modifier.fillMaxSize()) {
            // Each picture has its own surface; it may still sit in the holder that showed it before.
            key(view) { AndroidView(factory = { (view.parent as? ViewGroup)?.removeView(view); view }, modifier = Modifier.fillMaxSize()) }

            // Everything done to the drawing and with the result, under the status bar.
            if (!typing) Column(Modifier.align(Alignment.TopCenter).padding(top = (top + 6).dp, start = 6.dp, end = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Bar {
                    check(version >= 0)
                    IconAct(Icons.Rounded.Close, R.string.snip_close) { requestClose() }
                    IconAct(Icons.Rounded.Undo, R.string.snip_undo, enabled = view.canUndo) { view.undo() }
                    IconAct(Icons.Rounded.Redo, R.string.markup_redo, enabled = view.canRedo) { view.redo() }
                    IconAct(Icons.Rounded.FitScreen, R.string.markup_fit) { view.reset() }
                    IconAct(Icons.Rounded.MoreHoriz, R.string.shelf_more, selected = more) { more = !more }
                    IconAct(Icons.Rounded.Check, R.string.snip_done, selected = true) {
                        val back = replace
                        if (back != null) finishPlain(back) else finishWith { SnipImages.copy(service, it) }
                    }
                }
                if (stepFile != null) Bar {
                    TextButton(onClick = { showGuide() }) { Text(stringResource(R.string.guide_back)) }
                }
                if (pages.size > 1) PageBar(
                    page, pages.size,
                    onPage = { show(it) },
                    onRemove = { removePage() },
                    onPdfShare = { val all = pages.map { output(it) }; val title = name(); produce("application/pdf", false) { Exporter.picturesPdf(service, all, title) } },
                    onPdfSave = { val all = pages.map { output(it) }; val title = name(); produce("application/pdf", true) { Exporter.picturesPdf(service, all, title) } },
                    onShare = { val all = pages.map { output(it) }; close(); SnipImages.share(service, all) },
                )
                if (more) Bar {
                    IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy) { SnipImages.copy(service, output(view)) }
                    IconAct(Icons.Rounded.Share, R.string.snip_share) { finishWith { SnipImages.share(service, listOf(it)) } }
                    IconAct(Icons.Rounded.SaveAlt, R.string.snip_save) { SnipImages.save(service, output(view)) }
                    IconAct(Icons.Rounded.Inventory2, R.string.snip_to_shelf) { keep(output(view)) }
                    IconAct(Icons.Rounded.PushPin, R.string.snip_pin) { finishPlain(onPin) }
                    IconAct(Icons.Rounded.DocumentScanner, R.string.snip_text) { finishPlain(onReadText) }
                    IconAct(Icons.Rounded.RotateRight, R.string.markup_rotate) { view.rotate() }
                    IconAct(Icons.Rounded.DeleteSweep, R.string.markup_clear) { view.clearAll() }
                    IconAct(Icons.Rounded.PrivacyTip, R.string.markup_redact) { more = false; scope.launch { redact(view) } }
                    IconAct(Icons.Rounded.Save, R.string.markup_save_editable) { saveDrawing(view) }
                }
                if (more) Bar {
                    IconAct(Icons.Rounded.Layers, R.string.layers_title) { only { layers = true } }
                    IconAct(Icons.Rounded.Wallpaper, R.string.markup_border) { only { frames = true } }
                    IconAct(Icons.Rounded.Verified, R.string.brand_title) { only { branding = true } }
                    IconAct(Icons.Rounded.Gif, R.string.gif_title) { more = false; shareSteps(view) }
                    IconAct(Icons.Rounded.PostAdd, R.string.pages_add) { only { adding = true } }
                    IconAct(Icons.Rounded.AddPhotoAlternate, R.string.markup_join) { only { join = true } }
                    IconAct(Icons.Rounded.FolderOpen, R.string.markup_drawings) { only { drawings = true } }
                }
                if (more) Bar {
                    IconAct(Icons.Rounded.InsertPhoto, R.string.markup_insert_picture) { only { inserting = true } }
                    IconAct(Icons.Rounded.PlaylistAdd, R.string.guide_add) { more = false; addStep(output(view)) }
                    IconAct(Icons.Rounded.FormatListNumbered, R.string.guide_open) { more = false; showGuide() }
                }
                if (inserting) NewPagePanel(
                    service,
                    onFromPhone = { inserting = false; pickFromPhone(view) { insertPicture(view, it) } },
                    title = R.string.markup_insert_picture,
                    onPick = { picture -> inserting = false; insertPicture(view, picture) },
                )
                if (layers) LayersPanel(view, version, name = { m ->
                    stringResource(TOOLS.firstOrNull { it.first == m.tool }?.third ?: if (m.tool == MarkTool.PICTURE) R.string.markup_insert_picture else R.string.markup_highlight)
                }) { refresh() }
                if (frames) FramePanel { style -> frames = false; view.addFrame(style) }
                if (branding) BrandPanel(service)
                if (adding) NewPagePanel(
                    service,
                    onFromPhone = { adding = false; pickFromPhone(view) { addPage(it) } },
                    onPick = { picture -> adding = false; addPage(picture) },
                )
                // Tapping the screen away from a panel is drawing; a small button closes what is open.
                if (layers || frames || branding || adding || inserting || join || drawings) Bar {
                    IconAct(Icons.Rounded.Close, R.string.snip_done, size = 30) { only {} }
                }
                if (view.tool == MarkTool.SELECT || view.selection.isNotEmpty()) Bar {
                    check(version >= 0)
                    IconAct(Icons.Rounded.SelectAll, R.string.markup_multi, selected = view.multi) { view.multi = !view.multi; refresh() }
                    val count = view.selection.size
                    if (count > 0) {
                        IconAct(Icons.Rounded.FilterNone, R.string.markup_duplicate) { view.duplicateSelected() }
                        IconAct(Icons.Rounded.Delete, R.string.shelf_delete) { view.deleteSelected() }
                        IconAct(Icons.Rounded.FlipToFront, R.string.snip_front) { view.reorder(front = true) }
                        IconAct(Icons.Rounded.FlipToBack, R.string.snip_back) { view.reorder(front = false) }
                        IconAct(if (view.anyLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, R.string.snip_lock, selected = view.anyLocked) { view.toggleLock() }
                        IconAct(Icons.Rounded.BookmarkAdd, R.string.markup_save_stamp) {
                            val picture = view.selectionPicture()
                            if (picture != null && MarkStore.addStamp(service, picture) != null) {
                                stampsChanged++
                                Toast.makeText(service, R.string.markup_stamp_saved, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    if (count > 1) {
                        ALIGN.forEach { (how, icon, label) -> IconAct(icon, label) { view.align(how) } }
                    }
                }
                if (join) JoinPanel(
                    service,
                    onFromPhone = { beside -> join = false; pickFromPhone(view) { view.join(it, beside) } },
                    onPick = { picture, beside -> join = false; view.join(picture, beside) },
                )
                if (drawings) DrawingsPanel(service) { id -> drawings = false; load(id) }
                if (confirmingClose) Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.padding(top = 6.dp)) {
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.markup_discard), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { close() }) { Text(stringResource(R.string.markup_discard_yes)) }
                        TextButton(onClick = { confirmingClose = false }) { Text(stringResource(R.string.ocr_cancel)) }
                    }
                }
            }

            if (typing) {
                TypingPanel(view, version, Modifier.align(Alignment.BottomCenter), ::refresh)
            } else {
                Surface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } },
                ) {
                    check(version >= 0)
                    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = (bottom + 4).dp)) {
                        // What can be done with the shape just drawn or the measure picked.
                        if (view.canEditTable) Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = { view.tableSize(1, 0); refresh() }) { Text(stringResource(R.string.table_row_add)) }
                            TextButton(onClick = { view.tableSize(-1, 0); refresh() }) { Text(stringResource(R.string.table_row_remove)) }
                            TextButton(onClick = { view.tableSize(0, 1); refresh() }) { Text(stringResource(R.string.table_column_add)) }
                            TextButton(onClick = { view.tableSize(0, -1); refresh() }) { Text(stringResource(R.string.table_column_remove)) }
                        }
                        if (view.canReshape || view.canTypeValue) Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (view.canReshape) RESHAPE.forEach { (t, icon, label) -> IconAct(icon, label, size = 36) { view.reshape(t); refresh() } }
                            if (view.canTypeValue) TextButton(onClick = { view.typeValue() }) { Text(stringResource(R.string.markup_type_value)) }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconAct(if (folded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, R.string.shelf_collapse, size = 34) { folded = !folded }
                            SizeSlider(view, version, ::refresh, Modifier.weight(1f))
                            Box(
                                Modifier.padding(horizontal = 4.dp).size(34.dp)
                                    .background(Color(view.shownColor), CircleShape)
                                    .border(if (palette) 3.dp else 1.dp, if (palette) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                    .clickable { palette = !palette },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Palette, stringResource(R.string.markup_more_colors), Modifier.size(18.dp), tint = if (Color(view.shownColor).luminance() > 0.5f) Color.Black else Color.White) }
                        }
                        if (!folded) {
                            if (palette) ColorPicker(view, version, ::refresh) { MarkStore.addRecentColor(service, it); refresh() }
                            ColorRow(view, version, ::refresh) {
                                IconAct(Icons.Rounded.Colorize, R.string.markup_pick_color, selected = view.picking, size = 36) { view.picking = !view.picking; refresh() }
                                IconAct(Icons.Rounded.Monitor, R.string.quick_pick_screen, size = 36) { fromScreen(view) }
                                IconAct(Icons.Rounded.FormatColorFill, R.string.markup_fill, selected = view.filled, size = 36) { view.filled = !view.filled; refresh() }
                                IconAct(Icons.Rounded.LineStyle, R.string.markup_dashed, selected = view.dashed, size = 36) { view.dashed = !view.dashed; refresh() }
                                IconAct(Icons.Rounded.Straighten, R.string.markup_ruler, selected = view.snap, size = 36) {
                                    view.snap = !view.snap
                                    refresh()
                                    if (view.snap) Toast.makeText(service, R.string.markup_ruler_hint, Toast.LENGTH_LONG).show()
                                }
                                IconAct(Icons.Rounded.AutoAwesome, R.string.markup_smart, selected = view.smartShapes, size = 36) {
                                    view.smartShapes = !view.smartShapes
                                    refresh()
                                    if (view.smartShapes) Toast.makeText(service, R.string.markup_smart_hint, Toast.LENGTH_LONG).show()
                                }
                            }
                            StyleStrip(service, view, icons = { s -> TOOLS.firstOrNull { it.first == s.tool }?.second ?: Icons.Rounded.Edit }) { refresh() }
                            val words = view.tool in WORDY || view.marks.getOrNull(view.selected)?.tool in WORDY
                            if (words) TextStyleStrip(view) { refresh() }
                            if (view.tool == MarkTool.SPOTLIGHT) Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconAct(Icons.Rounded.CropSquare, R.string.snip_frame, selected = !view.filled, size = 34) { view.filled = false; refresh() }
                                IconAct(Icons.Rounded.RadioButtonUnchecked, R.string.markup_oval, selected = view.filled, size = 34) { view.filled = true; refresh() }
                                Text(stringResource(R.string.spotlight_hint), style = MaterialTheme.typography.labelSmall)
                            }
                            if (view.tool == MarkTool.STAMP) StampStrip(service, view, stampsChanged) { refresh() }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
                            TOOLS.forEach { (t, icon, label) ->
                                IconAct(icon, label, selected = view.tool == t, size = 42) {
                                    view.tool = t
                                    refresh()
                                    if (t == MarkTool.TEXT_MARK || t == MarkTool.REPLACE) scope.launch { readText(view) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** The controls while words are typed on the picture itself; the field that takes the keys cannot be seen. */
    @Composable
    private fun TypingPanel(view: MarkupView, version: Int, modifier: Modifier, onChanged: () -> Unit) {
        var words by remember(view, view.typingSerial) {
            val now = view.typedText.orEmpty()
            mutableStateOf(TextFieldValue(now, TextRange(now.length)))
        }
        val focus = remember { FocusRequester() }
        val host = LocalView.current
        val scope = rememberCoroutineScope()
        fun keyboard() {
            runCatching { focus.requestFocus() }
            service.getSystemService(InputMethodManager::class.java)?.showSoftInput(host, 0)
        }
        LaunchedEffect(view.typingSerial) {
            kotlinx.coroutines.delay(150)
            runCatching { focus.requestFocus() }
            kotlinx.coroutines.delay(200)
            keyboard()
        }
        Surface(shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                BasicTextField(
                    value = words,
                    onValueChange = { words = it; view.typeText(it.text, it.selection.end) },
                    modifier = Modifier.size(1.dp).focusRequester(focus),
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = Color.Transparent),
                    cursorBrush = SolidColor(Color.Transparent),
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconAct(Icons.Rounded.Close, R.string.ocr_cancel, size = 36) { view.endText(false) }
                    IconAct(Icons.Rounded.Keyboard, R.string.markup_keyboard, size = 36) { scope.launch { keyboard() } }
                    SizeSlider(view, version, onChanged, Modifier.weight(1f))
                    IconAct(Icons.Rounded.Check, R.string.snip_done, selected = true, size = 40) { view.endText(true) }
                }
                PhraseRow(words.text) { phrase ->
                    val from = words.selection.min
                    val next = words.text.replaceRange(from, words.selection.max, phrase)
                    words = TextFieldValue(next, TextRange(from + phrase.length))
                    view.typeText(next, from + phrase.length)
                }
                ColorRow(view, version, onChanged)
                TextStyleStrip(view, onChanged)
            }
        }
    }

    /** Ready words: a tap puts one in, a long press removes it, and the plus keeps what was typed. */
    @Composable
    private fun PhraseRow(typed: String, onPick: (String) -> Unit) {
        val usual = listOf(stringResource(R.string.phrase_here), stringResource(R.string.phrase_important), stringResource(R.string.phrase_wrong), stringResource(R.string.phrase_correct))
        var phrases by remember { mutableStateOf(MarkStore.phrases(service, usual)) }
        fun keep(next: List<String>) {
            phrases = next
            MarkStore.savePhrases(service, next)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val fresh = typed.trim().replace('\n', ' ')
            if (fresh.isNotEmpty() && fresh.length <= 40 && fresh !in phrases) {
                Chip("＋", highlighted = true, onClick = { keep(listOf(fresh) + phrases.take(19)) })
            }
            phrases.forEach { phrase ->
                Chip(phrase, onClick = { onPick(phrase) }, onLongClick = {
                    keep(phrases - phrase)
                    Toast.makeText(service, R.string.phrase_removed, Toast.LENGTH_SHORT).show()
                })
            }
        }
    }

    @Composable
    private fun Chip(label: String, highlighted: Boolean = false, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
        val click by rememberUpdatedState(onClick)
        val hold by rememberUpdatedState(onLongClick)
        Surface(
            shape = CircleShape,
            color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.pointerInput(label) { detectTapGestures(onTap = { click() }, onLongPress = { hold?.invoke() }) },
        ) { Text(label, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge) }
    }

    /** Colours picked lately first, then the ready ones. */
    @Composable
    private fun ColorRow(view: MarkupView, version: Int, onChanged: () -> Unit, leading: @Composable () -> Unit = {}) {
        val recent = if (version >= 0) MarkStore.recentColors(service) else emptyList()
        val current = view.shownColor or (0xFF shl 24)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            (recent + COLORS.filter { it !in recent }).forEach { c ->
                Box(
                    Modifier.size(34.dp).background(Color(c), CircleShape)
                        .border(if (c == current) 3.dp else 1.dp, if (c == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { view.color = c; onChanged() },
                )
            }
        }
    }

    @Composable
    private fun Bar(content: @Composable () -> Unit) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp, modifier = Modifier.padding(top = 4.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) { content() }
        }
    }

    private fun keep(bitmap: Bitmap) {
        val app = service.applicationContext
        Thread {
            val ok = ShelfStore.addBitmap(app, bitmap)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(app, if (ok) R.string.shelf_added else R.string.shelf_add_failed, Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private companion object {
        const val MAX_PAGES = 8

        val WORDY = setOf(MarkTool.TEXT, MarkTool.CALLOUT, MarkTool.BUBBLE)

        val RESHAPE = listOf(
            Triple(MarkTool.PEN, Icons.Rounded.Edit, R.string.snip_pen),
            Triple(MarkTool.RECT, Icons.Rounded.CropSquare, R.string.snip_frame),
            Triple(MarkTool.OVAL, Icons.Rounded.RadioButtonUnchecked, R.string.markup_oval),
            Triple(MarkTool.TRIANGLE, Icons.Rounded.ChangeHistory, R.string.markup_triangle),
            Triple(MarkTool.LINE, Icons.Rounded.HorizontalRule, R.string.markup_line),
            Triple(MarkTool.ARROW, Icons.Rounded.NorthEast, R.string.snip_arrow),
        )

        val USUAL_TOOLS = listOf(MarkTool.ARROW, MarkTool.RECT, MarkTool.PEN, MarkTool.TEXT, MarkTool.MARKER, MarkTool.NUMBER)

        val USUAL_COLORS = listOf(0xFFE53935, 0xFFFDD835, 0xFF43A047, 0xFF1E88E5, 0xFF000000, 0xFFFFFFFF).map { it.toInt() }

        val ALIGN = listOf(
            Triple(MarkAlign.LEFT, Icons.Rounded.AlignHorizontalLeft, R.string.markup_align_left),
            Triple(MarkAlign.CENTER, Icons.Rounded.AlignHorizontalCenter, R.string.markup_align_center),
            Triple(MarkAlign.RIGHT, Icons.Rounded.AlignHorizontalRight, R.string.markup_align_right),
            Triple(MarkAlign.TOP, Icons.Rounded.AlignVerticalTop, R.string.markup_align_top),
            Triple(MarkAlign.MIDDLE, Icons.Rounded.AlignVerticalCenter, R.string.markup_align_middle),
            Triple(MarkAlign.BOTTOM, Icons.Rounded.AlignVerticalBottom, R.string.markup_align_bottom),
        )

        val COLORS = listOf(
            0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF00ACC1, 0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A, 0xFF000000, 0xFF9E9E9E, 0xFFFFFFFF,
        ).map { it.toInt() }

        val TOOLS = listOf(
            Triple(MarkTool.SELECT, Icons.Rounded.NearMe, R.string.markup_select),
            Triple(MarkTool.PEN, Icons.Rounded.Edit, R.string.snip_pen),
            Triple(MarkTool.MARKER, Icons.Rounded.BorderColor, R.string.snip_marker),
            Triple(MarkTool.TEXT_MARK, Icons.Rounded.FormatColorText, R.string.markup_text_mark),
            Triple(MarkTool.ERASER, Icons.Rounded.AutoFixNormal, R.string.markup_eraser),
            Triple(MarkTool.ARROW, Icons.Rounded.NorthEast, R.string.snip_arrow),
            Triple(MarkTool.DOUBLE_ARROW, Icons.Rounded.OpenInFull, R.string.markup_double_arrow),
            Triple(MarkTool.PATH_ARROW, Icons.Rounded.Timeline, R.string.markup_path_arrow),
            Triple(MarkTool.CURVE, Icons.Rounded.TurnRight, R.string.markup_curve),
            Triple(MarkTool.LINE, Icons.Rounded.HorizontalRule, R.string.markup_line),
            Triple(MarkTool.RECT, Icons.Rounded.CropSquare, R.string.snip_frame),
            Triple(MarkTool.ROUND_RECT, Icons.Rounded.RoundedCorner, R.string.markup_round_rect),
            Triple(MarkTool.OVAL, Icons.Rounded.RadioButtonUnchecked, R.string.markup_oval),
            Triple(MarkTool.TRIANGLE, Icons.Rounded.ChangeHistory, R.string.markup_triangle),
            Triple(MarkTool.STAR, Icons.Rounded.Star, R.string.markup_star),
            Triple(MarkTool.TEXT, Icons.Rounded.TextFields, R.string.markup_text),
            Triple(MarkTool.NUMBER, Icons.Rounded.LooksOne, R.string.markup_number),
            Triple(MarkTool.CALLOUT, Icons.Rounded.ShortText, R.string.markup_callout),
            Triple(MarkTool.BUBBLE, Icons.Rounded.ChatBubble, R.string.markup_bubble),
            Triple(MarkTool.STAMP, Icons.Rounded.EmojiEmotions, R.string.markup_stamp),
            Triple(MarkTool.MAGNIFY, Icons.Rounded.ZoomIn, R.string.markup_magnify),
            Triple(MarkTool.REPLACE, Icons.Rounded.FindReplace, R.string.markup_replace),
            Triple(MarkTool.HEAL, Icons.Rounded.Healing, R.string.markup_heal),
            Triple(MarkTool.MEASURE, Icons.Rounded.SquareFoot, R.string.markup_measure),
            Triple(MarkTool.TABLE, Icons.Rounded.GridOn, R.string.markup_table),
            Triple(MarkTool.BLUR, Icons.Rounded.BlurOn, R.string.snip_hide),
            Triple(MarkTool.SPOTLIGHT, Icons.Rounded.Highlight, R.string.markup_spotlight),
            Triple(MarkTool.CROP, Icons.Rounded.Crop, R.string.markup_crop),
        )
    }
}
