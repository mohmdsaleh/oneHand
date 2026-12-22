package com.appname.onehand.core.overlay

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.BoxGrab
import com.appname.onehand.core.model.SelBox
import com.appname.onehand.core.model.SelectionBox
import com.appname.onehand.core.model.SnipGeometry
import com.appname.onehand.core.model.VisualBlocks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot

/** Why the picture of the screen was taken: it decides what the main buttons are. */
enum class SnipMode { FULL, OCR, SHELF }

enum class SnipAction { COPY, SHARE, SAVE, TEXT, PIN, SHELF }

/** The chosen picture and, for pinning, where on the screen it was. */
data class SnipResult(val action: SnipAction, val bitmap: Bitmap, val left: Int, val top: Int)

/**
 * The frozen screen. Tap an element (picture, text box, button) to select it, tap again for what surrounds it,
 * or draw a box in any direction and adjust its corners, edges or position.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SnipPanel(shot: Bitmap, mode: SnipMode, elements: List<SelBox>, onDone: (SnipResult) -> Unit, onCancel: () -> Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var box by remember { mutableStateOf<SelBox?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Bitmap?>(null) }
    var edited by remember { mutableStateOf<Bitmap?>(null) }
    var barHeight by remember { mutableStateOf(0) }
    val image = remember(shot) { shot.asImageBitmap() }
    // What the apps describe, plus what can be seen in the picture itself.
    val seen by produceState(emptyList<SelBox>(), shot) { value = withContext(Dispatchers.Default) { visualBlocks(shot) } }
    val candidates by rememberUpdatedState(elements + seen)

    fun cut(): Bitmap {
        val b = box
        if (b == null || size.width == 0 || size.height == 0) return shot
        val sx = shot.width.toFloat() / size.width
        val sy = shot.height.toFloat() / size.height
        val l = (b.l * sx).toInt().coerceIn(0, shot.width - 1)
        val t = (b.t * sy).toInt().coerceIn(0, shot.height - 1)
        val w = (b.w * sx).toInt().coerceIn(1, shot.width - l)
        val h = (b.h * sy).toInt().coerceIn(1, shot.height - t)
        return Bitmap.createBitmap(shot, l, t, w, h)
    }

    fun done(action: SnipAction) {
        val b = box
        val sx = if (size.width > 0) shot.width.toFloat() / size.width else 1f
        onDone(SnipResult(action, edited ?: cut(), ((b?.l ?: 0f) * sx).toInt(), ((b?.t ?: 0f) * sx).toInt()))
    }

    val drawn = editing
    if (drawn != null) {
        SnipMarkup(drawn, onDone = { edited = it; editing = null }, onCancel = { editing = null })
        return
    }

    // Taps here are ours: they must not reach the panel root, which would close it.
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }.pointerInput(Unit) { detectTapGestures { } }) {
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(
            Modifier.fillMaxSize().pointerInput(size) {
                val slop = 24.dp.toPx()
                val minSide = 14.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val from = down.position
                    val before = box
                    val grab = if (before == null) BoxGrab.NONE else SelectionBox.grab(before, from.x, from.y, slop)
                    var moved = false
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val p = change.position
                        if (!moved && hypot(p.x - from.x, p.y - from.y) > viewConfiguration.touchSlop) {
                            moved = true
                            dragging = true
                            edited = null
                        }
                        if (moved) {
                            box = if (grab != BoxGrab.NONE && before != null) {
                                SelectionBox.drag(before, grab, p.x - from.x, p.y - from.y, w, h, minSide)
                            } else {
                                SnipGeometry.fromCorners(from.x, from.y, p.x, p.y, w, h)
                            }
                            change.consume()
                        }
                    }
                    dragging = false
                    if (!moved && w > 0f && h > 0f) {
                        val sx = w / shot.width
                        val sy = h / shot.height
                        val inView = candidates.map { SelBox(it.l * sx, it.t * sy, it.r * sx, it.b * sy) }
                        val stack = SnipGeometry.targetsAt(inView, from.x, from.y, w, h, minSide)
                        SnipGeometry.nextTarget(box, stack)?.let { box = it; edited = null }
                    } else if (box?.let { it.w < minSide || it.h < minSide } == true) {
                        box = before
                    }
                }
            },
        ) {
            val veil = Color.Black.copy(alpha = 0.5f)
            if (showAll && size.width > 0) {
                val sx = size.width.toFloat() / shot.width
                val sy = size.height.toFloat() / shot.height
                (elements + seen).forEach {
                    drawRect(Color(0xFF4FC3F7).copy(alpha = 0.7f), Offset(it.l * sx, it.t * sy), Size(it.w * sx, it.h * sy), style = Stroke(1.dp.toPx()))
                }
            }
            val b = box
            if (b != null) {
                clipRect(b.l, b.t, b.r, b.b, clipOp = ClipOp.Difference) { drawRect(veil) }
                drawRect(Color.White, Offset(b.l, b.t), Size(b.w, b.h), style = Stroke(2.dp.toPx()))
                val cx = (b.l + b.r) / 2f
                val cy = (b.t + b.b) / 2f
                listOf(
                    Offset(b.l, b.t), Offset(b.r, b.t), Offset(b.l, b.b), Offset(b.r, b.b),
                    Offset(cx, b.t), Offset(cx, b.b), Offset(b.l, cy), Offset(b.r, cy),
                ).forEach {
                    drawCircle(Color.White, 7.dp.toPx(), it)
                    drawCircle(Color(0xFF1E88E5), 4.5f.dp.toPx(), it)
                }
            } else {
                drawRect(veil.copy(alpha = 0.3f))
            }
        }

        if (!dragging) {
            val b = box
            val gap = 40f
            // Under the box when there is room, else above it, else at the bottom of the screen.
            val y = when {
                b == null || size.height == 0 -> (size.height - barHeight - gap * 2).toInt()
                b.b + gap + barHeight < size.height - gap -> (b.b + gap).toInt()
                b.t - gap - barHeight > gap * 2 -> (b.t - gap - barHeight).toInt()
                else -> (size.height - barHeight - gap * 2).toInt()
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 8.dp,
                modifier = Modifier.offset { IntOffset(0, y.coerceAtLeast(0)) }.padding(horizontal = 12.dp).fillMaxWidth()
                    .onSizeChanged { barHeight = it.height }
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(
                        stringResource(if (box == null) R.string.snip_hint else R.string.snip_hint_more),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val whole = box == null
                        when (mode) {
                            SnipMode.OCR -> Button(onClick = { done(SnipAction.TEXT) }) { Text(stringResource(if (whole) R.string.ocr_full_screen else R.string.ocr_read_box)) }
                            SnipMode.SHELF -> Button(onClick = { done(SnipAction.SHELF) }) { Text(stringResource(if (whole) R.string.ocr_full_screen else R.string.shelf_save_box)) }
                            SnipMode.FULL -> {
                                Chip(R.string.shelf_copy) { done(SnipAction.COPY) }
                                Chip(R.string.snip_share) { done(SnipAction.SHARE) }
                                Chip(R.string.snip_save) { done(SnipAction.SAVE) }
                                Chip(R.string.snip_text) { done(SnipAction.TEXT) }
                                Chip(R.string.snip_pin) { done(SnipAction.PIN) }
                                Chip(R.string.snip_to_shelf) { done(SnipAction.SHELF) }
                                Chip(if (edited != null) R.string.snip_draw_more else R.string.snip_draw) { editing = edited ?: cut() }
                            }
                        }
                        FilterChip(selected = showAll, onClick = { showAll = !showAll }, label = { Text(stringResource(R.string.snip_show_elements)) })
                        if (box != null) Chip(R.string.snip_whole) { box = null; edited = null }
                        Chip(R.string.ocr_cancel, onCancel)
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(label: Int, onClick: () -> Unit) = AssistChip(onClick = onClick, label = { Text(stringResource(label)) })

private fun visualBlocks(shot: Bitmap): List<SelBox> = runCatching {
    val w = 270
    val h = (shot.height.toLong() * w / shot.width).toInt().coerceIn(1, 1200)
    val small = Bitmap.createScaledBitmap(shot, w, h, true)
    val pixels = IntArray(w * h)
    small.getPixels(pixels, 0, w, 0, 0, w, h)
    if (small !== shot) small.recycle()
    val sx = shot.width.toFloat() / w
    val sy = shot.height.toFloat() / h
    VisualBlocks.find(pixels, w, h).map { SelBox(it.l * sx, it.t * sy, it.r * sx, it.b * sy) }
}.getOrDefault(emptyList())

private enum class Tool { PEN, ARROW, BOX, MARKER, HIDE }

private class Mark(val tool: Tool, val color: Int, val points: List<Offset>)

private val markColors = listOf(0xFFE53935.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt())

/** Drawing on the cut-out before it is used: pen, arrow, frame, highlighter and hiding private parts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnipMarkup(base: Bitmap, onDone: (Bitmap) -> Unit, onCancel: () -> Unit) {
    var tool by remember { mutableStateOf(Tool.PEN) }
    var color by remember { mutableStateOf(markColors[0]) }
    var marks by remember { mutableStateOf(emptyList<Mark>()) }
    var current by remember { mutableStateOf<Mark?>(null) }
    var view by remember { mutableStateOf(IntSize.Zero) }
    val image = remember(base) { base.asImageBitmap() }
    Column(
        Modifier.fillMaxSize().background(Color(0xF0101010)).pointerInput(Unit) { detectTapGestures { } }.padding(top = 40.dp, bottom = 32.dp, start = 12.dp, end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(base.width.toFloat() / base.height).onSizeChanged { view = it }) {
                Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                Canvas(
                    Modifier.fillMaxSize().pointerInput(tool, color) {
                        // Points are kept in the picture's own pixels.
                        fun toPicture(p: Offset) = Offset(p.x * base.width / size.width, p.y * base.height / size.height)
                        detectDragGestures(
                            onDragStart = { current = Mark(tool, color, listOf(toPicture(it))) },
                            onDrag = { change, _ ->
                                change.consume()
                                val m = current ?: return@detectDragGestures
                                val p = toPicture(change.position)
                                current = Mark(m.tool, m.color, if (m.tool == Tool.PEN || m.tool == Tool.MARKER) m.points + p else listOf(m.points.first(), p))
                            },
                            onDragEnd = { current?.let { if (it.points.size > 1) marks = marks + it }; current = null },
                            onDragCancel = { current = null },
                        )
                    },
                ) {
                    val k = size.width / base.width
                    (marks + listOfNotNull(current)).forEach { m ->
                        if (m.points.size < 2) return@forEach
                        val pts = m.points.map { Offset(it.x * k, it.y * k) }
                        val a = pts.first()
                        val z = pts.last()
                        val ink = Color(m.color)
                        val thick = strokeFor(base) * k
                        val corner = Offset(minOf(a.x, z.x), minOf(a.y, z.y))
                        val extent = Size(kotlin.math.abs(a.x - z.x), kotlin.math.abs(a.y - z.y))
                        when (m.tool) {
                            Tool.PEN -> pts.zipWithNext().forEach { (p, q) -> drawLine(ink, p, q, thick, androidx.compose.ui.graphics.StrokeCap.Round) }
                            Tool.MARKER -> pts.zipWithNext().forEach { (p, q) -> drawLine(ink.copy(alpha = 0.3f), p, q, thick * 3.5f) }
                            Tool.ARROW -> {
                                drawLine(ink, a, z, thick, androidx.compose.ui.graphics.StrokeCap.Round)
                                arrowHead(a.x, a.y, z.x, z.y, thick * 4f).forEach { drawLine(ink, z, Offset(it.first, it.second), thick, androidx.compose.ui.graphics.StrokeCap.Round) }
                            }
                            Tool.BOX -> drawRect(ink, corner, extent, style = Stroke(thick))
                            Tool.HIDE -> drawRect(Color(0xFF9E9E9E), corner, extent)
                        }
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Tool.PEN to R.string.snip_pen, Tool.ARROW to R.string.snip_arrow, Tool.BOX to R.string.snip_frame, Tool.MARKER to R.string.snip_marker, Tool.HIDE to R.string.snip_hide).forEach { (t, label) ->
                FilterChip(
                    selected = tool == t, onClick = { tool = t }, label = { Text(stringResource(label), color = Color.White) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            markColors.forEach { c ->
                Box(Modifier.size(if (c == color) 34.dp else 26.dp).background(Color(c), CircleShape).clickable { color = c })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onDone(render(base, marks)) }) { Text(stringResource(R.string.snip_done)) }
            Button(onClick = { marks = marks.dropLast(1) }, enabled = marks.isNotEmpty()) { Text(stringResource(R.string.snip_undo)) }
            Button(onClick = onCancel) { Text(stringResource(R.string.ocr_cancel)) }
        }
    }
}

private fun strokeFor(b: Bitmap): Float = (maxOf(b.width, b.height) / 180f).coerceIn(3f, 14f)

private fun arrowHead(ax: Float, ay: Float, zx: Float, zy: Float, length: Float): List<Pair<Float, Float>> {
    val angle = kotlin.math.atan2(zy - ay, zx - ax)
    return listOf(angle + 2.6f, angle - 2.6f).map { (zx + length * kotlin.math.cos(it)) to (zy + length * kotlin.math.sin(it)) }
}

/** The picture with the marks burnt in. Hidden parts are turned into large blocks, so nothing can be read back. */
private fun render(base: Bitmap, marks: List<Mark>): Bitmap {
    if (marks.isEmpty()) return base
    val out = base.copy(Bitmap.Config.ARGB_8888, true) ?: return base
    val canvas = android.graphics.Canvas(out)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    paint.strokeCap = android.graphics.Paint.Cap.ROUND
    val thick = strokeFor(base)
    for (m in marks) {
        val a = m.points.first()
        val z = m.points.last()
        val l = minOf(a.x, z.x)
        val t = minOf(a.y, z.y)
        val r = maxOf(a.x, z.x)
        val b = maxOf(a.y, z.y)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.color = m.color
        paint.strokeWidth = thick
        when (m.tool) {
            Tool.PEN -> m.points.zipWithNext().forEach { (p, q) -> canvas.drawLine(p.x, p.y, q.x, q.y, paint) }
            Tool.MARKER -> {
                paint.color = (m.color and 0x00FFFFFF) or 0x4D000000
                paint.strokeWidth = thick * 3.5f
                paint.strokeCap = android.graphics.Paint.Cap.BUTT
                m.points.zipWithNext().forEach { (p, q) -> canvas.drawLine(p.x, p.y, q.x, q.y, paint) }
                paint.strokeCap = android.graphics.Paint.Cap.ROUND
            }
            Tool.ARROW -> {
                canvas.drawLine(a.x, a.y, z.x, z.y, paint)
                arrowHead(a.x, a.y, z.x, z.y, thick * 4f).forEach { canvas.drawLine(z.x, z.y, it.first, it.second, paint) }
            }
            Tool.BOX -> canvas.drawRect(l, t, r, b, paint)
            Tool.HIDE -> {
                val x = l.toInt().coerceIn(0, out.width - 1)
                val y = t.toInt().coerceIn(0, out.height - 1)
                val w = (r - l).toInt().coerceIn(1, out.width - x)
                val h = (b - t).toInt().coerceIn(1, out.height - y)
                val region = Bitmap.createBitmap(out, x, y, w, h)
                val tiny = Bitmap.createScaledBitmap(region, maxOf(1, w / 32), maxOf(1, h / 32), true)
                val blocks = Bitmap.createScaledBitmap(tiny, w, h, false)
                canvas.drawBitmap(blocks, x.toFloat(), y.toFloat(), null)
            }
        }
    }
    return out
}
