package com.appname.onehand.core.overlay

import android.graphics.Bitmap
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.appname.onehand.core.model.EdgeSnap
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.PlaylistAdd
import com.appname.onehand.core.model.BarPlacement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures

/** Why the picture of the screen was taken: it decides what the main buttons are. */
enum class SnipMode { FULL, OCR, SHELF }

enum class SnipAction { COPY, SHARE, SAVE, TEXT, PIN, SHELF, EDIT, LONG, STEP, GUIDE }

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
    /** The corner or edge the arrows move. */
    var picked by remember { mutableStateOf(BoxGrab.BR) }
    var sticky by remember { mutableStateOf(SnipChoices.sticky) }
    var nudging by remember { mutableStateOf(false) }
    var nudges by remember { mutableStateOf(0) }
    /** Where the button bar stays while an arrow is held, so it does not creep from under the finger. */
    var heldBarY by remember { mutableStateOf<Int?>(null) }
    /** Where the bar was dragged to by hand; forgotten when the selection changes. */
    var placedBarY by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(box) { placedBarY = null }
    var showAll by remember { mutableStateOf(showElements) }
    var barHeight by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val steps = remember { GuideStore.load(context).steps.size }
    val image = remember(shot) { shot.asImageBitmap() }
    // What the apps describe, plus what can be seen in the picture itself.
    val seen by produceState(emptyList<SelBox>(), shot) { value = withContext(Dispatchers.Default) { visualBlocks(shot) } }
    val candidates by rememberUpdatedState(elements + seen)

    fun cut(): Bitmap {
        val b = box
        if (b == null || size.width == 0 || size.height == 0) return shot
        val sx = shot.width.toFloat() / size.width
        val sy = shot.height.toFloat() / size.height
        // Rounded, so that one press of an arrow is exactly one pixel of the picture.
        val l = (b.l * sx).roundToInt().coerceIn(0, shot.width - 1)
        val t = (b.t * sy).roundToInt().coerceIn(0, shot.height - 1)
        val w = ((b.r * sx).roundToInt() - l).coerceIn(1, shot.width - l)
        val h = ((b.b * sy).roundToInt() - t).coerceIn(1, shot.height - t)
        return Bitmap.createBitmap(shot, l, t, w, h)
    }

    fun done(action: SnipAction) {
        val b = box
        val sx = if (size.width > 0) shot.width.toFloat() / size.width else 1f
        onDone(SnipResult(action, cut(), ((b?.l ?: 0f) * sx).toInt(), ((b?.t ?: 0f) * sx).toInt()))
    }

    fun nudge(dx: Int, dy: Int, minSide: Float) {
        val b = box ?: return
        if (size.width == 0) return
        val next = SelectionBox.drag(
            b, picked, dx * size.width.toFloat() / shot.width, dy * size.height.toFloat() / shot.height,
            size.width.toFloat(), size.height.toFloat(), minSide,
        )
        box = next
        val at = SelectionBox.held(next, picked, (next.l + next.r) / 2f, (next.t + next.b) / 2f) ?: return
        focus = Offset(at.first, at.second)
        finger = focus!!
        nudges++
    }

    // The magnifier stays a moment after the last arrow press.
    LaunchedEffect(nudges, nudging) {
        if (nudges > 0 && !nudging && !dragging) {
            delay(900)
            focus = null
        }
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
                    if (grab != BoxGrab.NONE && grab != BoxGrab.MOVE) picked = grab
                    val near = 9.dp.toPx()
                    val targets = if (w > 0f && h > 0f) {
                        val sx = w / shot.width
                        val sy = h / shot.height
                        candidates.map { SelBox(it.l * sx, it.t * sy, it.r * sx, it.b * sy) }
                            .filter { it.w >= minSide && it.h >= minSide }
                    } else {
                        emptyList()
                    }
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
                            val held = if (before != null) grab else BoxGrab.NONE
                            val free = if (before != null && held != BoxGrab.NONE) {
                                SelectionBox.drag(before, held, p.x - from.x, p.y - from.y, w, h, minSide)
                            } else {
                                SnipGeometry.fromCorners(from.x, from.y, p.x, p.y, w, h)
                            }
                            box = if (sticky) EdgeSnap.snap(free, held, targets, near, w, h) else free
                            change.consume()
                            look(p)
                        }
                    }
                    focus = null
                    dragging = false
                    // A tap right on a handle only chooses it for the arrows.
                    val onHandle = before != null && grab != BoxGrab.NONE && grab != BoxGrab.MOVE &&
                        SelectionBox.held(before, grab, (before.l + before.r) / 2f, (before.t + before.b) / 2f)
                            ?.let { hypot(it.first - from.x, it.second - from.y) <= 14.dp.toPx() } == true
                    if (!moved && !onHandle && w > 0f && h > 0f) {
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
                // The one the arrows move.
                SelectionBox.held(b, picked, cx, cy)?.let {
                    drawCircle(Color.White, 10.dp.toPx(), Offset(it.first, it.second))
                    drawCircle(Color(0xFFFFB300), 7.dp.toPx(), Offset(it.first, it.second))
                }
            } else {
                drawRect(veil.copy(alpha = 0.3f))
            }
        }

        val at = focus
        if (at != null && size.width > 0) Loupe(image, box, at, finger, size, shot.width)

        if (!dragging) {
            val b = box
            val reach = with(LocalDensity.current) { 16.dp.toPx() }
            val margin = 80f
            val y = when {
                size.height == 0 -> 0
                b == null -> (size.height - barHeight - margin).toInt()
                else -> BarPlacement.place(b.t, b.b, barHeight.toFloat(), size.height.toFloat(), reach, margin).toInt()
            }
            val barY = (heldBarY ?: placedBarY ?: y).coerceIn(0, maxOf(0, size.height - barHeight))
            val barNow by rememberUpdatedState(barY)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 8.dp,
                modifier = Modifier.offset { IntOffset(0, barY) }.padding(horizontal = 12.dp).fillMaxWidth()
                    .onSizeChanged { barHeight = it.height }
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                    // A grip to move the bar out of the way by hand.
                    Box(
                        Modifier.fillMaxWidth().height(18.dp).pointerInput(Unit) {
                            var at = 0f
                            detectVerticalDragGestures(onDragStart = { at = barNow.toFloat() }) { change, dy ->
                                change.consume()
                                at = (at + dy).coerceIn(0f, maxOf(0, size.height - barHeight).toFloat())
                                placedBarY = at.toInt()
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(44.dp, 5.dp).background(MaterialTheme.colorScheme.outline, CircleShape)) }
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
                                IconAct(Icons.Rounded.PlaylistAdd, R.string.guide_add) { done(SnipAction.STEP) }
                                if (steps > 0) IconAct(Icons.Rounded.FormatListNumbered, R.string.guide_open) { done(SnipAction.GUIDE) }
                            }
                        }
                        IconAct(Icons.Rounded.Visibility, R.string.snip_show_elements, selected = showAll) { showAll = !showAll }
                        IconAct(Icons.Rounded.Straighten, R.string.snip_sticky, selected = sticky) { sticky = !sticky; SnipChoices.sticky = sticky }
                        if (box != null) IconAct(Icons.Rounded.Fullscreen, R.string.snip_whole) { box = null }
                        IconAct(Icons.Rounded.Close, R.string.ocr_cancel, onClick = onCancel)
                    }
                    if (box != null) {
                        val minSide = with(LocalDensity.current) { 14.dp.toPx() }
                        val press = { down: Boolean ->
                            nudging = down
                            heldBarY = if (down) barY else null
                        }
                        // Arrows point the same way in Arabic.
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.snip_nudge), style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                                Arrow(Icons.Rounded.KeyboardArrowLeft, press) { nudge(-1, 0, minSide) }
                                Arrow(Icons.Rounded.KeyboardArrowUp, press) { nudge(0, -1, minSide) }
                                Arrow(Icons.Rounded.KeyboardArrowDown, press) { nudge(0, 1, minSide) }
                                Arrow(Icons.Rounded.KeyboardArrowRight, press) { nudge(1, 0, minSide) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Choices that stay while the app is running. */
private object SnipChoices {
    var sticky = true
}

/** One pixel on a press; holding it repeats. */
@Composable
private fun Arrow(icon: ImageVector, pressed: (Boolean) -> Unit, step: () -> Unit) {
    val onStep by rememberUpdatedState(step)
    val onPressed by rememberUpdatedState(pressed)
    val scope = rememberCoroutineScope()
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.padding(3.dp).size(42.dp).pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    onPressed(true)
                    onStep()
                    val repeat = scope.launch {
                        delay(350)
                        while (true) {
                            onStep()
                            delay(45)
                        }
                    }
                    try {
                        tryAwaitRelease()
                    } finally {
                        repeat.cancel()
                        onPressed(false)
                    }
                },
            )
        },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null) }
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

