package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlin.math.atan2

/**
 * One slice of a handle's swipe. Angles are measured from straight inward: 0 is horizontal, positive goes up the edge,
 * negative goes down it, so a sector covers [fromDeg] up to [toDeg] (both between -90 and 90).
 */
@Serializable
data class SwipeSector(
    val fromDeg: Int,
    val toDeg: Int,
    val action: ActionRef = ActionRef.None,
    /** Opens instead of [action] when the swipe goes on further. */
    val longAction: ActionRef = ActionRef.None,
)

object SwipeSectors {
    /** The direction of a swipe: [inward] is how far it went away from the edge, [up] how far up the screen. */
    fun angleDeg(inward: Float, up: Float): Float = Math.toDegrees(atan2(up.toDouble(), inward.toDouble())).toFloat()

    /** The sector that [deg] falls in; sectors without an action are skipped. */
    fun find(sectors: List<SwipeSector>, deg: Float): SwipeSector? = sectors.firstOrNull {
        !it.action.isNone && deg >= it.fromDeg && (deg < it.toDeg || (it.toDeg >= 90 && deg <= it.toDeg))
    }

    /** [n] sectors of equal width from the bottom to the top, lowest first; none has an action yet. */
    fun evenSplit(n: Int): List<SwipeSector> {
        val k = n.coerceIn(1, 6)
        val step = 180f / k
        return List(k) { i -> SwipeSector((-90 + i * step).toInt(), if (i == k - 1) 90 else (-90 + (i + 1) * step).toInt()) }
    }

    fun sanitized(list: List<SwipeSector>): List<SwipeSector> = list.take(6).map {
        val from = it.fromDeg.coerceIn(-90, 89)
        it.copy(fromDeg = from, toDeg = it.toDeg.coerceIn(from + 1, 90))
    }
}
