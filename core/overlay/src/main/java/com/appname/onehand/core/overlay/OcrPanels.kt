package com.appname.onehand.core.overlay

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.OcrBridge
import com.appname.onehand.core.actions.OcrState
import com.appname.onehand.core.model.OcrText
import kotlin.math.abs

/** The picture of the screen with a dimmed veil: draw a box to read only that part, or read all of it. */
@Composable
internal fun OcrSelectPanel(shot: Bitmap, onPick: (FloatArray?) -> Unit, onCancel: () -> Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var start by remember { mutableStateOf<Offset?>(null) }
    var end by remember { mutableStateOf<Offset?>(null) }
    val image = remember(shot) { shot.asImageBitmap() }
    val box = start?.let { s -> end?.let { e -> Pair(s, e) } }
    val hasBox = box != null && abs(box.first.x - box.second.x) > 24f && abs(box.first.y - box.second.y) > 24f
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start = it; end = it },
                    onDrag = { change, _ -> change.consume(); end = change.position },
                )
            },
        ) {
            val veil = Color.Black.copy(alpha = 0.55f)
            if (hasBox) {
                val l = minOf(box!!.first.x, box.second.x); val r = maxOf(box.first.x, box.second.x)
                val t = minOf(box.first.y, box.second.y); val b = maxOf(box.first.y, box.second.y)
                clipRect(l, t, r, b, clipOp = ClipOp.Difference) { drawRect(veil) }
                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
            } else {
                drawRect(veil)
            }
        }
        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text(stringResource(R.string.ocr_hint), Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(20.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            OutlinedButton(onClick = onCancel, colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text(stringResource(R.string.ocr_cancel))
            }
            FilledTonalButton(onClick = { onPick(null) }) { Text(stringResource(R.string.ocr_full_screen)) }
            Button(
                enabled = hasBox && size.width > 0 && size.height > 0,
                onClick = {
                    val bx = box ?: return@Button
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    onPick(floatArrayOf(bx.first.x / w, bx.first.y / h, bx.second.x / w, bx.second.y / h))
                },
            ) { Text(stringResource(R.string.ocr_read_box)) }
        }
    }
}

/** The floating window: the text that was read, with free selection or line-by-line picking, copy and paste into the app below. */
@Composable
internal fun OcrResultPanel() {
    val state by OcrBridge.state.collectAsState()
    when (val s = state) {
        OcrState.Idle -> Text(stringResource(R.string.ocr_idle), style = MaterialTheme.typography.bodyMedium)
        OcrState.Working -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.padding(4.dp))
            Text(stringResource(R.string.ocr_working))
        }
        is OcrState.Failed -> Text(stringResource(R.string.ocr_failed, s.reason), color = MaterialTheme.colorScheme.error)
        is OcrState.Done -> if (s.text.isBlank()) Text(stringResource(R.string.ocr_nothing)) else OcrTextView(s.text)
    }
}

@Composable
private fun OcrTextView(text: String) {
    val context = LocalContext.current
    var linesMode by remember(text) { mutableStateOf(false) }
    var field by remember(text) { mutableStateOf(TextFieldValue(text)) }
    val lines = remember(text) { OcrText.lines(text) }
    var picked by remember(text) { mutableStateOf(setOf<Int>()) }
    val selected = if (linesMode) picked.sorted().joinToString("\n") { lines[it] } else if (field.selection.collapsed) "" else field.text.substring(field.selection.min, field.selection.max)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = !linesMode, onClick = { linesMode = false }, label = { Text(stringResource(R.string.ocr_mode_text)) })
            FilterChip(selected = linesMode, onClick = { linesMode = true }, label = { Text(stringResource(R.string.ocr_mode_lines)) })
        }
        Box(Modifier.fillMaxWidth().weightedHeight().verticalScroll(rememberScrollState())) {
            if (!linesMode) {
                BasicTextField(
                    value = field, onValueChange = { field = it }, readOnly = true,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = MaterialTheme.typography.bodyLarge.fontSize, textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lines.forEachIndexed { i, line ->
                        val on = i in picked
                        Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth().clickable { picked = if (on) picked - i else picked + i },
                        ) {
                            Text(line, Modifier.padding(horizontal = 10.dp, vertical = 7.dp), style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            if (linesMode) {
                OutlinedButton(onClick = { picked = if (picked.size == lines.size) emptySet() else lines.indices.toSet() }) {
                    Text(stringResource(if (picked.size == lines.size) R.string.ocr_select_none else R.string.ocr_select_all))
                }
            } else {
                OutlinedButton(onClick = { field = field.copy(selection = TextRange(0, field.text.length)) }) { Text(stringResource(R.string.ocr_select_all)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(onClick = { copyText(context, selected.ifEmpty { text }) }) {
                Text(stringResource(if (selected.isEmpty()) R.string.ocr_copy_all else R.string.ocr_copy_selected))
            }
            Button(onClick = {
                val ok = OcrBridge.inserter?.invoke(selected.ifEmpty { text }) == true
                if (!ok) android.widget.Toast.makeText(context, context.getString(R.string.ocr_no_field), android.widget.Toast.LENGTH_SHORT).show()
            }) { Text(stringResource(if (selected.isEmpty()) R.string.ocr_paste_all else R.string.ocr_paste_selected)) }
        }
    }
}

private fun Modifier.weightedHeight(): Modifier = this.then(Modifier.heightIn(max = 300.dp))
