package com.appname.onehand.core.ui.pie

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appname.onehand.core.actions.PieIcon
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.ListGeometry
import com.appname.onehand.core.model.OpenAnimation
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.model.RectF
import kotlin.math.max
import kotlin.math.min

/*
 * The list theme renderer. It draws a ListGeometry and nothing else: rows with icon and text, an
 * optional grid of round buttons, two slider bars, and the extension column. It shares only a few
 * low-level helpers (icons, + and - buttons) with the pie renderer.
 */

private fun RectF.size() = Size(width, height)
private fun RectF.topLeft() = Offset(left, top)

/** One rounded row: icon on the left, text next to it. Used for slices and for extension tiles. */
private fun DrawScope.drawRow(
    rect: RectF, item: PieItemUi, painter: Painter?, highlighted: Boolean, hold: Boolean,
    st: PieStyle, alpha: Float, measurer: TextMeasurer, reserveRight: Float = 0f,
) {
    val grow = if (highlighted) 3.dp.toPx() else 0f
    val r = rect.inflate(grow, grow)
    val radius = min(st.cornerDp.dp.toPx(), r.height / 2f)
    if (st.shadowAlpha > 0f) {
        drawRoundRect(Color.Black, Offset(r.left, r.top + 3.dp.toPx()), r.size(), CornerRadius(radius), alpha = st.shadowAlpha * 0.5f * alpha)
    }
    val fill = if (highlighted) (if (hold) st.wedgeHold else st.wedgeHighlight) else st.wedge
    drawRoundRect(fill, r.topLeft(), r.size(), CornerRadius(radius), alpha = alpha)
    st.outline?.let { drawRoundRect(it, r.topLeft(), r.size(), CornerRadius(radius), alpha = alpha, style = Stroke(st.outlineWidthDp.dp.toPx())) }

    val color = if (highlighted) st.iconHighlight else st.icon
    val pad = max(12.dp.toPx(), radius * 0.55f)
    var textLeft = r.left + pad
    val iconSize = min(st.iconSizeDp.dp.toPx(), r.height * 0.56f)
    if (item.baseIcon !is PieIcon.Text) {
        drawPieIcon(item.baseIcon, painter, Offset(r.left + pad + iconSize / 2f, r.centerY), iconSize, color, alpha, measurer)
        textLeft += iconSize + 10.dp.toPx()
    }
    val layout = measurer.measure(
        item.customText ?: item.label,
        TextStyle(color = color, fontSize = st.listTextSp.sp, fontWeight = FontWeight.SemiBold),
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = max(1, (r.right - pad - reserveRight - textLeft).toInt())),
    )
    drawText(layout, topLeft = Offset(textLeft, r.centerY - layout.size.height / 2f), alpha = alpha)
}

private fun DrawScope.drawSliderRow(
    g: ListGeometry, slot: Int, value: Float, active: Boolean, painter: Painter?, hit: PieHit,
    st: PieStyle, alpha: Float,
) {
    val top = slot == 0
    val row = g.sliderRect(slot)
    val radius = row.height / 2f
    drawRoundRect(st.wedge, row.topLeft(), row.size(), CornerRadius(radius), alpha = alpha)
    st.outline?.let { drawRoundRect(it, row.topLeft(), row.size(), CornerRadius(radius), alpha = alpha, style = Stroke(st.outlineWidthDp.dp.toPx())) }

    val (tl, tr) = g.sliderTrack(slot)
    val thick = row.height * (if (active) 0.34f else 0.26f)
    val cy = row.centerY
    drawRoundRect(st.icon, Offset(tl, cy - thick / 2f), Size(tr - tl, thick), CornerRadius(thick / 2f), alpha = alpha * 0.22f)
    val vx = tl + (tr - tl) * value
    if (vx > tl) drawRoundRect(st.trackFill, Offset(tl, cy - thick / 2f), Size(vx - tl, thick), CornerRadius(thick / 2f), alpha = alpha)
    drawCircle(st.iconHighlight, thick * 0.55f, Offset(vx, cy), alpha = alpha)
    drawCircle(st.trackFill, thick * 0.55f, Offset(vx, cy), alpha = alpha, style = Stroke(2.dp.toPx()))

    if (painter != null) {
        val s = row.height * 0.5f
        translate(row.left + row.height / 2f - s / 2f, cy - s / 2f) {
            with(painter) { draw(Size(s, s), alpha = alpha, colorFilter = ColorFilter.tint(st.icon)) }
        }
    }
    if (g.sliderButtons) {
        val br = row.height * 0.34f
        drawStepButton(Offset(g.sliderMinusRect(slot).centerX, cy), br, false, hit is PieHit.SliderStep && hit.top == top && !hit.plus, st, alpha)
        drawStepButton(Offset(g.sliderPlusRect(slot).centerX, cy), br, true, hit is PieHit.SliderStep && hit.top == top && hit.plus, st, alpha)
    }
}

