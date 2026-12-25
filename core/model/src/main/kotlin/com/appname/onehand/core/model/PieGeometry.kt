package com.appname.onehand.core.model

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Polar coordinates in "pie space": theta 0 points straight into the screen, -90 is up, +90 is down. */
data class Polar(val distance: Float, val theta: Float)

/** Axis-aligned rectangle in pixels (kept here so the model stays free of Android and Compose). */
data class RectF(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom
    fun inflate(dx: Float, dy: Float) = RectF(left - dx, top - dy, right + dx, bottom + dy)
}

/** Result of hit-testing a point against the pie. */
sealed interface PieHit {
    data object None : PieHit
    data class Slice(val index: Int) : PieHit
    data class RingButton(val index: Int) : PieHit

    /** On a slider. [top] is the first slider (the "top" setting), false the second one. */
    data class Slider(val top: Boolean, val value: Float) : PieHit

    /** On the + or - button of a slider. */
    data class SliderStep(val top: Boolean, val plus: Boolean) : PieHit
    data class Ext(val index: Int) : PieHit

    /** On the X button of extension tile [index] (the list shows one on each recent app). */
    data class ExtClose(val index: Int) : PieHit
}

/**
 * Pure geometry of a pie anchored on a screen edge. All lengths are in pixels.
 *
 * The pie is a half-disc whose flat side lies on the edge. Slices are annular sectors
 * between [holeRadius] and [radius]; the optional outer ring lies between [ringInner]
 * and [ringOuter] and holds buttons and two arc sliders.
 *
 * The sliders can sit one at each end of the ring, or both together at the top or the bottom. Together
 * they share one stretch of the ring and sit one above the other, in two lanes, so they read as one block.
 */
