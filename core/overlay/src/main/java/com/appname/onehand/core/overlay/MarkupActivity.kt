package com.appname.onehand.core.overlay

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.text.InputType
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.appname.onehand.core.model.MarkTool

/** What the editor is given, and what only the overlay can do with the result. */
internal object MarkupSession {
    var picture: Bitmap? = null
    var onPin: ((Bitmap) -> Unit)? = null
    var onReadText: ((Bitmap) -> Unit)? = null
    /** Called with true while the editor is on screen, so floating windows can get out of the way. */
    var onVisible: ((Boolean) -> Unit)? = null

    fun open(context: Context, bitmap: Bitmap) {
        picture = bitmap
        runCatching { context.startActivity(Intent(context, MarkupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toast.makeText(context, R.string.snip_failed, Toast.LENGTH_SHORT).show() }
    }
}

/**
 * The picture editor: pens, shapes, arrows, text, numbering, hiding, spotlight, crop. An activity rather than an
 * overlay window, so the keyboard appears normally for text.
 */
class MarkupActivity : Activity() {
    private val owner = OverlayLifecycleOwner()
    private var editor: MarkupView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val picture = MarkupSession.picture
        if (picture == null) { finish(); return }
        val view = MarkupView(this, picture)
        editor = view
        view.onAskText = ::askText
        owner.start()
        owner.attach(window.decorView)
        val compose = ComposeView(this).apply { setContent { MaterialTheme(colorScheme = darkColorScheme()) { Editor(view) } } }
        val root = FrameLayout(this)
        owner.attach(root)
        root.addView(compose, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        MarkupSession.onVisible?.invoke(true)
    }

    override fun onStop() {
        MarkupSession.onVisible?.invoke(false)
        super.onStop()
    }

    override fun onDestroy() {
        owner.stop()
        if (isFinishing) MarkupSession.picture = null
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && editor?.canUndo == true) {
            if (event.action == KeyEvent.ACTION_UP) confirmClose()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun confirmClose() {
        if (editor?.canUndo != true) { finish(); return }
        AlertDialog.Builder(this)
            .setMessage(R.string.markup_discard)
            .setPositiveButton(R.string.markup_discard_yes) { _, _ -> finish() }
            .setNegativeButton(R.string.ocr_cancel, null)
            .show()
    }

    private fun askText(initial: String, done: (String) -> Unit) {
        val field = EditText(this).apply {
            setText(initial)
            setSelection(initial.length)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.markup_text)
            .setView(field)
            .setPositiveButton(R.string.snip_done) { _, _ -> done(field.text.toString()) }
            .setNegativeButton(R.string.ocr_cancel, null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        field.requestFocus()
    }

    @Composable
    private fun Editor(view: MarkupView) {
        var version by remember { mutableStateOf(0) }
        var palette by remember { mutableStateOf(false) }
        view.onChange = { version++ }
        // Reading [version] redraws the buttons when the drawing changes.
        val tick = version
        val hasSelection = tick >= 0 && view.selected >= 0

        fun refresh() { version++ }
        fun export() = view.export()

        Column(Modifier.fillMaxSize().background(Color(0xFF121212))) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Bar {
                    check(version >= 0)
                    IconAct(Icons.Rounded.Close, R.string.snip_close) { confirmClose() }
                    IconAct(Icons.Rounded.Undo, R.string.snip_undo, enabled = view.canUndo) { view.undo() }
                    IconAct(Icons.Rounded.Redo, R.string.markup_redo, enabled = view.canRedo) { view.redo() }
                    IconAct(Icons.Rounded.RotateRight, R.string.markup_rotate) { view.rotate() }
                    IconAct(Icons.Rounded.Wallpaper, R.string.markup_border) { view.addFrame() }
                    IconAct(Icons.Rounded.DeleteSweep, R.string.markup_clear) { view.clearAll() }
                    if (hasSelection) {
                        IconAct(Icons.Rounded.FilterNone, R.string.markup_duplicate) { view.duplicateSelected() }
                        IconAct(Icons.Rounded.Delete, R.string.shelf_delete) { view.deleteSelected() }
                    }
                }
                Bar {
                    check(version >= 0)
                    IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy) { SnipImages.copy(this@MarkupActivity, export()) }
                    IconAct(Icons.Rounded.Share, R.string.snip_share) { SnipImages.share(this@MarkupActivity, listOf(export())) }
                    IconAct(Icons.Rounded.SaveAlt, R.string.snip_save) { SnipImages.save(this@MarkupActivity, export()) }
                    IconAct(Icons.Rounded.Inventory2, R.string.snip_to_shelf) { keep(export()) }
                    IconAct(Icons.Rounded.PushPin, R.string.snip_pin) { val out = export(); finish(); MarkupSession.onPin?.invoke(out) }
                    IconAct(Icons.Rounded.DocumentScanner, R.string.snip_text) { val out = export(); finish(); MarkupSession.onReadText?.invoke(out) }
                }
            }
            AndroidView(factory = { view }, modifier = Modifier.weight(1f).fillMaxWidth())
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                check(version >= 0)
                Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Slider(value = view.weight, onValueChange = { view.weight = it; refresh() }, valueRange = 1f..40f, modifier = Modifier.weight(1f))
                        IconAct(Icons.Rounded.FormatColorFill, R.string.markup_fill, selected = view.filled) { view.filled = !view.filled; refresh() }
                        IconAct(Icons.Rounded.LineStyle, R.string.markup_dashed, selected = view.dashed) { view.dashed = !view.dashed; refresh() }
                        IconAct(Icons.Rounded.AutoAwesome, R.string.markup_smart, selected = view.smartShapes) {
                            view.smartShapes = !view.smartShapes
                            refresh()
                            if (view.smartShapes) Toast.makeText(this@MarkupActivity, R.string.markup_smart_hint, Toast.LENGTH_LONG).show()
                        }
                        IconAct(Icons.Rounded.Palette, R.string.markup_more_colors, selected = palette) { palette = !palette }
                    }
                    if (palette) HueSlider { view.color = it; refresh() }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        COLORS.forEach { c ->
                            Box(
                                Modifier.size(if (c == view.color) 32.dp else 26.dp).background(Color(c), CircleShape)
                                    .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape).clickable { view.color = c; refresh() },
                            )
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

    @Composable
    private fun Bar(content: @Composable () -> Unit) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(horizontal = 4.dp)) {
            Row(Modifier.padding(horizontal = 4.dp)) { content() }
        }
    }

    @Composable
    private fun HueSlider(onPick: (Int) -> Unit) {
        var hue by remember { mutableStateOf(0f) }
        var light by remember { mutableStateOf(1f) }
        fun pick() = onPick(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.85f, light)))
        Column(Modifier.padding(horizontal = 12.dp)) {
            Slider(value = hue, onValueChange = { hue = it; pick() }, valueRange = 0f..359f)
            Slider(value = light, onValueChange = { light = it; pick() }, valueRange = 0.2f..1f)
        }
    }

    private fun keep(bitmap: Bitmap) {
        val app = applicationContext
        Thread {
            val ok = ShelfStore.addBitmap(app, bitmap)
            runOnUiThread { Toast.makeText(app, if (ok) R.string.shelf_added else R.string.shelf_add_failed, Toast.LENGTH_SHORT).show() }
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
