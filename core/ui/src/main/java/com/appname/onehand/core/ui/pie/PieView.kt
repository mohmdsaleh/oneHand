package com.appname.onehand.core.ui.pie

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appname.onehand.core.actions.PieIcon
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.OpenAnimation
import com.appname.onehand.core.model.ListGeometry
import com.appname.onehand.core.model.PieGeometry
import com.appname.onehand.core.model.PieLayout
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.model.RingStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * One drawable item. [customText] is text the user typed for the button; [baseIcon] is the icon
 * without that text, used by the list theme which shows both.
 */
@Immutable
data class PieItemUi(
    val label: String,
    val icon: PieIcon,
    val customText: String? = null,
    val baseIcon: PieIcon = icon,
    /** ARGB color of the button; 0 means the theme color. */
    val tint: Long = 0L,
    /** Second line of a list row. */
    val subtitle: String? = null,
    /** Section title drawn on the edge above this row in the list. */
    val header: String? = null,
)

/** Color of a tile that is about to close a recent app. */
internal val CloseRed = Color(0xFFE53935)

fun PieItemUi.withTint(own: Long, ref: com.appname.onehand.core.model.ActionRef, auto: Boolean): PieItemUi =
    copy(tint = com.appname.onehand.core.model.ActionTint.pick(own, ref, auto))

fun com.appname.onehand.core.actions.ResolvedAction.toPieItem() = PieItemUi(title, icon, customText, listIcon, 0L, category.takeIf { it.isNotBlank() })

@Immutable
data class SliderUi(val label: String, val icon: ImageVector, val value: Float)

/** The extension of one slice: tiles fanned out around the pie. */
@Immutable
data class ExtensionUi(val owner: Int, val items: List<PieItemUi>, val closable: Boolean = false, val parent: ExtensionUi? = null) {
    /** This extension and the ones it grew out of, the innermost first. */
    fun chain(): List<ExtensionUi> = generateSequence(this) { it.parent }.toList().reversed()
}

enum class ChipAnchor { ABOVE_PIE, TOP_END }

/** Everything needed to draw one frame of the pie. Geometry is in the canvas' pixel space. */
@Immutable
data class PieRenderState(
    val geometry: PieLayout,
    val items: List<PieItemUi>,
    val style: PieStyle,
    val ringItems: List<PieItemUi> = emptyList(),
    val hit: PieHit = PieHit.None,
    val holdActive: Boolean = false,
    val holdLabel: String? = null,
    val topSlider: SliderUi? = null,
    val bottomSlider: SliderUi? = null,
    val centerTitle: String? = null,
    val centerSubtitle: String? = null,
    val ringStyle: RingStyle = RingStyle.FILLED,
    val drawScrim: Boolean = false,
    val showChip: Boolean = true,
    val chipAnchor: ChipAnchor = ChipAnchor.ABOVE_PIE,
    val ext: ExtensionUi? = null,
    /** The extension the hit tile belongs to; null means the one shown last. */
    val hitOwner: Int? = null,
) {
    private fun hitExt(): ExtensionUi? = ext?.chain()?.firstOrNull { it.owner == (hitOwner ?: ext.owner) } ?: ext

    /** The round pie geometry; only valid when the style is not the list. */
    val pie: PieGeometry get() = geometry as PieGeometry

    fun chipLabel(): String? = when (val h = hit) {
        is PieHit.Slice -> items.getOrNull(h.index)?.let { if (holdActive) holdLabel ?: it.label else it.label }
        is PieHit.RingButton -> ringItems.getOrNull(h.index)?.label
        is PieHit.Slider -> (if (h.top) topSlider else bottomSlider)?.let { "${it.label} ${(h.value * 100).roundToInt()}%" }
        is PieHit.SliderStep -> (if (h.top) topSlider else bottomSlider)?.let { "${it.label} ${if (h.plus) "+" else "−"}" }
        is PieHit.ExtClose -> hitExt()?.items?.getOrNull(h.index)?.let { holdLabel ?: it.label }
        is PieHit.Ext -> hitExt()?.items?.getOrNull(h.index)?.let { if (holdActive) holdLabel ?: it.label else it.label }
        PieHit.None -> null
    }
}

