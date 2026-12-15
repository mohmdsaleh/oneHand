package com.appname.onehand.core.model

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * The list theme: a vertical list of buttons next to the screen edge. It is its own layout with
 * its own rules, not a reshaped pie.
 *
 * ```
 *  edge | dead strip | rows (slices)         | extension column (on hover)
 *       |            | round buttons (row)    |
 *       |            | slider rows            |
 * ```
 *
 * The strip of [edgeDistance] between the edge and the list is dead: nothing there is a button, so
 * the finger that just swiped in is not on any row. Like the hole of the pie, it has to move on to
 * a button before anything is selected, and lifting in the strip cancels.
 *
 * The round buttons and the sliders are always shown, also while a row's extension column is open:
 * the column sits beside the list, so nothing overlaps, and the finger can move from a row to a
 * button or a slider without the column closing.
 *
 * All lengths are pixels. [centerY] is the vertical center of the whole list.
 */
data class ListGeometry(
    override val side: Edge,
    override val centerX: Float,
    override val centerY: Float,
    val sliceCount: Int,
    /** Number of round buttons shown under the rows, 0 for none. */
    val buttonCount: Int,
    /** Show the first ("top") and the second ("bottom") slider as a bar under the list. */
    val showTopSlider: Boolean,
    val showBottomSlider: Boolean,
    val sliderButtons: Boolean,
    val width: Float,
    val rowHeight: Float,
    val gap: Float,
    val edgeDistance: Float,
    val screenHeight: Float = 0f,
    /** Room for a second extension column, where a tile that opens a ring fans it out. */
    val subColumn: Boolean = false,
    /** Round buttons per row under the list (2-6). */
    val buttonColumns: Int = 4,
    /** Height of a slider bar relative to a row, percent. */
    val sliderHeightPercent: Int = 82,
    /** A button stays selected until the finger is this far past its edge, percent of a row's height. */
    val stickyPercent: Int = 0,
    /** Strip at the top and bottom of each row where nothing is selected, px; the finger must be well inside a row to pick it. */
    val deadZone: Float = 0f,
) : PieLayout {
    private val buttonCols: Int get() = min(max(buttonCount, 1), buttonColumns.coerceIn(2, 6))
    private val buttonRows: Int get() = if (buttonCount <= 0) 0 else ceil(buttonCount / buttonCols.toFloat()).toInt()
    val buttonSize: Float get() = min(rowHeight, (width - (buttonCols - 1) * gap) / buttonCols)
    val sliderRowHeight: Float get() = rowHeight * sliderHeightPercent.coerceIn(50, 120) / 100f

    private val rowsBlock: Float get() = if (sliceCount > 0) sliceCount * rowHeight + (sliceCount - 1) * gap else 0f
    private val buttonsBlock: Float get() = if (buttonCount > 0) buttonRows * buttonSize + (buttonRows - 1) * gap else 0f
    private val sliderCount: Int get() = (if (showTopSlider) 1 else 0) + (if (showBottomSlider) 1 else 0)
    val showSliders: Boolean get() = sliderCount > 0
    private val slidersBlock: Float get() = if (sliderCount == 0) 0f else sliderCount * sliderRowHeight + (sliderCount - 1) * gap

    val totalHeight: Float
        get() {
            val blocks = listOf(rowsBlock, buttonsBlock, slidersBlock).filter { it > 0f }
            return blocks.sum() + max(0, blocks.size - 1) * gap
        }

    override val outerExtent: Float get() = totalHeight / 2f

    override val keepsExtensionOverControls: Boolean get() = true

    override val hasExtClose: Boolean get() = true

    override val isEmpty: Boolean get() = totalHeight <= 0f

    private val top: Float get() = centerY - totalHeight / 2f
    val left: Float get() = if (side == Edge.RIGHT) centerX - edgeDistance - width else centerX + edgeDistance
    val right: Float get() = left + width
    private val buttonsTop: Float get() = top + rowsBlock + if (rowsBlock > 0f && buttonsBlock > 0f) gap else 0f
    private val slidersTop: Float
        get() = top + rowsBlock + (if (rowsBlock > 0f) gap else 0f) + buttonsBlock + (if (buttonsBlock > 0f) gap else 0f)

    // ------------------------------------------------------------------ cells

    fun rowRect(i: Int): RectF {
        val t = top + i * (rowHeight + gap)
        return RectF(left, t, left + width, t + rowHeight)
    }

    fun buttonRect(i: Int): RectF {
        val col = i % buttonCols
        val row = i / buttonCols
        val q = buttonSize
        val spacing = if (buttonCols > 1) (width - buttonCols * q) / (buttonCols - 1) else 0f
        val l = left + col * (q + spacing)
        val t = buttonsTop + row * (q + gap)
        return RectF(l, t, l + q, t + q)
    }

    /** Whether the slider in [slot] (0 = first, 1 = second) is shown. */
    fun sliderShown(slot: Int): Boolean = if (slot == 0) showTopSlider else showBottomSlider

    /** Bars stack in the order of the sliders that are shown, so a hidden one leaves no gap. */
    fun sliderRect(slot: Int): RectF {
        val index = if (slot == 1 && showTopSlider) 1 else 0
        val t = slidersTop + index * (sliderRowHeight + gap)
        return RectF(left, t, left + width, t + sliderRowHeight)
    }

    private val stepWidth: Float get() = if (sliderButtons) sliderRowHeight else 0f

    fun sliderMinusRect(slot: Int): RectF {
        val r = sliderRect(slot)
        val l = r.left + sliderRowHeight
        return RectF(l, r.top, l + stepWidth, r.bottom)
    }

    fun sliderPlusRect(slot: Int): RectF {
        val r = sliderRect(slot)
        return RectF(r.right - stepWidth, r.top, r.right, r.bottom)
    }

    /** Horizontal extent of the track of a slider row. */
    fun sliderTrack(slot: Int): Pair<Float, Float> {
        val r = sliderRect(slot)
        val pad = sliderRowHeight * 0.15f
        return Pair(r.left + sliderRowHeight + stepWidth + pad, r.right - stepWidth - pad)
    }

    fun sliderValue(slot: Int, x: Float): Float {
        val (l, r) = sliderTrack(slot)
        return ((x - l) / max(1f, r - l)).coerceIn(0f, 1f)
    }

    // ------------------------------------------------------------------ extension column

    fun extItemHeight(count: Int): Float {
        if (count <= 0 || screenHeight <= 0f) return rowHeight
        val margin = gap * 2f
        return min(rowHeight, (screenHeight - 2f * margin - (count - 1) * gap) / count).coerceAtLeast(rowHeight * 0.3f)
    }

    private fun extColumn(owner: Int, count: Int): RectF {
        val h = extItemHeight(count)
        val colH = count * h + (count - 1) * gap
        val anchorY = when {
            ExtOwner.isSub(owner) -> extRect(ExtOwner.parentOf(owner), ExtOwner.parentCount(owner), ExtOwner.tileOf(owner)).centerY
            ExtOwner.isRing(owner) -> buttonRect(ExtOwner.buttonIndex(owner)).centerY
            else -> rowRect(owner).centerY
        }
        var t = anchorY - colH / 2f
        if (screenHeight > 0f) {
            val margin = gap * 2f
            t = t.coerceIn(margin, max(margin, screenHeight - margin - colH))
        }
        val w = width * 0.92f
        // A third level sits in a column of its own, one further out.
        val shift = if (ExtOwner.isSub(owner)) w + gap * 2f else 0f
        val l = if (side == Edge.RIGHT) left - gap * 2f - w - shift else right + gap * 2f + shift
        return RectF(l, t, l + w, t + colH)
    }

    fun extRect(owner: Int, count: Int, index: Int): RectF {
        val col = extColumn(owner, count)
        val h = extItemHeight(count)
        val t = col.top + index * (h + gap)
        return RectF(col.left, t, col.right, t + h)
    }

    /** The X button at the right end of extension row [index]. */
    fun extCloseRect(owner: Int, count: Int, index: Int): RectF {
        val r = extRect(owner, count, index)
        val size = r.height * 0.74f
        val inset = (r.height - size) / 2f
        return RectF(r.right - inset - size, r.centerY - size / 2f, r.right - inset, r.centerY + size / 2f)
    }

    override fun extCloseAt(x: Float, y: Float, owner: Int, count: Int, index: Int): Boolean =
        extCloseRect(owner, count, index).inflate(gap / 2f, gap / 2f).contains(x, y)

    // ------------------------------------------------------------------ PieLayout

    override fun hitTest(x: Float, y: Float): PieHit {
        val half = gap / 2f
        val dz = min(deadZone, rowHeight * 0.33f)
        for (i in 0 until sliceCount) {
            val r = rowRect(i)
            val area = if (dz > 0f) RectF(r.left - gap, r.top + dz, r.right + gap, r.bottom - dz) else r.inflate(gap, half)
            if (area.contains(x, y)) return PieHit.Slice(i)
        }
        for (i in 0 until buttonCount) {
            if (buttonRect(i).inflate(half, half).contains(x, y)) return PieHit.RingButton(i)
        }
        if (showSliders) {
            for (slot in 0..1) {
                if (!sliderShown(slot)) continue
                if (!sliderRect(slot).inflate(gap, half).contains(x, y)) continue
                val first = slot == 0
                if (sliderButtons) {
                    if (sliderMinusRect(slot).contains(x, y)) return PieHit.SliderStep(first, false)
                    if (sliderPlusRect(slot).contains(x, y)) return PieHit.SliderStep(first, true)
                }
                return PieHit.Slider(first, sliderValue(slot, x))
            }
        }
        return PieHit.None
    }

    override fun keepsHit(x: Float, y: Float, current: PieHit): Boolean {
        if (stickyPercent <= 0) return false
        val margin = rowHeight * stickyPercent.coerceIn(0, 60) / 100f
        return when (current) {
            is PieHit.Slice -> current.index in 0 until sliceCount && rowRect(current.index).inflate(gap, gap / 2f + margin).contains(x, y)
            is PieHit.RingButton -> current.index in 0 until buttonCount && buttonRect(current.index).inflate(gap / 2f + margin, gap / 2f + margin).contains(x, y)
            else -> false
        }
    }

    override fun extHitAt(x: Float, y: Float, owner: Int, count: Int): Int? {
        if (count <= 0) return null
        for (i in 0 until count) if (extRect(owner, count, i).inflate(gap, gap / 2f).contains(x, y)) return i
        return null
    }

    override fun inExtZone(x: Float, y: Float, owner: Int, count: Int): Boolean {
        if (count <= 0) return false
        val col = extColumn(owner, count)
        val inner = if (ExtOwner.isSub(owner)) extColumn(ExtOwner.parentOf(owner), ExtOwner.parentCount(owner)) else null
        val zone = if (side == Edge.RIGHT) RectF(col.left, col.top, (inner?.left ?: left) + 4f, col.bottom)
        else RectF((inner?.right ?: right) - 4f, col.top, col.right, col.bottom)
        return zone.contains(x, y)
    }

    override fun sliderCapture(top: Boolean, x: Float, y: Float): Float? {
        val slot = if (top) 0 else 1
        if (!sliderShown(slot)) return null
        if (!sliderRect(slot).inflate(width, sliderRowHeight).contains(x, y)) return null
        return sliderValue(slot, x)
    }

    override fun contains(x: Float, y: Float, slop: Float): Boolean {
        val reach = (width * 0.92f + gap * 2f) * (if (subColumn) 2f else 1f)
        val l = if (side == Edge.RIGHT) left - reach - slop else centerX - slop
        val r = if (side == Edge.RIGHT) centerX + slop else right + reach + slop
        return RectF(l, top - slop, r, top + totalHeight + slop).contains(x, y)
    }

    override fun translated(dx: Float, dy: Float): PieLayout = copy(centerX = centerX + dx, centerY = centerY + dy)

    companion object {
        /** The list for a touch at [touchY], clamped so the whole list stays on screen. */
        fun anchored(
            side: Edge,
            touchY: Float,
            screenWidth: Float,
            screenHeight: Float,
            width: Float,
            rowHeight: Float,
            gap: Float,
            edgeDistance: Float,
            sliceCount: Int,
            buttonCount: Int,
            showTopSlider: Boolean,
            showBottomSlider: Boolean,
            sliderButtons: Boolean,
            verticalMargin: Float = 0f,
            subColumn: Boolean = false,
            buttonColumns: Int = 4,
            sliderHeightPercent: Int = 82,
            stickyPercent: Int = 0,
            deadZone: Float = 0f,
        ): ListGeometry {
            val cx = if (side == Edge.RIGHT) screenWidth else 0f
            val probe = ListGeometry(
                side, cx, 0f, sliceCount, buttonCount, showTopSlider, showBottomSlider, sliderButtons,
                width, rowHeight, gap, edgeDistance, screenHeight, false, buttonColumns, sliderHeightPercent,
            )
            val half = probe.totalHeight / 2f
            val minY = half + verticalMargin
            val maxY = screenHeight - half - verticalMargin
            val cy = if (minY > maxY) screenHeight / 2f else touchY.coerceIn(minY, maxY)
            return probe.copy(centerY = cy, subColumn = subColumn, buttonColumns = buttonColumns, sliderHeightPercent = sliderHeightPercent, stickyPercent = stickyPercent, deadZone = deadZone)
        }
    }
}