/** Draws the whole list menu for [state]. [dx] is the slide-in offset of the open animation. */
internal fun DrawScope.drawList(
    state: PieRenderState, g: ListGeometry, progress: Float, alpha: Float, dx: Float,
    rowPainters: List<Painter?>, buttonPainters: List<Painter?>, extPainters: List<Painter?>,
    topPainter: Painter?, bottomPainter: Painter?, measurer: TextMeasurer,
) {
    val st = state.style
    val hit = state.hit
    val extOpen = state.ext?.takeIf { it.items.isNotEmpty() }
    translate(dx, 0f) {
        // The strip next to the edge stays empty: a small marker shows where the finger came in.
        val edgeX = if (g.side == Edge.RIGHT) g.centerX - 5.dp.toPx() else g.centerX + 5.dp.toPx()
        drawRoundRect(
            st.wedge, Offset(edgeX - 1.5.dp.toPx(), g.centerY - 14.dp.toPx()), Size(3.dp.toPx(), 28.dp.toPx()),
            CornerRadius(1.5.dp.toPx()), alpha = alpha * 0.8f,
        )

        // Rows
        val n = state.items.size
        val hlRow = (hit as? PieHit.Slice)?.index
        for (i in 0 until n) {
            val lp = if (st.openAnimation == OpenAnimation.FAN && n > 1) ((progress - i * 0.4f / n) / 0.6f).coerceIn(0f, 1f) else 1f
            if (lp <= 0f) continue
            drawRow(g.rowRect(i), state.items[i], rowPainters.getOrNull(i), hlRow == i, state.holdActive && hlRow == i, st, alpha * lp, measurer)
        }

        // Round buttons and sliders are always there, also while an extension column is open beside the list.
        val hlButton = (hit as? PieHit.RingButton)?.index
        for (i in 0 until min(g.buttonCount, state.ringItems.size)) {
            val rect = g.buttonRect(i)
            val isHl = hlButton == i
            val r = rect.inflate(if (isHl) 2.dp.toPx() else 0f, if (isHl) 2.dp.toPx() else 0f)
            val c = Offset(r.centerX, r.centerY)
            drawCircle(if (isHl) st.wedgeHighlight else st.wedge, r.width / 2f, c, alpha = alpha)
            st.outline?.let { drawCircle(it, r.width / 2f, c, alpha = alpha, style = Stroke(st.outlineWidthDp.dp.toPx())) }
            drawPieIcon(
                state.ringItems[i].icon, buttonPainters.getOrNull(i), c, min(st.iconSizeDp.dp.toPx(), r.width * 0.5f),
                if (isHl) st.iconHighlight else st.icon, alpha, measurer,
                textBox = Size(r.width * 0.9f, r.width * 0.72f), textScale = st.textScale,
            )
        }
        if (g.showSliders) {
            listOf(0 to state.topSlider, 1 to state.bottomSlider).forEach { (slot, slider) ->
                slider ?: return@forEach
                val first = slot == 0
                val active = hit is PieHit.Slider && hit.top == first
                val value = if (active) (hit as PieHit.Slider).value else slider.value
                drawSliderRow(g, slot, value, active, if (first) topPainter else bottomPainter, hit, st, alpha)
            }
        }

        // The extension is a column of its own beside the list.
        if (extOpen != null) {
            val hlExt = (hit as? PieHit.Ext)?.index
            val hlClose = (hit as? PieHit.ExtClose)?.index
            extOpen.items.forEachIndexed { i, item ->
                val rect = g.extRect(extOpen.owner, extOpen.items.size, i)
                val rowHl = hlExt == i || hlClose == i
                drawRow(
                    rect, item, extPainters.getOrNull(i), rowHl, state.holdActive && hlExt == i, st, alpha, measurer,
                    reserveRight = if (extOpen.closable) rect.height else 0f,
                )
                // Recent apps: an X at the right end of the row closes the app.
                if (extOpen.closable) {
                    val x = g.extCloseRect(extOpen.owner, extOpen.items.size, i)
                    val over = hlClose == i
                    val c = Offset(x.centerX, x.centerY)
                    drawCircle(if (over) st.danger else st.icon, x.width / 2f, c, alpha = alpha * if (over) 1f else 0.16f)
                    val arm = x.width * 0.2f
                    val color = if (over) st.dangerOn else (if (rowHl) st.iconHighlight else st.icon)
                    val w = 2.2.dp.toPx()
                    drawLine(color, Offset(c.x - arm, c.y - arm), Offset(c.x + arm, c.y + arm), w, StrokeCap.Round, alpha = alpha)
                    drawLine(color, Offset(c.x - arm, c.y + arm), Offset(c.x + arm, c.y - arm), w, StrokeCap.Round, alpha = alpha)
                }
            }
        }
    }
}