/** Painter for vector and bitmap icons; text icons have none and are drawn with text. */
@Composable
fun rememberPieIconPainter(icon: PieIcon): Painter? = when (icon) {
    is PieIcon.Vector -> rememberVectorPainter(icon.image)
    is PieIcon.Bitmap -> remember(icon.image) { BitmapPainter(icon.image) }
    is PieIcon.Text -> null
}

/** Draws the pie (slices, outer ring, arc sliders, center and name chip) with Canvas paths. */
@Composable
fun PieView(state: PieRenderState, modifier: Modifier = Modifier, progress: Float = 1f) {
    val listMode = state.geometry is ListGeometry
    val itemPainters = state.items.map { rememberPieIconPainter(if (listMode) it.baseIcon else it.icon) }
    val ringPainters = state.ringItems.map { rememberPieIconPainter(it.icon) }
    val extPainters = state.ext?.chain().orEmpty().map { e -> e.items.map { rememberPieIconPainter(if (listMode) it.baseIcon else it.icon) } }
    val topPainter = state.topSlider?.let { rememberVectorPainter(it.icon) }
    val bottomPainter = state.bottomSlider?.let { rememberVectorPainter(it.icon) }
    val measurer = rememberTextMeasurer()

    Canvas(modifier) {
        val layout = state.geometry
        val st = state.style
        val p = progress.coerceIn(0f, 1f)
        if (state.drawScrim) drawRect(Color.Black.copy(alpha = st.scrimAlpha * p))

        val anim = st.openAnimation
        val alphaAll = when (anim) {
            OpenAnimation.FADE, OpenAnimation.POP, OpenAnimation.BOUNCE, OpenAnimation.SPIN -> p
            else -> min(1f, p * 2.5f)
        }
        val scaleAll = when (anim) {
            OpenAnimation.POP -> 0.55f + 0.45f * p
            OpenAnimation.BOUNCE -> 0.4f + 0.6f * com.appname.onehand.core.model.ThemeSchedule.bounce(p)
            else -> 1f
        }
        val spin = if (anim == OpenAnimation.SPIN) (1f - p) * (if (layout.side == Edge.RIGHT) -70f else 70f) else 0f
        val dx = if (anim == OpenAnimation.SLIDE) (1f - p) * layout.outerExtent * (if (layout.side == Edge.RIGHT) 1f else -1f) else 0f
        val cx = layout.centerX + dx
        val cy = layout.centerY

        if (layout is ListGeometry) {
            withTransform({ scale(scaleAll, scaleAll, Offset(cx, cy)) }) {
                drawList(state, layout, p, alphaAll, dx, itemPainters, ringPainters, extPainters, topPainter, bottomPainter, measurer)
            }
            if (state.showChip) drawChip(state, cx, cy, scaleAll, alphaAll, measurer)
            return@Canvas
        }
        val g = state.pie
        withTransform({ scale(scaleAll, scaleAll, Offset(cx, cy)); rotate(spin, Offset(cx, cy)) }) {
            drawSlices(state, cx, cy, p, alphaAll, itemPainters, measurer)
            val chain = state.ext?.chain().orEmpty()
            val root = chain.firstOrNull()
            val rootInRing = root != null && com.appname.onehand.core.model.ExtOwner.band(root.owner) == 0
            // A slice's extension takes the place of the outer ring; an outer-ring button's extension is a band outside it,
            // and a tile that opens a ring adds one more band beyond that.
            if (rootInRing) drawExtension(state, root!!, cx, cy, alphaAll, extPainters.getOrNull(0).orEmpty(), measurer)
            else if (g.ringEnabled) drawRing(state, cx, cy, p, alphaAll, ringPainters, topPainter, bottomPainter, measurer)
            chain.forEachIndexed { i, e -> if (!(i == 0 && rootInRing)) drawExtension(state, e, cx, cy, alphaAll, extPainters.getOrNull(i).orEmpty(), measurer) }
            drawCenter(state, cx, cy, alphaAll, measurer)
            if (g.slidersStraight) drawStraightSliders(state, g, alphaAll, topPainter, bottomPainter)
        }
        if (state.showChip) drawChip(state, cx, cy, scaleAll, alphaAll, measurer)
    }
}

