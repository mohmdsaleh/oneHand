package com.appname.onehand.core.model

/**
 * What the gesture engine and the overlay need to know about the menu that is open, whatever its
 * shape. [PieGeometry] is the round pie with its rings; [ListGeometry] is the list of buttons.
 * Each is written for its own shape and shares nothing but this interface.
 */
interface PieLayout {
    val side: Edge
    val centerX: Float
    val centerY: Float

    /** Radius of the pie including its ring, or half the height of the list. Used for clamping and the name chip. */
    val outerExtent: Float

    /**
     * True when an open extension stays open while the finger is over the round buttons or the
     * sliders. The list has them beside the extension, so it keeps both on screen; the pie's
     * extension takes the place of its outer ring, so moving to the ring closes it.
     */
    val keepsExtensionOverControls: Boolean

    /** True when extension tiles that can be closed (recent apps) show an X button of their own. */
    val hasExtClose: Boolean

    /** True when the point is on the X button of extension tile [index]. */
    fun extCloseAt(x: Float, y: Float, owner: Int, count: Int, index: Int): Boolean

    /** True when there is nothing to show (no slices, no ring buttons, no sliders), so the menu doesn't open. */
    val isEmpty: Boolean

    fun hitTest(x: Float, y: Float): PieHit

    /**
     * True when the finger, though it left the button it was on by a little, should still count as on it. This is what
     * keeps a list whose rows touch from flipping to the next row at the first pixel of the boundary.
     */
    fun keepsHit(x: Float, y: Float, current: PieHit): Boolean = false

    /** Extension tile under the point, or null. */
    fun extHitAt(x: Float, y: Float, owner: Int, count: Int): Int?

    /** True while the point is in the extension area, including the gaps between its tiles. */
    fun inExtZone(x: Float, y: Float, owner: Int, count: Int): Boolean

    /**
     * Value (0..1) of a slider that is being dragged, or null once the finger left it. A dragged
     * slider keeps the finger until it goes back to the slices or away from its row.
     */
    fun sliderCapture(top: Boolean, x: Float, y: Float): Float?

    /** True when the point is on the menu or close enough to count as touching it. */
    fun contains(x: Float, y: Float, slop: Float): Boolean

    fun translated(dx: Float, dy: Float): PieLayout
}

/**
 * Extensions are owned by a slice (0, 1, 2 …), by an outer-ring button (100 + its index), or, as a third
 * level, by one tile of another extension ([sub]): the number carries the parent, the tile and how many
 * tiles the parent has, so the geometry can place it without any other lookup.
 */
object ExtOwner {
    const val RING_BASE = 100
    const val SUB_BASE = 1000
    private const val W = 64
    fun ring(buttonIndex: Int) = RING_BASE + buttonIndex
    fun isRing(owner: Int) = owner in RING_BASE until SUB_BASE
    fun buttonIndex(owner: Int) = owner - RING_BASE

    fun sub(parent: Int, tile: Int, parentCount: Int) = SUB_BASE + (parent * W + tile.coerceIn(0, W - 1)) * W + parentCount.coerceIn(0, W - 1)
    fun isSub(owner: Int) = owner >= SUB_BASE
    fun parentOf(owner: Int) = (owner - SUB_BASE) / W / W
    fun tileOf(owner: Int) = (owner - SUB_BASE) / W % W
    fun parentCount(owner: Int) = (owner - SUB_BASE) % W

    /** Which band out from the slices the extension is drawn in: 0 is the outer ring's place, 1 and 2 lie outside it. */
    fun band(owner: Int): Int = when {
        isSub(owner) -> band(parentOf(owner)) + 1
        isRing(owner) -> 1
        else -> 0
    }
}
