package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlin.math.abs

enum class HandleGesture { TAP, DOUBLE_TAP, LONG_PRESS, SWIPE_UP, SWIPE_DOWN }

/** What each touch on the handle itself (not the inward swipe that opens the pie) does. */
@Serializable
data class HandleGestures(
    val tap: ActionRef = ActionRef.None,
    val doubleTap: ActionRef = ActionRef.None,
    val longPress: ActionRef = ActionRef.None,
    val swipeUp: ActionRef = ActionRef.None,
    val swipeDown: ActionRef = ActionRef.None,
) {
    operator fun get(g: HandleGesture): ActionRef = when (g) {
        HandleGesture.TAP -> tap
        HandleGesture.DOUBLE_TAP -> doubleTap
        HandleGesture.LONG_PRESS -> longPress
        HandleGesture.SWIPE_UP -> swipeUp
        HandleGesture.SWIPE_DOWN -> swipeDown
    }

    fun with(g: HandleGesture, ref: ActionRef): HandleGestures = when (g) {
        HandleGesture.TAP -> copy(tap = ref)
        HandleGesture.DOUBLE_TAP -> copy(doubleTap = ref)
        HandleGesture.LONG_PRESS -> copy(longPress = ref)
        HandleGesture.SWIPE_UP -> copy(swipeUp = ref)
        HandleGesture.SWIPE_DOWN -> copy(swipeDown = ref)
    }

    val any: Boolean get() = HandleGesture.entries.any { !get(it).isNone }
}

/** Tells taps, long presses and vertical swipes on the handle apart. Pure, so it is unit-tested. */
object HandleGestureClassifier {
    const val LONG_PRESS_MS = 450L
    const val DOUBLE_TAP_MS = 300L

    /**
     * Classifies one finished touch from its total movement and duration. Returns null when it moved
     * mostly sideways (that is the pie swipe, which the gesture engine handles).
     */
    fun classify(dx: Float, dy: Float, durationMs: Long, slopPx: Float): HandleGesture? {
        if (abs(dy) > slopPx && abs(dy) >= abs(dx)) return if (dy < 0) HandleGesture.SWIPE_UP else HandleGesture.SWIPE_DOWN
        if (abs(dx) > slopPx) return null
        return if (durationMs >= LONG_PRESS_MS) HandleGesture.LONG_PRESS else HandleGesture.TAP
    }

    fun isDoubleTap(previousTapUpMs: Long?, tapUpMs: Long): Boolean =
        previousTapUpMs != null && tapUpMs - previousTapUpMs in 0..DOUBLE_TAP_MS
}