private fun degOf(rad: Float) = rad * 180f / PI.toFloat()
private fun radOf(deg: Float) = deg * PI.toFloat() / 180f

/** Remembers the font size found for a piece of text in a box, so the fitting runs once, not every frame. */
private object TextFit {
    private val cache = object : LinkedHashMap<String, Float>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?) = size > 256
    }

    @Synchronized fun get(key: String): Float? = cache[key]
    @Synchronized fun put(key: String, value: Float) { cache[key] = value }
}

/**
 * Draws [text] centered in [box] at the largest font size that fits, wrapping onto up to three lines.
 * [scale] is the user's text size setting (1 = automatic). The font never goes below 9 sp, so the
 * text stays readable; text that still doesn't fit at that size is cut with an ellipsis.
 */
internal fun DrawScope.drawFittedText(
    text: String, center: Offset, box: Size, color: Color, alpha: Float, measurer: TextMeasurer, scale: Float = 1f,
) {
    val boxW = max(1f, box.width)
    val boxH = max(1f, box.height)
    val floorPx = 9.sp.toPx()
    val ceilPx = min(boxH * 0.72f, 30.sp.toPx()) * scale.coerceIn(0.4f, 3f)
    val key = "$text|${boxW.toInt()}|${boxH.toInt()}|${(scale * 100).toInt()}|${density.toInt()}"
    fun styleOf(px: Float) = TextStyle(color = color, fontSize = px.toSp(), fontWeight = FontWeight.Bold, lineHeight = (px * 1.05f).toSp())
    fun constraints() = Constraints(maxWidth = max(1, boxW.toInt()))

    val chosen = TextFit.get(key) ?: run {
        var px = max(ceilPx, floorPx)
        var found = floorPx
        while (px >= floorPx) {
            val l = measurer.measure(text, styleOf(px), maxLines = 3, overflow = TextOverflow.Clip, constraints = constraints())
            if (!l.didOverflowWidth && !l.didOverflowHeight && l.size.height <= boxH * 1.1f) {
                found = px
                break
            }
            px *= 0.92f
        }
        found.also { TextFit.put(key, it) }
    }
    val layout = measurer.measure(text, styleOf(chosen), maxLines = 3, overflow = TextOverflow.Ellipsis, constraints = constraints())
    drawText(
        layout,
        topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
        alpha = alpha,
    )
}

internal fun DrawScope.drawPieIcon(
    icon: PieIcon, painter: Painter?, center: Offset, sizePx: Float, color: Color, alpha: Float, measurer: TextMeasurer,
    textBox: Size? = null, textScale: Float = 1f,
) {
    if (icon is PieIcon.Text) {
        drawFittedText(icon.text, center, textBox ?: Size(sizePx * 1.7f, sizePx * 1.3f), color, alpha, measurer, textScale)
        return
    }
    painter ?: return
    translate(center.x - sizePx / 2f, center.y - sizePx / 2f) {
        with(painter) {
            draw(Size(sizePx, sizePx), alpha = alpha, colorFilter = if (icon is PieIcon.Bitmap) null else ColorFilter.tint(color))
        }
    }
}

