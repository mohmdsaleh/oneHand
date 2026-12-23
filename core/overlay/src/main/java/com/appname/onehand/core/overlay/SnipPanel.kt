package com.appname.onehand.core.overlay

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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

enum class SnipAction { COPY, SHARE, SAVE, TEXT, PIN, SHELF, EDIT, LONG }

/** The chosen picture and, for pinning, where on the screen it was. */
data class SnipResult(val action: SnipAction, val bitmap: Bitmap, val left: Int, val top: Int)

/**
 * The frozen screen. Tap an element (picture, text box, button) to select it, tap again for what surrounds it,
 * or draw a box in any direction and adjust its corners, edges or position.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SnipPanel(shot: Bitmap, mode: SnipMode, elements: List<SelBox>, showElements: Boolean, onDone: (SnipResult) -> Unit, onCancel: () -> Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var box by remember { mutableStateOf<SelBox?>(null) }
    var dragging by remember { mutableStateOf(false) }
    /** What the magnifier looks at, and where the finger is; both null when no corner or edge is held. */
    var focus by remember { mutableStateOf<Offset?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var showAll by remember { mutableStateOf(showElements) }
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
        onDone(SnipResult(action, cut(), ((b?.l ?: 0f) * sx).toInt(), ((b?.t ?: 0f) * sx).toInt()))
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
                    fun look(at: Offset) {
                        finger = at
                        val now = box
                        focus = if (before != null && grab != BoxGrab.NONE && now != null) {
                            SelectionBox.held(now, grab, at.x, at.y)?.let { Offset(it.first, it.second) }
                        } else if (moved) {
                            // Drawing a new box: the corner under the finger.
                            Offset(at.x.coerceIn(0f, w), at.y.coerceIn(0f, h))
                        } else {
                            null
                        }
                    }
                    // Holding a corner shows it enlarged at once, before it is moved.
                    look(from)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val p = change.position
                        if (!moved && hypot(p.x - from.x, p.y - from.y) > viewConfiguration.touchSlop) {
                            moved = true
                            dragging = true
                        }
                        if (moved) {
                            box = if (grab != BoxGrab.NONE && before != null) {
                                SelectionBox.drag(before, grab, p.x - from.x, p.y - from.y, w, h, minSide)
                            } else {
                                SnipGeometry.fromCorners(from.x, from.y, p.x, p.y, w, h)
                            }
                            change.consume()
                            look(p)
                        }
                    }
                    focus = null
                    dragging = false
                    if (!moved && w > 0f && h > 0f) {
                        val sx = w / shot.width
                        val sy = h / shot.height
                        val inView = candidates.map { SelBox(it.l * sx, it.t * sy, it.r * sx, it.b * sy) }
                        val stack = SnipGeometry.targetsAt(inView, from.x, from.y, w, h, minSide)
                        SnipGeometry.nextTarget(box, stack)?.let { box = it }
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

        val at = focus
        if (at != null && size.width > 0) Loupe(image, box, at, finger, size, shot.width)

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
                Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                    val sized = box
                    Text(
                        if (sized == null || size.width == 0) stringResource(R.string.snip_hint)
                        else "${(sized.w * shot.width / size.width).toInt()} × ${(sized.h * shot.width / size.width).toInt()}  ·  " + stringResource(R.string.snip_hint_more),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        when (mode) {
                            SnipMode.OCR -> IconAct(Icons.Rounded.DocumentScanner, R.string.snip_text, selected = true) { done(SnipAction.TEXT) }
                            SnipMode.SHELF -> IconAct(Icons.Rounded.Inventory2, R.string.snip_to_shelf, selected = true) { done(SnipAction.SHELF) }
                            SnipMode.FULL -> {
                                IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy) { done(SnipAction.COPY) }
                                IconAct(Icons.Rounded.Share, R.string.snip_share) { done(SnipAction.SHARE) }
                                IconAct(Icons.Rounded.SaveAlt, R.string.snip_save) { done(SnipAction.SAVE) }
                                IconAct(Icons.Rounded.PushPin, R.string.snip_pin) { done(SnipAction.PIN) }
                                IconAct(Icons.Rounded.Height, R.string.a_long_title) { done(SnipAction.LONG) }
                                IconAct(Icons.Rounded.Edit, R.string.snip_draw) { done(SnipAction.EDIT) }
                                IconAct(Icons.Rounded.DocumentScanner, R.string.snip_text) { done(SnipAction.TEXT) }
                                IconAct(Icons.Rounded.Inventory2, R.string.snip_to_shelf) { done(SnipAction.SHELF) }
                            }
                        }
                        IconAct(Icons.Rounded.Visibility, R.string.snip_show_elements, selected = showAll) { showAll = !showAll }
                        if (box != null) IconAct(Icons.Rounded.Fullscreen, R.string.snip_whole) { box = null }
                        IconAct(Icons.Rounded.Close, R.string.ocr_cancel, onClick = onCancel)
                    }
                }
            }
        }
    }
}

/**
 * The held corner, several times larger, with a cross on the exact point. It floats above the finger, or below
 * it near the top of the screen, so the hand never covers it.
 */
@Composable
private fun Loupe(image: ImageBitmap, box: SelBox?, focus: Offset, finger: Offset, size: IntSize, shotWidth: Int) {
    val density = LocalDensity.current
    val radius = with(density) { 66.dp.toPx() }
    val away = with(density) { 135.dp.toPx() }
    val cx = finger.x.coerceIn(radius, (size.width - radius).coerceAtLeast(radius))
    val cy = if (finger.y - away - radius > 0f) finger.y - away else finger.y + away
    Canvas(Modifier.fillMaxSize()) {
        val center = Offset(cx, cy)
        val circle = Path().apply { addOval(Rect(center, radius)) }
        drawCircle(Color.Black, radius, center)
        clipPath(circle) {
            withTransform({
                translate(center.x - focus.x * LOUPE_ZOOM, center.y - focus.y * LOUPE_ZOOM)
                scale(LOUPE_ZOOM, LOUPE_ZOOM, Offset.Zero)
            }) {
                drawImage(image, dstSize = size, filterQuality = FilterQuality.None)
                if (box != null) {
                    drawRect(Color(0xFF1E88E5), Offset(box.l, box.t), Size(box.w, box.h), style = Stroke(1.5f.dp.toPx() / LOUPE_ZOOM))
                }
            }
            // The cross: white with a dark rim, to show on any picture.
            val arm = radius * 0.45f
            for ((color, width) in listOf(Color.Black to 3.dp.toPx(), Color.White to 1.dp.toPx())) {
                drawLine(color, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), width)
                drawLine(color, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), width)
            }
        }
        drawCircle(Color.White, radius, center, style = Stroke(3.dp.toPx()))
    }
    if (box != null) {
        val k = shotWidth.toFloat() / size.width
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color.Black.copy(alpha = 0.75f),
            modifier = Modifier.offset { IntOffset((cx - radius * 0.7f).toInt(), (cy + radius + 4).toInt()) },
        ) {
            Text(
                "${(box.w * k).toInt()} × ${(box.h * k).toInt()}",
                Modifier.padding(horizontal = 8.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

private const val LOUPE_ZOOM = 3.5f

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

