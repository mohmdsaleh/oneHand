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
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    private val onClosed: () -> Unit,
) {
    private var frame: FrameLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var editor: MarkupView? = null

    /** Set while the editor changes a picture that already lives somewhere (a pin): the check mark hands it back. */
    private var replace: ((Bitmap) -> Unit)? = null

    private var prompt by mutableStateOf<Prompt?>(null)
    private var confirmingClose by mutableStateOf(false)

    private class Prompt(val initial: String, val done: (String) -> Unit)

    val isOpen: Boolean get() = frame != null

    /** [home] is where the picture is on the screen right now. */
    fun open(picture: Bitmap, home: RectF?, replace: ((Bitmap) -> Unit)? = null) {
        close()
        this.replace = replace
        prompt = null
        confirmingClose = false
        val view = MarkupView(ui, picture)
        view.home = home
        view.onAskText = { initial, done -> ask(Prompt(initial, done)) }
        editor = view
        val container = object : FrameLayout(ui) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) if (prompt != null) ask(null) else requestClose()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        val compose = ComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { Editor(view) } }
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

    fun close() {
        val f = frame ?: return
        frame = null
        lp = null
        editor = null
        runCatching { wm.removeViewImmediate(f) }
        onClosed()
    }

    private fun requestClose() {
        if (editor?.canUndo == true) confirmingClose = true else close()
    }

    /** The keyboard is drawn under overlay windows, so the editor takes only the top half while text is typed. */
    private fun ask(next: Prompt?) {
        prompt = next
        val f = frame ?: return
        val p = lp ?: return
        p.height = if (next == null) ViewGroup.LayoutParams.MATCH_PARENT else (ui.resources.displayMetrics.heightPixels * 0.5f).toInt()
        runCatching { wm.updateViewLayout(f, p) }
    }

    private fun systemBar(name: String): Int {
        val id = ui.resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) ui.resources.getDimensionPixelSize(id) else 0
    }

    private fun finishWith(use: (Bitmap) -> Unit) {
        val out = editor?.export() ?: return
        close()
        use(out)
    }

    @Composable
    private fun Editor(view: MarkupView) {
        var version by remember { mutableStateOf(0) }
        var palette by remember { mutableStateOf(false) }
        var more by remember { mutableStateOf(false) }
        var folded by remember { mutableStateOf(false) }
        view.onChange = { version++ }
        val density = ui.resources.displayMetrics.density
        val top = systemBar("status_bar_height") / density
        val bottom = systemBar("navigation_bar_height") / density

        fun refresh() { version++ }

        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())

            // Everything done to the drawing and with the result, under the status bar.
            Column(Modifier.align(Alignment.TopCenter).padding(top = (top + 6).dp, start = 6.dp, end = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Bar {
                    check(version >= 0)
                    IconAct(Icons.Rounded.Close, R.string.snip_close) { requestClose() }
                    IconAct(Icons.Rounded.Undo, R.string.snip_undo, enabled = view.canUndo) { view.undo() }
                    IconAct(Icons.Rounded.Redo, R.string.markup_redo, enabled = view.canRedo) { view.redo() }
                    IconAct(Icons.Rounded.FitScreen, R.string.markup_fit) { view.reset() }
                    if (view.selected >= 0) {
                        IconAct(Icons.Rounded.FilterNone, R.string.markup_duplicate) { view.duplicateSelected() }
                        IconAct(Icons.Rounded.Delete, R.string.shelf_delete) { view.deleteSelected() }
                    }
                    IconAct(Icons.Rounded.MoreHoriz, R.string.shelf_more, selected = more) { more = !more }
                    IconAct(Icons.Rounded.Check, R.string.snip_done, selected = true) {
                        val back = replace
                        if (back != null) finishWith(back) else finishWith { SnipImages.copy(service, it) }
                    }
                }
                if (more) Bar {
                    IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy) { SnipImages.copy(service, view.export()) }
                    IconAct(Icons.Rounded.Share, R.string.snip_share) { finishWith { SnipImages.share(service, listOf(it)) } }
                    IconAct(Icons.Rounded.SaveAlt, R.string.snip_save) { SnipImages.save(service, view.export()) }
                    IconAct(Icons.Rounded.Inventory2, R.string.snip_to_shelf) { keep(view.export()) }
                    IconAct(Icons.Rounded.PushPin, R.string.snip_pin) { finishWith(onPin) }
                    IconAct(Icons.Rounded.DocumentScanner, R.string.snip_text) { finishWith(onReadText) }
                    IconAct(Icons.Rounded.RotateRight, R.string.markup_rotate) { view.rotate() }
                    IconAct(Icons.Rounded.Wallpaper, R.string.markup_border) { view.addFrame() }
                    IconAct(Icons.Rounded.DeleteSweep, R.string.markup_clear) { view.clearAll() }
                }
                if (confirmingClose) Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.padding(top = 6.dp)) {
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.markup_discard), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { close() }) { Text(stringResource(R.string.markup_discard_yes)) }
                        TextButton(onClick = { confirmingClose = false }) { Text(stringResource(R.string.ocr_cancel)) }
                    }
                }
            }

            val asking = prompt
            if (asking != null) {
                TextPrompt(asking, Modifier.align(Alignment.Center))
            } else {
                Surface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } },
                ) {
                    check(version >= 0)
                    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = (bottom + 4).dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconAct(if (folded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, R.string.shelf_collapse, size = 34) { folded = !folded }
                            // Four ready sizes, one tap each.
                            listOf(3f, 8f, 16f, 28f).forEachIndexed { i, w ->
                                val on = view.weight == w
                                Box(
                                    Modifier.size(36.dp).clickable { view.weight = w; refresh() }
                                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) { Box(Modifier.size((6 + i * 6).dp).background(Color(view.color), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)) }
                            }
                            Box(Modifier.weight(1f))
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
                            IconAct(Icons.Rounded.Palette, R.string.markup_more_colors, selected = palette, size = 36) { palette = !palette }
                        }
                        if (!folded) {
                            if (palette) Column(Modifier.padding(horizontal = 14.dp)) {
                                Labelled(R.string.markup_size, view.weight, 1f..40f) { view.weight = it; refresh() }
                                Labelled(R.string.snip_opacity, view.opacity, 0.2f..1f) { view.opacity = it; refresh() }
                                HueSlider { view.color = it; refresh() }
                                Row {
                                    IconAct(Icons.Rounded.FormatColorFill, R.string.markup_fill, selected = view.filled, size = 36) { view.filled = !view.filled; refresh() }
                                    IconAct(Icons.Rounded.LineStyle, R.string.markup_dashed, selected = view.dashed, size = 36) { view.dashed = !view.dashed; refresh() }
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                            ) {
                                COLORS.forEach { c ->
                                    Box(
                                        Modifier.size(34.dp).background(Color(c), CircleShape)
                                            .border(if (c == view.color) 3.dp else 1.dp, if (c == view.color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                            .clickable { view.color = c; refresh() },
                                    )
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
                            TOOLS.forEach { (t, icon, label) ->
                                IconAct(icon, label, selected = view.tool == t, size = 42) { view.tool = t; refresh() }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun TextPrompt(asking: Prompt, modifier: Modifier) {
        var words by remember(asking) { mutableStateOf(asking.initial) }
        val focus = remember { FocusRequester() }
        val view = LocalView.current
        LaunchedEffect(asking) {
            kotlinx.coroutines.delay(120)
            runCatching { focus.requestFocus() }
            kotlinx.coroutines.delay(200)
            service.getSystemService(InputMethodManager::class.java)?.showSoftInput(view, 0)
        }
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = words, onValueChange = { words = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp, max = 120.dp).focusRequester(focus),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { asking.done(words); ask(null) }) { Text(stringResource(R.string.snip_done)) }
                    TextButton(onClick = { ask(null) }) { Text(stringResource(R.string.ocr_cancel)) }
                }
            }
        }
    }

    @Composable
    private fun Bar(content: @Composable () -> Unit) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp, modifier = Modifier.padding(top = 4.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) { content() }
        }
    }

    @Composable
    private fun Labelled(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
            Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
        }
    }

    @Composable
    private fun HueSlider(onPick: (Int) -> Unit) {
        var hue by remember { mutableStateOf(0f) }
        var light by remember { mutableStateOf(1f) }
        fun pick() = onPick(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.85f, light)))
        Labelled(R.string.markup_hue, hue, 0f..359f) { hue = it; pick() }
        Labelled(R.string.markup_light, light, 0.2f..1f) { light = it; pick() }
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
        val COLORS = listOf(
            0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF00ACC1, 0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A, 0xFF000000, 0xFF9E9E9E, 0xFFFFFFFF,
        ).map { it.toInt() }

        val TOOLS = listOf(
            Triple(MarkTool.SELECT, Icons.Rounded.NearMe, R.string.markup_select),
            Triple(MarkTool.PEN, Icons.Rounded.Edit, R.string.snip_pen),
            Triple(MarkTool.MARKER, Icons.Rounded.BorderColor, R.string.snip_marker),
            Triple(MarkTool.ERASER, Icons.Rounded.AutoFixNormal, R.string.markup_eraser),
            Triple(MarkTool.ARROW, Icons.Rounded.NorthEast, R.string.snip_arrow),
            Triple(MarkTool.DOUBLE_ARROW, Icons.Rounded.OpenInFull, R.string.markup_double_arrow),
            Triple(MarkTool.CURVE, Icons.Rounded.TurnRight, R.string.markup_curve),
            Triple(MarkTool.LINE, Icons.Rounded.HorizontalRule, R.string.markup_line),
            Triple(MarkTool.RECT, Icons.Rounded.CropSquare, R.string.snip_frame),
            Triple(MarkTool.ROUND_RECT, Icons.Rounded.RoundedCorner, R.string.markup_round_rect),
            Triple(MarkTool.OVAL, Icons.Rounded.RadioButtonUnchecked, R.string.markup_oval),
            Triple(MarkTool.TRIANGLE, Icons.Rounded.ChangeHistory, R.string.markup_triangle),
            Triple(MarkTool.STAR, Icons.Rounded.Star, R.string.markup_star),
            Triple(MarkTool.TEXT, Icons.Rounded.TextFields, R.string.markup_text),
            Triple(MarkTool.NUMBER, Icons.Rounded.LooksOne, R.string.markup_number),
            Triple(MarkTool.BLUR, Icons.Rounded.BlurOn, R.string.snip_hide),
            Triple(MarkTool.SPOTLIGHT, Icons.Rounded.Highlight, R.string.markup_spotlight),
            Triple(MarkTool.CROP, Icons.Rounded.Crop, R.string.markup_crop),
        )
    }
}