private fun DrawScope.drawSlices(
    state: PieRenderState, cx: Float, cy: Float, p: Float, alphaAll: Float,
    painters: List<Painter?>, measurer: TextMeasurer,
) {
    val g = state.pie
    val st = state.style
    val n = state.items.size
    if (n == 0) return
    val r1 = g.holeRadius
    val r2 = g.radius
    val corner = st.cornerDp.dp.toPx()
    val gapDeg = degOf(st.gapDp.dp.toPx() / max(1f, (r1 + r2) / 2f))
    val stagger = if (n > 1) 0.35f / n else 0f
    val hl = (state.hit as? PieHit.Slice)?.index

    for (i in 0 until n) {
        val lp = if (st.openAnimation == OpenAnimation.FAN) {
            ((p - i * stagger) / (1f - (n - 1) * stagger)).coerceIn(0f, 1f)
        } else 1f
        if (lp <= 0f) continue
        val isHl = hl == i
        // The highlighted slice grows, but never into the gap in front of the ring and its sliders.
        val grow = if (isHl) min((r2 - r1) * (st.highlightScale - 1f), g.ringGap * 0.7f) else 0f
        val outerR = r1 + (r2 - r1) * lp + grow * lp
        val t0 = g.sliceStart(i) + gapDeg / 2f
        val t1 = g.sliceEnd(i) - gapDeg / 2f
        val sa = g.screenAngle(t0)
        val sb = g.screenAngle(t1)
        val path = annularSectorPath(cx, cy, r1, outerR, min(sa, sb), max(sa, sb), corner)
        val a = alphaAll * lp
        if (st.shadowAlpha > 0f) {
            translate(0f, 3.dp.toPx()) { drawPath(path, Color.Black, alpha = st.shadowAlpha * 0.55f * a) }
        }
        val fill = st.itemFill(if (isHl) (if (state.holdActive) st.wedgeHold else st.wedgeHighlight) else st.wedge, state.items[i], isHl)
        drawPath(path, fill, alpha = a)
        st.outline?.let { drawPath(path, it, alpha = a, style = Stroke(st.outlineWidthDp.dp.toPx())) }

        val iconPx = st.iconSizeDp.dp.toPx() * (if (isHl) 1.12f else 1f)
        val center = polar(cx, cy, (r1 + outerR) / 2f, g.screenAngle(g.sliceCenter(i)))
        val tint = contentOn(fill, state.items[i], if (isHl) st.iconHighlight else st.icon)
        val icon = state.items[i].icon
        val arcPx = radOf(g.perSliceDeg) * ((r1 + outerR) / 2f)
        val textBox = Size((outerR - r1) * 0.8f, min(arcPx * 0.8f, (outerR - r1) * 0.55f))
        if (st.showLabels) {
            val layout = measurer.measure(
                state.items[i].label,
                TextStyle(color = tint, fontSize = (10f * st.textScale).sp, fontWeight = FontWeight.Medium),
                overflow = TextOverflow.Ellipsis, maxLines = 1,
                constraints = Constraints(maxWidth = max(1, ((outerR - r1) * 1.2f).toInt())),
            )
            val shift = layout.size.height / 2f
            drawPieIcon(icon, painters[i], center.copy(y = center.y - shift), iconPx, tint, a, measurer, textBox, st.textScale)
            drawText(
                layout,
                topLeft = Offset(center.x - layout.size.width / 2f, center.y - shift + iconPx / 2f + 1.dp.toPx()),
                alpha = a,
            )
        } else {
            drawPieIcon(icon, painters[i], center, iconPx, tint, a, measurer, textBox, st.textScale)
        }
    }
}

