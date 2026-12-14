package com.appname.onehand.core.model

import kotlin.math.abs

/** What happened when the finger lifted. */
sealed interface GestureResult {
    data object None : GestureResult
    data object Cancelled : GestureResult
    data class Slice(val index: Int, val hold: Boolean) : GestureResult
    data class RingButton(val index: Int) : GestureResult
    data class SliderReleased(val top: Boolean, val value: Float) : GestureResult

    /** Released on tile [index] of the extension that belongs to slice [owner]. */
    data class Extension(val owner: Int, val index: Int, val hold: Boolean) : GestureResult

    /** Released on the X button of extension tile [index]. */
    data class ExtensionClose(val owner: Int, val index: Int) : GestureResult
}

/** Callbacks fired while the gesture is in progress. */
interface GestureListener {
    fun onOpen(geometry: PieLayout) {}
    fun onHitChanged(hit: PieHit, previous: PieHit) {}
    fun onHoldEngaged(sliceIndex: Int) {}
    fun onSliderChanged(top: Boolean, value: Float) {}
    fun onClose() {}
}

/**
 * Edge-swipe state machine, independent of Android so it can be unit-tested.
 *
 * Idle → (down in handle) → Pending → (moved [activationPx] inward) → Active → (up) → Idle.
 *
 * Extensions: hovering a slice whose [extensionCount] is above zero opens its extension, a band of
 * tiles around the pie.
 */
