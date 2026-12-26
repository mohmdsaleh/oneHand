package com.appname.onehand.core.model

import kotlin.math.abs

/** Where an app dragged out of the recent list was let go. */
enum class PeekZone { NONE, SPLIT, WINDOW }

/** A rested-on app and whether it is being dragged: it is dragged once the finger moves well to the side. */
class PeekState {
    var held: String? = null
        private set
    var dragging = false
        private set
    private var fromX = 0f

    fun hold(pkg: String, x: Float) {
        held = pkg
        dragging = false
        fromX = x
    }

    fun move(x: Float, far: Float, canDrag: Boolean) {
        if (held != null && canDrag && abs(x - fromX) > far) dragging = true
    }

    /** The top of the screen splits it, the middle floats it; the bottom, or back over the list, does nothing. */
    fun zone(x: Float, y: Float, height: Float, far: Float): PeekZone = when {
        !dragging || abs(x - fromX) <= far -> PeekZone.NONE
        y < height * SPLIT_BELOW -> PeekZone.SPLIT
        y < height * WINDOW_BELOW -> PeekZone.WINDOW
        else -> PeekZone.NONE
    }

    fun clear() {
        held = null
        dragging = false
    }

    companion object {
        const val SPLIT_BELOW = 0.34f
        const val WINDOW_BELOW = 0.74f
    }
}