private fun DrawScope.drawRing(
    state: PieRenderState, cx: Float, cy: Float, p: Float, alphaAll: Float,
    painters: List<Painter?>, topPainter: Painter?, bottomPainter: Painter?, measurer: TextMeasurer,
) {
    val g = state.pie
    val st = state.style
    val rp = if (st.openAnimation == OpenAnimation.FAN) ((p - 0.3f) / 0.7f).coerceIn(0f, 1f) else 1f
    if (rp <= 0f) return
    val a = alphaAll * rp
    val mid = g.ringInner + g.ringWidth / 2f
    val iconBase = st.iconSizeDp.dp.toPx() * 0.85f

    val hlButton = (state.hit as? PieHit.RingButton)?.index
    for (i in 0 until min(g.ringButtonCount, state.ringItems.size)) {
        val c = polar(cx, cy, mid, g.screenAngle(g.buttonCenter(i)))
        val arcLen = radOf(g.perButtonDeg) * mid
        var br = min(g.ringWidth * 0.46f, arcLen * 0.44f) * rp
        val isHl = hlButton == i
        if (isHl) br *= 1.15f
        val fill = st.itemFill(if (isHl) st.wedgeHighlight else st.wedge, state.ringItems[i], isHl)
        when (state.ringStyle) {
            RingStyle.FILLED -> drawCircle(fill, br, c, alpha = a)
            RingStyle.OUTLINED -> {
                if (isHl) drawCircle(fill, br, c, alpha = a)
                drawCircle(if (isHl) st.wedgeHighlight else st.icon.copy(alpha = 0.6f), br, c, alpha = a, style = Stroke(2.dp.toPx()))
            }

            RingStyle.DOTS -> drawCircle(fill, if (isHl) br else br * 0.62f, c, alpha = a)
        }
        st.outline?.let { if (state.ringStyle == RingStyle.FILLED) drawCircle(it, br, c, alpha = a, style = Stroke(st.outlineWidthDp.dp.toPx())) }
        val showIcon = state.ringStyle != RingStyle.DOTS || isHl
        val ringIcon = state.ringItems[i].icon
        // Text fills the button; it is fitted to a box inside the circle, not to the small icon size.
        val textBox = Size(br * 2f * 0.9f, br * 2f * 0.74f)
        if (showIcon) {
            drawPieIcon(ringIcon, painters[i], c, min(iconBase, br * 1.15f), contentOn(fill, state.ringItems[i], if (isHl) st.iconHighlight else st.icon), a, measurer, textBox, st.textScale)
        } else {
            drawPieIcon(ringIcon, painters[i], c, min(iconBase, br * 1.15f) * 0.7f, st.icon, a, measurer, textBox, st.textScale)
        }
    }

    val hlSlider = state.hit as? PieHit.Slider
    state.topSlider?.let { s ->
        val v = if (hlSlider?.top == true) hlSlider.value else s.value
        drawArcSlider(g, st, cx, cy, g.sliderRadius(true), top = true, value = v, active = hlSlider?.top == true, painter = topPainter, alpha = a, hit = state.hit)
    }
    state.bottomSlider?.let { s ->
        val v = if (hlSlider?.top == false) hlSlider.value else s.value
        drawArcSlider(g, st, cx, cy, g.sliderRadius(false), top = false, value = v, active = hlSlider?.top == false, painter = bottomPainter, alpha = a, hit = state.hit)
    }
}

/**
 * Straight sliders: a vertical or horizontal bar beside the pie with a track, a fill, a thumb, the
 * slider's icon outside one end and, when turned on, a + and a - button at its ends.
 */
