package com.appname.onehand.core.overlay

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import com.appname.onehand.core.model.BoxGrab
import com.appname.onehand.core.model.FoundKind
import com.appname.onehand.core.model.Found
import com.appname.onehand.core.model.OcrFind
import com.appname.onehand.core.model.OcrText
import com.appname.onehand.core.model.SelBox
import com.appname.onehand.core.model.SelectionBox
import kotlin.math.abs

/** The picture of the screen under a dimmed veil: draw a box, drag its corners and edges to fit it, or read the whole screen. */
@Composable
internal fun OcrSelectPanel(shot: Bitmap, onPick: (FloatArray?) -> Unit, onCancel: () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    var size by remember { mutableStateOf(IntSize.Zero) }
    var box by remember { mutableStateOf<SelBox?>(null) }
    val image = remember(shot) { shot.asImageBitmap() }
    val minPx = 48f * density
    val slop = 28f * density
    // Taps here are ours: they must not reach the panel root, which would close it.
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }.pointerInput(Unit) { detectTapGestures { } }) {
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(
            Modifier.fillMaxSize().pointerInput(size) {
                var grab = BoxGrab.NONE
                var fresh = false
                detectDragGestures(
                    onDragStart = { p ->
                        val cur = box
                        grab = if (cur == null) BoxGrab.NONE else SelectionBox.grab(cur, p.x, p.y, slop)
                        fresh = grab == BoxGrab.NONE
                        if (fresh) {
                            // Outside the box: a new one starts here and grows with the finger.
                            box = SelBox(p.x, p.y, p.x + 1f, p.y + 1f)
                            grab = BoxGrab.BR
                        }
                    },
                    onDrag = { change, delta ->
                        change.consume()
                        val cur = box ?: return@detectDragGestures
                        box = SelectionBox.drag(cur, grab, delta.x, delta.y, size.width.toFloat(), size.height.toFloat(), if (fresh) 1f else minPx)
                    },
                    onDragEnd = {
                        // A new box that stayed tiny is dropped; one that is small but intended is made big enough to hold.
                        box = box?.let { if (it.w < 16f || it.h < 16f) null else it }
                    },
                )
            },
        ) {
            val veil = Color.Black.copy(alpha = 0.55f)
            val bx = box
            if (bx != null) {
                clipRect(bx.l, bx.t, bx.r, bx.b, clipOp = ClipOp.Difference) { drawRect(veil) }
                drawRect(Color.White, Offset(bx.l, bx.t), Size(bx.w, bx.h), style = Stroke(2.dp.toPx()))
                val cx = (bx.l + bx.r) / 2f; val cy = (bx.t + bx.b) / 2f
                val dots = listOf(
                    Offset(bx.l, bx.t), Offset(bx.r, bx.t), Offset(bx.l, bx.b), Offset(bx.r, bx.b),
                    Offset(cx, bx.t), Offset(cx, bx.b), Offset(bx.l, cy), Offset(bx.r, cy),
                )
                dots.forEach {
                    drawCircle(Color.White, 8.dp.toPx(), it)
                    drawCircle(Color(0xFF1E88E5), 5.dp.toPx(), it)
                }
            } else {
                drawRect(veil)
            }
        }
        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp, start = 16.dp, end = 16.dp),
        ) {
            Text(
                stringResource(if (box == null) R.string.ocr_hint else R.string.ocr_hint_adjust),
                Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                enabled = box != null && size.width > 0 && size.height > 0,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val bx = box ?: return@Button
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    onPick(floatArrayOf(bx.l / w, bx.t / h, bx.r / w, bx.b / h))
                },
            ) { Text(stringResource(R.string.ocr_read_box), maxLines = 1) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onCancel, modifier = Modifier.weight(1f),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                ) { Text(stringResource(R.string.ocr_cancel), maxLines = 1) }
                FilledTonalButton(onClick = { onPick(null) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.ocr_full_screen), maxLines = 1) }
            }
        }
    }
}

/** The floating window: the text that was read, with free selection or line-by-line picking, copy and paste into the app below. */
@Composable
internal fun OcrResultPanel() {
    val state by OcrBridge.state.collectAsState()
    val lang by OcrBridge.language.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state != OcrState.Idle && OcrBridge.image != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                com.appname.onehand.core.model.OcrLanguage.BOTH to R.string.ocr_lang_both,
                com.appname.onehand.core.model.OcrLanguage.ARABIC to R.string.ocr_lang_ar,
                com.appname.onehand.core.model.OcrLanguage.ENGLISH to R.string.ocr_lang_en,
            ).forEach { (l, label) ->
                FilterChip(
                    selected = lang == l, enabled = state != OcrState.Working,
                    onClick = { if (lang != l) OcrBridge.rerun?.invoke(l) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        OcrStateBody(state)
    }
}

@Composable
private fun OcrStateBody(state: OcrState) {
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
    val found = remember(text) { OcrFind.find(text) }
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
        if (found.isNotEmpty()) FoundChips(found)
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

/** What the text holds that is worth a tap: links, mail addresses, phone numbers, codes and other numbers. */
@Composable
private fun FoundChips(found: List<Found>) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.ocr_found), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            found.forEach { f ->
                val icon = when (f.kind) {
                    FoundKind.LINK -> Icons.Rounded.Link
                    FoundKind.EMAIL -> Icons.Rounded.Email
                    FoundKind.PHONE -> Icons.Rounded.Call
                    FoundKind.CODE -> Icons.Rounded.Pin
                    FoundKind.NUMBER -> Icons.Rounded.Numbers
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The chip copies; the small arrow after it opens a link, writes a mail or dials.
                        Row(
                            Modifier.clickable { copyText(context, f.value) }.padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = if (f.kind == FoundKind.CODE || f.kind == FoundKind.NUMBER) 12.dp else 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Icon(icon, null, Modifier.size(16.dp))
                            androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 6.dp))
                            Text(f.value, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                        if (f.kind == FoundKind.LINK || f.kind == FoundKind.EMAIL || f.kind == FoundKind.PHONE) {
                            androidx.compose.material3.IconButton(onClick = {
                                when (f.kind) {
                                    FoundKind.LINK -> openLink(context, f.value)
                                    FoundKind.PHONE -> dial(context, f.value)
                                    else -> runCatching {
                                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + f.value)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                            }, modifier = Modifier.size(32.dp)) {
                                androidx.compose.material3.Icon(Icons.Rounded.OpenInNew, stringResource(R.string.ocr_open), Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.weightedHeight(): Modifier = this.then(Modifier.heightIn(max = 300.dp))