data class PieGeometry(
    override val side: Edge,
    override val centerX: Float,
    override val centerY: Float,
    val radius: Float,
    val holeFraction: Float,
    val sliceCount: Int,
    val fillEdge: Boolean = false,
    val ringEnabled: Boolean = false,
    val ringGap: Float = 0f,
    val ringWidth: Float = 0f,
    val ringButtonCount: Int = 0,
    val slidersEnabled: Boolean = false,
    val flick: Boolean = false,
    /** Keep room for the extension band even when the outer ring is off. */
    val extReserve: Boolean = false,
    val sliderLayout: SliderLayout = SliderLayout.SPLIT,
    val sliderLengthPercent: Int = 20,
    val sliderButtons: Boolean = false,
    /** False hides the first ("top") or the second ("bottom") slider. */
    val topSliderOn: Boolean = true,
    val bottomSliderOn: Boolean = true,
    val sliderStyle: SliderStyle = SliderStyle.ARC,
    /** Length of a straight slider, percent of [radius]. */
    val sliderLinePercent: Int = 100,
    val sliderThicknessPercent: Int = 100,
    /** Room for a second outer band, where an outer-ring button fans out the ring it opens. */
    val ext2Reserve: Boolean = false,
    /** Room for a third outer band, where a tile of a second-band extension fans out its own ring. */
    val ext3Reserve: Boolean = false,
    /** Distance of straight sliders from the screen edge, px; negative picks it automatically. */
    val sliderEdgeGap: Float = -1f,
) : PieLayout {
    val holeRadius: Float get() = radius * holeFraction.coerceIn(0f, 0.85f)
    val ringInner: Float get() = radius + ringGap
    val ringOuter: Float get() = ringInner + ringWidth

    /** The second outer band: sits outside the first ring and keeps it visible. */
    val ring2Inner: Float get() = ringOuter + ringGap / 2f
    val ring2Outer: Float get() = ring2Inner + ringWidth

    /** Inner and outer radius of the band an extension of [owner] is drawn in. */
    val ring3Inner: Float get() = ring2Outer + ringGap / 2f
    val ring3Outer: Float get() = ring3Inner + ringWidth

    fun bandInner(band: Int): Float = when (band) { 0 -> ringInner; 1 -> ring2Inner; else -> ring3Inner }
    fun bandOuter(band: Int): Float = when (band) { 0 -> ringOuter; 1 -> ring2Outer; else -> ring3Outer }
    fun extInner(owner: Int): Float = bandInner(ExtOwner.band(owner))
    fun extOuter(owner: Int): Float = bandOuter(ExtOwner.band(owner))

    override val outerExtent: Float
        get() = when {
            ext3Reserve && ringEnabled -> ring3Outer
            ext2Reserve && ringEnabled -> ring2Outer
            ringEnabled || extReserve -> ringOuter
            else -> radius
        }

    override val keepsExtensionOverControls: Boolean get() = false

    override val hasExtClose: Boolean get() = false

    override val isEmpty: Boolean
        get() = sliceCount == 0 && !(ringEnabled && ringButtonCount > 0) && sliderSpanDeg <= 0f && !slidersStraight

    override fun extCloseAt(x: Float, y: Float, owner: Int, count: Int, index: Int): Boolean = false

    val perSliceDeg: Float
        get() = when {
            sliceCount <= 0 -> 0f
            fillEdge -> 180f / sliceCount
            else -> min(MAX_SLICE_DEG, 180f / sliceCount)
        }

    val sliceTotalDeg: Float get() = perSliceDeg * sliceCount

    fun sliceStart(index: Int): Float = -sliceTotalDeg / 2f + index * perSliceDeg
    fun sliceEnd(index: Int): Float = sliceStart(index) + perSliceDeg
    fun sliceCenter(index: Int): Float = sliceStart(index) + perSliceDeg / 2f

    val ringSpanDeg: Float
        get() = if (fillEdge) 180f else min(180f, max(sliceTotalDeg + 60f, 120f))

    // ------------------------------------------------------------------ arc sliders

    private val anySlider: Boolean get() = slidersEnabled && (topSliderOn || bottomSliderOn)

    /** Arc sliders on the outer ring. */
    private val slidersOn: Boolean get() = anySlider && ringEnabled && sliderStyle == SliderStyle.ARC

    /** Straight sliders: bars beside the pie. They don't need the outer ring. */
    val slidersStraight: Boolean get() = anySlider && sliderStyle != SliderStyle.ARC
    private val activeSliders: Int get() = (if (topSliderOn) 1 else 0) + (if (bottomSliderOn) 1 else 0)

    /** Whether the slider ([top] = the first one) is shown, whatever its shape. */
    fun sliderOn(top: Boolean): Boolean = (slidersOn || slidersStraight) && (if (top) topSliderOn else bottomSliderOn)

    private val thickFactor: Float get() = (sliderThicknessPercent / 100f).coerceIn(0.4f, 3f)
    private val midRadius: Float get() = max(1f, ringInner + ringWidth / 2f)
    private fun arcDeg(px: Float, atRadius: Float = midRadius): Float = (px / max(1f, atRadius)) * 180f / PI.toFloat()

    /** True when both sliders share one stretch of the ring, in two lanes. */
    val slidersStacked: Boolean get() = sliderLayout != SliderLayout.SPLIT && activeSliders == 2

    private fun laneRadius(outer: Boolean): Float = ringInner + ringWidth * (if (outer) 0.77f else 0.23f)

    /**
     * Radius of the arc a slider is drawn on. A single slider uses the middle of the ring. Stacked
     * sliders use the outer and the inner lane; the first ("top") slider is the one that looks higher on
     * screen: the outer lane at the top of the ring, the inner lane at the bottom.
     */
    fun sliderRadius(top: Boolean): Float = when {
        !slidersStacked -> midRadius
        sliderLayout == SliderLayout.BOTH_TOP -> laneRadius(outer = top)
        else -> laneRadius(outer = !top)
    }

    /** Stroke width of a slider, resting and while it is being dragged. */
    val sliderStroke: Float
        get() = (ringWidth * (if (slidersStacked) 0.40f else 0.50f) * thickFactor)
            .coerceAtMost(ringWidth * if (slidersStacked) 0.50f else 0.90f)
    val sliderStrokeActive: Float
        get() = (ringWidth * (if (slidersStacked) 0.46f else 0.62f) * thickFactor)
            .coerceAtMost(ringWidth * if (slidersStacked) 0.54f else 0.96f)

    /** The radius where an overhang covers the most degrees: the inner lane when stacked. */
    private val capRadius: Float get() = if (slidersStacked) laneRadius(outer = false) else midRadius

    /**
     * A slider is drawn with round caps that stick out half a stroke past each end of the arc.
     * This is that overhang in degrees; the sliders are inset by it so the caps never touch the
     * screen edge, and the buttons keep it as a gap so a cap never covers a neighbouring button.
     */
    val sliderCapDeg: Float get() = if (slidersOn) arcDeg(sliderStrokeActive / 2f + ringWidth * 0.04f, capRadius) else 0f

    /** Room taken by the + or - button at each end of a slider, 0 when they are off. */
    val sliderStepDeg: Float get() = if (slidersOn && sliderButtons) arcDeg(ringWidth * (if (slidersStacked) 0.85f else STEP_FRACTION), capRadius) else 0f

    /** Angular length of one slider, from the length setting, kept inside what the layout can hold. */
    val sliderSpanDeg: Float
        get() {
            if (!slidersOn) return 0f
            val usable = ringSpanDeg - 2f * sliderCapDeg
            // The ring buttons always keep a share of the ring, however long the sliders are set.
            val reserve = if (ringButtonCount > 0) min(ringButtonCount * MIN_BUTTON_DEG, usable * 0.5f) else 0f
            val room = usable - SLIDER_PAD_DEG * 2f - reserve
            val maxEach = if (slidersStacked) min(usable * 0.6f, room) else min(usable * 0.45f, room / max(1, activeSliders))
            val want = usable * sliderLengthPercent / 100f
            return want.coerceIn(min(2f * sliderStepDeg + 8f, maxEach), maxEach)
        }

    private fun slotStart(slot: Int): Float {
        val half = ringSpanDeg / 2f
        val span = sliderSpanDeg
        return when (sliderLayout) {
            SliderLayout.SPLIT -> if (slot == 0) -half + sliderCapDeg else half - sliderCapDeg - span
            SliderLayout.BOTH_TOP -> -half + sliderCapDeg
            SliderLayout.BOTH_BOTTOM -> half - sliderCapDeg - span
        }
    }

    fun sliderStart(top: Boolean): Float = slotStart(if (top) 0 else 1)
    fun sliderEnd(top: Boolean): Float = sliderStart(top) + sliderSpanDeg
    private fun trackStart(top: Boolean): Float = sliderStart(top) + sliderStepDeg
    private fun trackEnd(top: Boolean): Float = sliderEnd(top) - sliderStepDeg

    val topSliderStart: Float get() = sliderStart(true)
    val topSliderEnd: Float get() = sliderEnd(true)
    val bottomSliderStart: Float get() = sliderStart(false)
    val bottomSliderEnd: Float get() = sliderEnd(false)

    private val sliderPad: Float get() = if (sliderSpanDeg > 0f) SLIDER_PAD_DEG + sliderCapDeg else 0f

    val buttonsStart: Float
        get() = when {
            sliderSpanDeg <= 0f -> -ringSpanDeg / 2f
            sliderLayout == SliderLayout.SPLIT ->
                if (topSliderOn) sliderEnd(true) + sliderPad else -ringSpanDeg / 2f + sliderCapDeg
            sliderLayout == SliderLayout.BOTH_TOP -> sliderEnd(true) + sliderPad
            else -> -ringSpanDeg / 2f + sliderCapDeg
        }
    val buttonsEnd: Float
        get() = when {
            sliderSpanDeg <= 0f -> ringSpanDeg / 2f
            sliderLayout == SliderLayout.SPLIT ->
                if (bottomSliderOn) sliderStart(false) - sliderPad else ringSpanDeg / 2f - sliderCapDeg
            sliderLayout == SliderLayout.BOTH_TOP -> ringSpanDeg / 2f - sliderCapDeg
            else -> sliderStart(true) - sliderPad
        }
    val perButtonDeg: Float
        get() = if (ringButtonCount <= 0) 0f else (buttonsEnd - buttonsStart) / ringButtonCount

    fun buttonCenter(index: Int): Float = buttonsStart + perButtonDeg * (index + 0.5f)

    /** Converts a pie-space angle to a screen angle in degrees (0 = +x, clockwise positive). */
    fun screenAngle(theta: Float): Float = if (side == Edge.RIGHT) 180f - theta else theta

    fun pointAt(theta: Float, r: Float): Pair<Float, Float> {
        val a = screenAngle(theta) * PI.toFloat() / 180f
        return Pair(centerX + r * cos(a), centerY + r * sin(a))
    }

    fun toPolar(x: Float, y: Float): Polar {
        val dxIn = if (side == Edge.RIGHT) centerX - x else x - centerX
        val dy = y - centerY
        val theta = (atan2(dy.toDouble(), dxIn.toDouble()) * 180.0 / PI).toFloat()
        return Polar(hypot(dxIn, dy), theta)
    }

    /** Slider value (0..1) for a given angle; "up" always means more. */
    fun sliderValue(top: Boolean, theta: Float): Float {
        if (sliderSpanDeg <= 0f) return 0f
        val ts = trackStart(top)
        val te = trackEnd(top)
        return ((te - theta) / max(0.01f, te - ts)).coerceIn(0f, 1f)
    }

    /** Angle on the slider arc representing [value]. Inverse of [sliderValue]. */
    fun sliderAngle(top: Boolean, value: Float): Float = trackEnd(top) - value * (trackEnd(top) - trackStart(top))

    /** Center angle of the + (value 1 end) or - (value 0 end) button. */
    fun stepButtonAngle(top: Boolean, plus: Boolean): Float =
        if (plus) sliderStart(top) + sliderStepDeg / 2f else sliderEnd(top) - sliderStepDeg / 2f

    // ------------------------------------------------------------------ extensions (pie)

    /** Angular size of one extension tile. */
    fun extPerItemDeg(count: Int): Float {
        if (count <= 0) return 0f
        val natural = (ringWidth * 1.12f / midRadius) * 180f / PI.toFloat()
        return natural.coerceIn(10f, 30f).coerceAtMost(170f / count)
    }

    /** Start angle of the extension of slice [owner]: centered on the slice, kept inside the half disc. */
    fun extStart(owner: Int, count: Int): Float {
        val total = extPerItemDeg(count) * count
        val center = when {
            ExtOwner.isSub(owner) -> extItemCenter(ExtOwner.parentOf(owner), ExtOwner.parentCount(owner), ExtOwner.tileOf(owner))
            ExtOwner.isRing(owner) -> buttonsStart + perButtonDeg * (ExtOwner.buttonIndex(owner) + 0.5f)
            else -> sliceCenter(owner)
        }
        return (center - total / 2f).coerceIn(-90f, 90f - total)
    }

    fun extItemCenter(owner: Int, count: Int, index: Int): Float =
        extStart(owner, count) + extPerItemDeg(count) * (index + 0.5f)

    /** Which extension tile is under the finger, or null. */
    fun extHit(p: Polar, owner: Int, count: Int): Int? {
        if (count <= 0) return null
        val lo = if (ExtOwner.band(owner) > 0) extInner(owner) - ringGap / 4f else radius + ringGap / 2f
        val hi = extOuter(owner) + ringWidth * RING_TOLERANCE
        if (p.distance < lo || p.distance > hi) return null
        val per = extPerItemDeg(count)
        val start = extStart(owner, count)
        if (p.theta < start || p.theta > start + per * count) return null
        return floor((p.theta - start) / per).toInt().coerceIn(0, count - 1)
    }

    // ------------------------------------------------------------------ straight sliders

    private val lineThick: Float get() = max(3f, ringWidth * 0.5f * thickFactor)
    private val lineGap: Float get() = ringWidth * 0.12f
    private val lineOffset: Float get() = ringWidth * 0.15f
    private val lineEdgeMargin: Float get() = ringWidth * 0.25f
    private val lineStep: Float get() = if (sliderButtons) lineThick * 1.35f else 0f

    /** Length of a straight slider, from the length setting. */
    val lineLength: Float get() = max(lineThick * 3f, radius * sliderLinePercent / 100f)

    /** How far from the pie a bar sits: 0 is the one nearest to it. */
    private fun lineStack(slot: Int): Int {
        if (activeSliders < 2) return 0
        return when (sliderStyle) {
            SliderStyle.HORIZONTAL -> when (sliderLayout) {
                SliderLayout.SPLIT -> 0
                // Stacked above the pie the first ("top") bar is the higher one; below it the lower one is the second.
                SliderLayout.BOTH_TOP -> if (slot == 0) 1 else 0
                SliderLayout.BOTH_BOTTOM -> if (slot == 0) 0 else 1
            }
            else -> slot
        }
    }

    /**
     * The bar of a straight slider, step buttons included, or null when it isn't shown.
     * HORIZONTAL: above and below the pie ("split"), or both above or both below, starting at the screen edge.
     * VERTICAL: beside the pie on its inner side, centered, or lined up with its top or its bottom.
     */
    fun lineRect(slot: Int): RectF? {
        if (!slidersStraight || !(if (slot == 0) topSliderOn else bottomSliderOn)) return null
        val t = lineThick
        val len = lineLength
        // With no slices and no outer-ring buttons there is nothing to clear: the bar sits close to the edge, not a whole pie away.
        val bare = sliceCount == 0 && !(ringEnabled && ringButtonCount > 0)
        val base = if (bare) ringWidth * 0.9f else outerExtent + lineOffset
        val reach = (if (sliderEdgeGap >= 0f && sliderStyle != SliderStyle.HORIZONTAL) sliderEdgeGap else base) + lineStack(slot) * (t + lineGap)
        return if (sliderStyle == SliderStyle.HORIZONTAL) {
            val above = when (sliderLayout) {
                SliderLayout.SPLIT -> slot == 0
                SliderLayout.BOTH_TOP -> true
                SliderLayout.BOTH_BOTTOM -> false
            }
            val cy = if (above) centerY - reach - t / 2f else centerY + reach + t / 2f
            val m = if (sliderEdgeGap >= 0f) sliderEdgeGap else lineEdgeMargin
            val left = if (side == Edge.RIGHT) centerX - m - len else centerX + m
            RectF(left, cy - t / 2f, left + len, cy + t / 2f)
        } else {
            val cx = if (side == Edge.RIGHT) centerX - reach - t / 2f else centerX + reach + t / 2f
            val top = when (sliderLayout) {
                SliderLayout.SPLIT -> centerY - len / 2f
                SliderLayout.BOTH_TOP -> centerY - outerExtent
                SliderLayout.BOTH_BOTTOM -> centerY + outerExtent - len
            }
            RectF(cx - t / 2f, top, cx + t / 2f, top + len)
        }
    }

    /** The part of a bar that is the track, along its axis: x for a horizontal bar, y for a vertical one. */
    fun lineTrack(slot: Int): Pair<Float, Float>? {
        val r = lineRect(slot) ?: return null
        return if (sliderStyle == SliderStyle.HORIZONTAL) Pair(r.left + lineStep, r.right - lineStep)
        else Pair(r.top + lineStep, r.bottom - lineStep)
    }

    /** Value (0..1) of a bar at a point: more to the right, or up. */
    fun lineValue(slot: Int, x: Float, y: Float): Float {
        val (a, b) = lineTrack(slot) ?: return 0f
        val span = max(1f, b - a)
        return if (sliderStyle == SliderStyle.HORIZONTAL) ((x - a) / span).coerceIn(0f, 1f) else ((b - y) / span).coerceIn(0f, 1f)
    }

    /** Where a step button sits (its center); the + is at the high end of the bar. */
    fun lineStepCenter(slot: Int, plus: Boolean): Pair<Float, Float>? {
        val r = lineRect(slot) ?: return null
        return if (sliderStyle == SliderStyle.HORIZONTAL) {
            Pair(if (plus) r.right - lineStep / 2f else r.left + lineStep / 2f, r.centerY)
        } else {
            Pair(r.centerX, if (plus) r.top + lineStep / 2f else r.bottom - lineStep / 2f)
        }
    }

    val lineThickness: Float get() = lineThick
    val lineStepSize: Float get() = lineStep

    private fun distanceTo(r: RectF, x: Float, y: Float): Float {
        val dx = max(max(r.left - x, 0f), x - r.right)
        val dy = max(max(r.top - y, 0f), y - r.bottom)
        return hypot(dx, dy)
    }

    private fun lineHit(x: Float, y: Float): PieHit? {
        if (!slidersStraight) return null
        val slop = max(lineThick * 0.7f, 6f) + max(0f, (lineStep - lineThick) / 2f)
        // Two bars can be closer together than the touch margin, so the nearest one wins.
        val slot = (0..1).filter { lineRect(it) != null }
            .minByOrNull { distanceTo(lineRect(it)!!, x, y) }
            ?.takeIf { distanceTo(lineRect(it)!!, x, y) <= slop } ?: return null
        val first = slot == 0
        if (lineStep > 0f) {
            for (plus in listOf(true, false)) {
                val (cx, cy) = lineStepCenter(slot, plus) ?: continue
                val reach = lineStep / 2f + slop / 2f
                if (x in (cx - reach)..(cx + reach) && y in (cy - reach)..(cy + reach)) return PieHit.SliderStep(first, plus)
            }
        }
        return PieHit.Slider(first, lineValue(slot, x, y))
    }

    /** Room the pie needs above and below its center, bars included, so it can be kept on screen. */
    val extentAbove: Float
        get() = max(outerExtent, listOf(0, 1).mapNotNull { lineRect(it) }.maxOfOrNull { centerY - it.top } ?: 0f)
    val extentBelow: Float
        get() = max(outerExtent, listOf(0, 1).mapNotNull { lineRect(it) }.maxOfOrNull { it.bottom - centerY } ?: 0f)

    /** Room the pie needs towards the inside of the screen, bars included. */
    val extentInward: Float
        get() = max(
            outerExtent,
            listOf(0, 1).mapNotNull { lineRect(it) }.maxOfOrNull { if (side == Edge.RIGHT) centerX - it.left else it.right - centerX } ?: 0f,
        )

    // ------------------------------------------------------------------ PieLayout

    /** Extension tile under the point, for the pie band or the list's second column. */
    override fun extHitAt(x: Float, y: Float, owner: Int, count: Int): Int? {
        if (count <= 0) return null
        return extHit(toPolar(x, y), owner, count)
    }

    /** True while the point is in the extension area (tiles and the gaps between them). */
    override fun inExtZone(x: Float, y: Float, owner: Int, count: Int): Boolean {
        if (count <= 0) return false
        val p = toPolar(x, y)
        // The second band's zone starts at the first ring, so the finger can go back to the ring's buttons.
        val band = ExtOwner.band(owner)
        val from = if (band > 0) bandOuter(band - 1) else radius + ringGap / 2f
        return p.distance >= from && p.theta in -95f..95f
    }

    /**
     * Value of a slider that is being dragged, or null when the finger left it. A dragged slider
     * keeps the finger until it goes back in front of the slices (pie) or away from its row (list).
     */
    override fun sliderCapture(top: Boolean, x: Float, y: Float): Float? {
        if (slidersStraight) {
            val slot = if (top) 0 else 1
            val r = lineRect(slot) ?: return null
            // A dragged bar keeps the finger while it stays near the bar, generously across it and along it.
            val area = if (sliderStyle == SliderStyle.HORIZONTAL) r.inflate(lineLength * 0.5f, lineThick * 4f) else r.inflate(lineThick * 4f, lineLength * 0.5f)
            return if (area.contains(x, y)) lineValue(slot, x, y) else null
        }
        val p = toPolar(x, y)
        if (p.distance < radius || p.theta < -100f || p.theta > 100f) return null
        return sliderValue(top, p.theta)
    }

    fun sliceAt(theta: Float, clampToNearest: Boolean): Int? {
        if (sliceCount <= 0) return null
        val start = sliceStart(0)
        val raw = floor((theta - start) / perSliceDeg).toInt()
        if (raw in 0 until sliceCount) return raw
        if (!clampToNearest) return null
        val overshoot = if (raw < 0) start - theta else theta - sliceEnd(sliceCount - 1)
        return if (overshoot <= FLICK_CLAMP_DEG) raw.coerceIn(0, sliceCount - 1) else null
    }

    override fun contains(x: Float, y: Float, slop: Float): Boolean {
        if (listOf(0, 1).any { slot -> lineRect(slot)?.inflate(slop, slop)?.contains(x, y) == true }) return true
        val p = toPolar(x, y)
        return p.distance <= outerExtent + slop && p.theta in -95f..95f
    }

    override fun translated(dx: Float, dy: Float): PieLayout = copy(centerX = centerX + dx, centerY = centerY + dy)

    override fun hitTest(x: Float, y: Float): PieHit {
        lineHit(x, y)?.let { return it }
        val p = toPolar(x, y)
        if (p.theta < -90.5f || p.theta > 90.5f) return PieHit.None
        val dead = if (flick) holeRadius * FLICK_DEAD_FRACTION else holeRadius
        if (p.distance < dead) return PieHit.None

        if (ringEnabled) {
            val ringHitInner = radius + ringGap / 2f
            val ringHitOuter = ringOuter + ringWidth * RING_TOLERANCE
            if (p.distance >= ringHitInner && p.distance <= ringHitOuter) {
                return ringHit(p.theta, p.distance)
            }
            if (p.distance < ringHitInner) {
                return sliceAt(p.theta, flick)?.let { PieHit.Slice(it) } ?: PieHit.None
            }
            // Beyond the ring: only flick mode still lands on a slice.
            return if (flick) sliceAt(p.theta, true)?.let { PieHit.Slice(it) } ?: PieHit.None else PieHit.None
        }

        if (flick || p.distance <= radius * NO_RING_TOLERANCE) {
            return sliceAt(p.theta, flick)?.let { PieHit.Slice(it) } ?: PieHit.None
        }
        return PieHit.None
    }

    fun ringHit(theta: Float, distance: Float = ringInner + ringWidth / 2f): PieHit {
        if (sliderSpanDeg > 0f) {
            val outerLane = distance >= ringInner + ringWidth / 2f
            for (top in listOf(true, false)) {
                if (!sliderOn(top)) continue
                // Stacked sliders share their angles, so the lane (distance) says which one is meant.
                if (slidersStacked) {
                    val sliderIsOuter = if (sliderLayout == SliderLayout.BOTH_TOP) top else !top
                    if (sliderIsOuter != outerLane) continue
                }
                val s = sliderStart(top)
                val e = sliderEnd(top)
                val outerStart = when (sliderLayout) {
                    SliderLayout.SPLIT -> top
                    SliderLayout.BOTH_TOP -> true
                    SliderLayout.BOTH_BOTTOM -> false
                }
                val outerEnd = when (sliderLayout) {
                    SliderLayout.SPLIT -> !top
                    SliderLayout.BOTH_TOP -> false
                    SliderLayout.BOTH_BOTTOM -> true
                }
                val lo = s - if (outerStart) EDGE_SLOP_DEG else 0f
                val hi = e + if (outerEnd) EDGE_SLOP_DEG else 0f
                if (theta in lo..hi) {
                    if (sliderStepDeg > 0f) {
                        if (theta <= s + sliderStepDeg) return PieHit.SliderStep(top, true)
                        if (theta >= e - sliderStepDeg) return PieHit.SliderStep(top, false)
                    }
                    return PieHit.Slider(top, sliderValue(top, theta))
                }
            }
        }
        if (ringButtonCount > 0 && theta >= buttonsStart && theta <= buttonsEnd) {
            val idx = floor((theta - buttonsStart) / perButtonDeg).toInt().coerceIn(0, ringButtonCount - 1)
            return PieHit.RingButton(idx)
        }
        return PieHit.None
    }

    companion object {
        const val MAX_SLICE_DEG = 30f
        const val SLIDER_PAD_DEG = 2f
        const val MIN_BUTTON_DEG = 9f
        const val SLIDER_CAP_FRACTION = 0.34f
        const val STEP_FRACTION = 1.0f
        const val FLICK_CLAMP_DEG = 25f
        const val FLICK_DEAD_FRACTION = 0.55f
        const val RING_TOLERANCE = 0.8f
        const val NO_RING_TOLERANCE = 1.35f
        const val EDGE_SLOP_DEG = 6f

        /**
         * Builds the geometry for a touch at [touchY] on [side], clamping the center so the whole
         * pie (and ring) stays on screen.
         */
        fun anchored(
            side: Edge,
            touchY: Float,
            screenWidth: Float,
            screenHeight: Float,
            radius: Float,
            holeFraction: Float,
            sliceCount: Int,
            fillEdge: Boolean,
            ringEnabled: Boolean,
            ringGap: Float,
            ringWidth: Float,
            ringButtonCount: Int,
            slidersEnabled: Boolean,
            flick: Boolean,
            verticalMargin: Float = 0f,
            extReserve: Boolean = false,
            sliderLayout: SliderLayout = SliderLayout.SPLIT,
            sliderLengthPercent: Int = 20,
            sliderButtons: Boolean = false,
            topSliderOn: Boolean = true,
            bottomSliderOn: Boolean = true,
            sliderStyle: SliderStyle = SliderStyle.ARC,
            sliderLinePercent: Int = 100,
            sliderThicknessPercent: Int = 100,
            ext2Reserve: Boolean = false,
            ext3Reserve: Boolean = false,
            sliderEdgeGap: Float = -1f,
        ): PieGeometry {
            val cx = if (side == Edge.RIGHT) screenWidth else 0f
            val probe = PieGeometry(
                side, cx, 0f, radius, holeFraction, sliceCount, fillEdge,
                ringEnabled, ringGap, ringWidth, ringButtonCount, slidersEnabled, flick, extReserve,
                sliderLayout, sliderLengthPercent, sliderButtons, topSliderOn, bottomSliderOn,
                sliderStyle, sliderLinePercent, sliderThicknessPercent, ext2Reserve, ext3Reserve, sliderEdgeGap,
            )
            // Keep the whole thing on screen: the pie and the straight sliders above or below it.
            val minY = probe.extentAbove + verticalMargin
            val maxY = screenHeight - probe.extentBelow - verticalMargin
            val cy = if (minY > maxY) screenHeight / 2f else touchY.coerceIn(minY, maxY)
            return probe.copy(centerY = cy)
        }
    }
}