private fun DrawScope.drawStraightSliders(
    state: PieRenderState, g: PieGeometry, alpha: Float, topPainter: Painter?, bottomPainter: Painter?,
) {
    val st = state.style
    val hit = state.hit
    val horizontal = g.sliderStyle == com.appname.onehand.core.model.SliderStyle.HORIZONTAL
    for (slot in 0..1) {
        val r = g.lineRect(slot) ?: continue
        val slider = (if (slot == 0) state.topSlider else state.bottomSlider) ?: continue
        val first = slot == 0
        val active = hit is PieHit.Slider && hit.top == first
        val value = if (active) (hit as PieHit.Slider).value else slider.value
        val (a, b) = g.lineTrack(slot) ?: continue
        val th = g.lineThickness * (if (active) 1.25f else 1f)
        val radius = th / 2f

        // Background capsule over the whole bar, the step buttons included.
        val pad = th * 0.18f
        val bgLeft = r.left - (if (horizontal) pad else pad)
        drawRoundRect(
            st.track, Offset(bgLeft, r.top - pad), Size(r.width + pad * 2f, r.height + pad * 2f),
            CornerRadius(radius + pad), alpha = alpha,
        )
        st.outline?.let {
            drawRoundRect(it, Offset(bgLeft, r.top - pad), Size(r.width + pad * 2f, r.height + pad * 2f), CornerRadius(radius + pad), alpha = alpha, style = Stroke(st.outlineWidthDp.dp.toPx()))
        }

        if (horizontal) {
            val cy = r.centerY
            drawRoundRect(st.icon, Offset(a, cy - th / 2f), Size(b - a, th), CornerRadius(radius), alpha = alpha * 0.2f)
            val vx = a + (b - a) * value
            if (vx > a) drawRoundRect(st.trackFill, Offset(a, cy - th / 2f), Size(vx - a, th), CornerRadius(radius), alpha = alpha)
            drawCircle(st.iconHighlight, th * 0.6f, Offset(vx, cy), alpha = alpha)
            drawCircle(st.trackFill, th * 0.6f, Offset(vx, cy), alpha = alpha, style = Stroke(2.dp.toPx()))
        } else {
            val cx = r.centerX
            drawRoundRect(st.icon, Offset(cx - th / 2f, a), Size(th, b - a), CornerRadius(radius), alpha = alpha * 0.2f)
            val vy = b - (b - a) * value
            if (vy < b) drawRoundRect(st.trackFill, Offset(cx - th / 2f, vy), Size(th, b - vy), CornerRadius(radius), alpha = alpha)
            drawCircle(st.iconHighlight, th * 0.6f, Offset(cx, vy), alpha = alpha)
            drawCircle(st.trackFill, th * 0.6f, Offset(cx, vy), alpha = alpha, style = Stroke(2.dp.toPx()))
        }

        if (g.lineStepSize > 0f) {
            for (plus in listOf(true, false)) {
                val (sx, sy) = g.lineStepCenter(slot, plus) ?: continue
                val hovered = hit is PieHit.SliderStep && hit.top == first && hit.plus == plus
                drawStepButton(Offset(sx, sy), g.lineStepSize * 0.4f, plus, hovered, st, alpha)
            }
        }

        // The slider's icon sits just outside the bar, at the end that is away from the screen edge or at its top.
        val painter = if (first) topPainter else bottomPainter
        if (painter != null) {
            val s = max(th * 1.5f, 14.dp.toPx())
            val ix: Float
            val iy: Float
            if (horizontal) {
                ix = if (g.side == Edge.RIGHT) r.left - pad - s * 0.7f else r.right + pad + s * 0.7f
                iy = r.centerY
            } else {
                ix = r.centerX
                iy = r.top - pad - s * 0.7f
            }
            translate(ix - s / 2f, iy - s / 2f) {
                with(painter) { draw(Size(s, s), alpha = alpha, colorFilter = ColorFilter.tint(st.icon)) }
            }
        }
    }
}

/** Round + or - button used by the arc and the list sliders. */
internal fun DrawScope.drawStepButton(c: Offset, radius: Float, plus: Boolean, hovered: Boolean, st: PieStyle, alpha: Float) {
    drawCircle(if (hovered) st.wedgeHighlight else st.track, radius * (if (hovered) 1.12f else 1f), c, alpha = alpha)
    st.outline?.let { drawCircle(it, radius, c, alpha = alpha, style = Stroke(st.outlineWidthDp.dp.toPx())) }
    val color = if (hovered) st.iconHighlight else st.icon
    val arm = radius * 0.5f
    val w = 2.4.dp.toPx()
    drawLine(color, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), w, StrokeCap.Round, alpha = alpha)
    if (plus) drawLine(color, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), w, StrokeCap.Round, alpha = alpha)
}

