package com.appname.onehand.core.model

import kotlin.math.max
import kotlin.math.min

/** Where the button bar of a selection goes, so that it does not sit on the dots that resize it. */
object BarPlacement {
    /**
     * The top of a bar [bar] pixels tall on a screen [screen] tall, for a selection from [top] to [bottom].
     * The dots sit on the top edge, the middle and the bottom edge; [reach] is how far one extends.
     */
    fun place(top: Float, bottom: Float, bar: Float, screen: Float, reach: Float, margin: Float): Float {
        val middle = (top + bottom) / 2f
        val lowest = max(margin, screen - bar - margin)
        // Outside the selection first, then in the gaps between the rows of dots, then the ends of the screen.
        val wanted = listOf(
            bottom + reach,
            top - reach - bar,
            bottom - reach - bar,
            top + reach,
            middle - reach - bar,
            middle + reach,
            lowest,
            margin,
        )
        fun covered(y: Float): Int {
            fun hit(row: Float) = row + reach > y && row - reach < y + bar
            // The corners matter more than the middle dots.
            return (if (hit(top)) 2 else 0) + (if (hit(middle)) 1 else 0) + (if (hit(bottom)) 2 else 0)
        }
        val inside = wanted.filter { it >= margin && it <= lowest }
        return inside.firstOrNull { covered(it) == 0 }
            ?: (inside + listOf(min(lowest, max(margin, middle - bar / 2f)))).minBy { covered(it) }
    }
}