class GestureEngine(
    private val activationPx: Float,
    private val geometryFactory: (Edge, Float) -> PieLayout,
    private val hasHoldAction: (Int) -> Boolean = { false },
    private val holdDelayMs: () -> Long = { 500L },
    private val listener: GestureListener = object : GestureListener {},
    private val extensionCount: (Int) -> Int = { 0 },
    private val extensionHold: (Int) -> Boolean = { false },
    /** A release sooner than this after the finger reached a button picks nothing, so a swipe that just passes over rows does nothing. */
    private val releaseGuardMs: () -> Long = { 0L },
    /** After the pie opens by a swipe, nothing is touched for this long, so there is time to look first. */
    private val openLockMs: () -> Long = { 0L },
) {
    enum class Phase { IDLE, PENDING, ACTIVE }

    var phase: Phase = Phase.IDLE
        private set
    var edge: Edge = Edge.RIGHT
        private set
    var geometry: PieLayout? = null
        private set
    var hit: PieHit = PieHit.None
        private set
    var holdActive: Boolean = false
        private set

    /** Slice whose extension is currently shown. */
    var extOwner: Int? = null
        private set

    /** The extension whose tile is under the finger (the shown one, or the one it grew out of). */
    var hitExtOwner: Int? = null
        private set

    private var downX = 0f
    private var downY = 0f
    private var hitSince = 0L
    private var openedAt = Long.MIN_VALUE
    private var lastX = 0f
    private var lastY = 0f
    private var capturedSliderTop: Boolean? = null
    private var lastSliderValue = -1f

    fun onDown(edge: Edge, x: Float, y: Float, timeMs: Long) {
        reset()
        this.edge = edge
        downX = x
        downY = y
        hitSince = timeMs
        phase = Phase.PENDING
    }

    /**
     * Starts an already-open pie (sticky mode) under a new finger. [x],[y] must be on the pie.
     */
    fun resume(edge: Edge, geo: PieLayout, owner: Int?, x: Float, y: Float, timeMs: Long) {
        reset()
        this.edge = edge
        geometry = geo
        extOwner = owner
        phase = Phase.ACTIVE
        hitSince = timeMs
        updateHit(x, y, timeMs)
    }

    /** @return true when the visible state changed. */
    fun onMove(x: Float, y: Float, timeMs: Long): Boolean {
        when (phase) {
            Phase.IDLE -> return false
            Phase.PENDING -> {
                val inward = if (edge == Edge.RIGHT) downX - x else x - downX
                if (inward >= activationPx) {
                    val geo = geometryFactory(edge, downY)
                    // Nothing to show (a pie with no slices, buttons or sliders): the swipe opens nothing.
                    if (geo.isEmpty) {
                        phase = Phase.IDLE
                        return false
                    }
                    geometry = geo
                    phase = Phase.ACTIVE
                    hitSince = timeMs
                    openedAt = timeMs
                    listener.onOpen(geo)
                    updateHit(x, y, timeMs)
                    return true
                }
                // A mostly vertical drag is not ours; give up so we don't trap scrolling users.
                if (abs(y - downY) > activationPx * 4 && inward < activationPx / 2) {
                    phase = Phase.IDLE
                }
                return false
            }

            Phase.ACTIVE -> return updateHit(x, y, timeMs)
        }
    }

    /** Call periodically (or after holdDelay) while ACTIVE. @return true if hold just engaged. */
    fun onTick(timeMs: Long): Boolean {
        if (phase != Phase.ACTIVE || holdActive) return false
        val h = hit
        val ready = timeMs - hitSince >= holdDelayMs()
        if (!ready) return false
        if (h is PieHit.Slice && hasHoldAction(h.index)) {
            holdActive = true
            listener.onHoldEngaged(h.index)
            return true
        }
        val owner = extOwner
        // A layout with its own X on each tile (the list) closes through the X; holding does nothing there.
        if (h is PieHit.Ext && owner != null && extensionHold(owner) && geometry?.hasExtClose != true) {
            holdActive = true
            listener.onHoldEngaged(owner)
            return true
        }
        return false
    }

    fun onUp(x: Float, y: Float, timeMs: Long): GestureResult {
        val result = when (phase) {
            Phase.IDLE, Phase.PENDING -> GestureResult.None
            Phase.ACTIVE -> {
                updateHit(x, y, timeMs)
                onTick(timeMs)
                val captured = capturedSliderTop
                val h = hit
                val guard = releaseGuardMs()
                val tooSoon = guard > 0 && timeMs - hitSince < guard
                when {
                    tooSoon && (h is PieHit.Slice || h is PieHit.RingButton || h is PieHit.Ext || h is PieHit.ExtClose) -> GestureResult.Cancelled
                    captured != null && h is PieHit.Slider -> GestureResult.SliderReleased(captured, h.value)
                    h is PieHit.Slice -> GestureResult.Slice(h.index, holdActive)
                    h is PieHit.RingButton -> GestureResult.RingButton(h.index)
                    h is PieHit.Ext -> GestureResult.Extension(hitExtOwner ?: extOwner ?: -1, h.index, holdActive)
                    h is PieHit.ExtClose -> GestureResult.ExtensionClose(hitExtOwner ?: extOwner ?: -1, h.index)
                    else -> GestureResult.Cancelled
                }
            }
        }
        val wasActive = phase == Phase.ACTIVE
        reset()
        if (wasActive) listener.onClose()
        return result
    }

    fun cancel() {
        val wasActive = phase == Phase.ACTIVE
        reset()
        if (wasActive) listener.onClose()
    }

    /** True while the opening lock still blocks touching anything. */
    fun isLocked(timeMs: Long): Boolean = phase == Phase.ACTIVE && openedAt != Long.MIN_VALUE && timeMs - openedAt < openLockMs()

    /** Re-reads what is under the finger, for when the opening lock has just ended with the finger resting. */
    fun refresh(timeMs: Long): Boolean = if (phase == Phase.ACTIVE) updateHit(lastX, lastY, timeMs) else false

    private fun reset() {
        openedAt = Long.MIN_VALUE
        phase = Phase.IDLE
        geometry = null
        hit = PieHit.None
        holdActive = false
        extOwner = null
        hitExtOwner = null
        capturedSliderTop = null
        lastSliderValue = -1f
    }

    private fun updateHit(x: Float, y: Float, timeMs: Long): Boolean {
        val geo = geometry ?: return false
        lastX = x
        lastY = y
        val newHit = if (isLocked(timeMs)) PieHit.None else computeHit(geo, x, y)

        val previous = hit
        val sameTarget = sameTarget(previous, newHit)
        hit = newHit
        var changed = false
        if (!sameTarget) {
            holdActive = false
            hitSince = timeMs
            listener.onHitChanged(newHit, previous)
            changed = true
        }
        if (newHit is PieHit.Slider && newHit.value != lastSliderValue) {
            lastSliderValue = newHit.value
            listener.onSliderChanged(newHit.top, newHit.value)
            changed = true
        }
        return changed
    }

    private fun computeHit(geo: PieLayout, x: Float, y: Float): PieHit {
        // A slider that is being dragged keeps the finger until it leaves its area.
        val captured = capturedSliderTop
        if (captured != null) {
            val value = geo.sliderCapture(captured, x, y)
            if (value != null) return PieHit.Slider(captured, value)
            capturedSliderTop = null
        }

        val owner = extOwner
        if (owner != null) {
            val count = extensionCount(owner)
            geo.extHitAt(x, y, owner, count)?.let { i ->
                hitExtOwner = owner
                // Closable tiles (recent apps) have an X of their own where the layout draws one.
                if (geo.hasExtClose && extensionHold(owner) && geo.extCloseAt(x, y, owner, count, i)) return PieHit.ExtClose(i)
                // A tile that opens a ring fans it out one band further, up to three bands.
                if (!ExtOwner.isSub(owner)) {
                    val so = ExtOwner.sub(owner, i, count)
                    if (extensionCount(so) > 0) extOwner = so
                }
                return PieHit.Ext(i)
            }
            if (ExtOwner.isSub(owner)) {
                // Back on a tile of the extension it grew out of: that one is current again.
                val po = ExtOwner.parentOf(owner)
                val pc = ExtOwner.parentCount(owner)
                geo.extHitAt(x, y, po, pc)?.let { i ->
                    hitExtOwner = po
                    val so = ExtOwner.sub(po, i, pc)
                    extOwner = if (extensionCount(so) > 0) so else po
                    return PieHit.Ext(i)
                }
            }
            // Between tiles of the extension: nothing, but keep the extension open.
            if (geo.inExtZone(x, y, owner, count)) return PieHit.None
            if (ExtOwner.isSub(owner) && geo.inExtZone(x, y, ExtOwner.parentOf(owner), ExtOwner.parentCount(owner))) {
                extOwner = ExtOwner.parentOf(owner)
                return PieHit.None
            }
        }

        if (hit is PieHit.Slice || hit is PieHit.RingButton) {
            if (geo.keepsHit(x, y, hit)) return hit
        }
        val h = geo.hitTest(x, y)
        when (h) {
            is PieHit.Slice -> extOwner = if (extensionCount(h.index) > 0) h.index else null
            is PieHit.RingButton -> {
                // An outer-ring button that opens a ring fans it out, like a slice does.
                val o = ExtOwner.ring(h.index)
                if (extensionCount(o) > 0) extOwner = o else if (!geo.keepsExtensionOverControls) extOwner = null
            }
            is PieHit.Slider, is PieHit.SliderStep -> if (!geo.keepsExtensionOverControls) extOwner = null
            else -> Unit
        }
        if (h is PieHit.Slider) capturedSliderTop = h.top
        return h
    }

    private fun sameTarget(a: PieHit, b: PieHit): Boolean = when {
        a is PieHit.Slider && b is PieHit.Slider -> a.top == b.top
        else -> a == b
    }
}