/** The extension band: one tile per item around the pie, centered on the slice that owns it. */
private fun DrawScope.drawExtension(
    state: PieRenderState, ext: ExtensionUi, cx: Float, cy: Float, alpha: Float, painters: List<Painter?>, measurer: TextMeasurer,
) {
    val g = state.pie
    val st = state.style
    val n = ext.items.size
    if (n == 0) return
    val per = g.extPerItemDeg(n)
    val start = g.extStart(ext.owner, n)
    val r1 = g.extInner(ext.owner)
    val r2 = g.extOuter(ext.owner)
    val gapDeg = degOf(3.dp.toPx() / max(1f, (r1 + r2) / 2f))
    val corner = min(st.cornerDp.dp.toPx(), (r2 - r1) / 2.4f)
    val hl = if ((state.hitOwner ?: state.ext?.owner) == ext.owner) (state.hit as? PieHit.Ext)?.index else null
    for (i in 0 until n) {
        val isHl = hl == i
        val grow = if (isHl) (r2 - r1) * 0.22f else 0f
        val a0 = g.screenAngle(start + per * i + gapDeg / 2f)
        val a1 = g.screenAngle(start + per * (i + 1) - gapDeg / 2f)
        val path = annularSectorPath(cx, cy, r1 - grow * 0.4f, r2 + grow, min(a0, a1), max(a0, a1), corner)
        if (st.shadowAlpha > 0f) translate(0f, 3.dp.toPx()) { drawPath(path, Color.Black, alpha = st.shadowAlpha * 0.5f * alpha) }
        // Holding a recent app closes it, so the tile turns red while that is what lifting the finger will do.
        val closing = isHl && state.holdActive && ext.closable
        val fill = if (closing) CloseRed else st.itemFill(if (isHl) (if (state.holdActive) st.wedgeHold else st.wedgeHighlight) else st.wedge, ext.items[i], isHl)
        drawPath(path, fill, alpha = alpha)
        st.outline?.let { drawPath(path, it, alpha = alpha, style = Stroke(st.outlineWidthDp.dp.toPx())) }
        val c = polar(cx, cy, (r1 + r2) / 2f, g.screenAngle(g.extItemCenter(ext.owner, n, i)))
        val size = min((r2 - r1) * 0.62f, st.iconSizeDp.dp.toPx() * 1.15f) * (if (isHl) 1.15f else 1f)
        val arcPx = radOf(per) * ((r1 + r2) / 2f)
        val textBox = Size((r2 - r1) * 0.9f, min(arcPx * 0.85f, (r2 - r1) * 0.8f))
        drawPieIcon(ext.items[i].icon, painters.getOrNull(i), c, size, if (closing) Color.White else contentOn(fill, ext.items[i], if (isHl) st.iconHighlight else st.icon), alpha, measurer, textBox, st.textScale)
    }
}

private fun DrawScope.drawArcSlider(
    g: PieGeometry, st: PieStyle, cx: Float, cy: Float, r: Float,
    top: Boolean, value: Float, active: Boolean, painter: Painter?, alpha: Float, hit: PieHit,
) {
    if (g.sliderSpanDeg <= 0f) return
    val width = if (active) g.sliderStrokeActive else g.sliderStroke
    val topLeft = Offset(cx - r, cy - r)
    val size = Size(r * 2f, r * 2f)
    val zero = g.screenAngle(g.sliderAngle(top, 0f))
    val one = g.screenAngle(g.sliderAngle(top, 1f))
    val cur = g.screenAngle(g.sliderAngle(top, value))
    drawArc(st.track, min(zero, one), abs(one - zero), false, topLeft, size, alpha = alpha, style = Stroke(width, cap = StrokeCap.Round))
    if (value > 0.001f) {
        drawArc(st.trackFill, min(zero, cur), abs(cur - zero), false, topLeft, size, alpha = alpha, style = Stroke(width, cap = StrokeCap.Round))
    }
    st.outline?.let {
        drawArc(it, min(zero, one), abs(one - zero), false, topLeft, size, alpha = alpha, style = Stroke(st.outlineWidthDp.dp.toPx()))
    }
    val thumb = polar(cx, cy, r, cur)
    drawCircle(st.iconHighlight, width * 0.22f, thumb, alpha = alpha)
    if (g.sliderStepDeg > 0f) {
        for (plus in listOf(true, false)) {
            val c = polar(cx, cy, r, g.screenAngle(g.stepButtonAngle(top, plus)))
            val hovered = hit is PieHit.SliderStep && hit.top == top && hit.plus == plus
            drawStepButton(c, g.ringWidth * (if (g.slidersStacked) 0.22f else 0.27f), plus, hovered, st, alpha)
        }
    } else if (painter != null) {
        val iconPos = polar(cx, cy, r, zero)
        val covered = value > 0.02f
        translate(iconPos.x - width * 0.36f, iconPos.y - width * 0.36f) {
            with(painter) {
                draw(Size(width * 0.72f, width * 0.72f), alpha = alpha, colorFilter = ColorFilter.tint(if (covered) st.iconHighlight else st.icon))
            }
        }
    }
}

private fun DrawScope.drawCenter(state: PieRenderState, cx: Float, cy: Float, alpha: Float, measurer: TextMeasurer) {
    val title = state.centerTitle ?: return
    val g = state.pie
    val r1 = g.holeRadius
    if (r1 < 28.dp.toPx()) return
    val dir = if (g.side == Edge.RIGHT) -1f else 1f
    val maxW = max(1, (r1 * 0.9f).toInt())
    val t = measurer.measure(
        title,
        TextStyle(color = state.style.centerText, fontSize = (r1 * 0.30f).toSp(), fontWeight = FontWeight.Bold),
        overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = maxW),
    )
    val sub = state.centerSubtitle?.let {
        measurer.measure(
            it,
            TextStyle(color = state.style.centerText.copy(alpha = 0.75f), fontSize = (r1 * 0.15f).toSp(), fontWeight = FontWeight.Medium),
            overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = maxW),
        )
    }
    val totalH = t.size.height + (sub?.size?.height ?: 0)
    val centerX = cx + dir * r1 * 0.5f
    var y = cy - totalH / 2f
    drawText(t, topLeft = Offset(centerX - t.size.width / 2f, y), alpha = alpha)
    y += t.size.height
    sub?.let { drawText(it, topLeft = Offset(centerX - it.size.width / 2f, y), alpha = alpha) }
}

private fun DrawScope.drawChip(state: PieRenderState, cx: Float, cy: Float, scale: Float, alpha: Float, measurer: TextMeasurer) {
    val label = state.chipLabel() ?: return
    val st = state.style
    val layout = measurer.measure(
        label,
        TextStyle(color = st.chipText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = max(1, (size.width * 0.8f).toInt())),
    )
    val padH = 14.dp.toPx()
    val padV = 7.dp.toPx()
    val w = layout.size.width + padH * 2
    val h = layout.size.height + padV * 2
    val g = state.geometry
    val margin = 12.dp.toPx()
    val left: Float
    val top: Float
    if (state.chipAnchor == ChipAnchor.TOP_END) {
        left = size.width - margin - w
        top = margin
    } else {
        var t = cy - g.outerExtent * scale - margin - h
        if (t < margin) t = cy + g.outerExtent * scale + margin
        top = t
        left = if (g.side == Edge.RIGHT) (g.centerX - 16.dp.toPx() - w) else (g.centerX + 16.dp.toPx())
    }
    drawRoundRect(st.chipBackground, Offset(left, top), Size(w, h), CornerRadius(h / 2f), alpha = alpha)
    drawText(layout, topLeft = Offset(left + padH, top + padV), alpha = alpha)
}
