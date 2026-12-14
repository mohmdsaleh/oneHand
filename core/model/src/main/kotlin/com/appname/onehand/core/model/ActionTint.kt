package com.appname.onehand.core.model

/** Colors that tell buttons apart at a glance. */
object ActionTint {
    val palette: List<Long> = listOf(
        0xFF4F8DF7, 0xFFEF5350, 0xFF43A047, 0xFFFFA726, 0xFFAB47BC,
        0xFF26C6DA, 0xFFEC407A, 0xFF9CCC65, 0xFFFFD54F, 0xFF7E57C2,
    )

    /** A stable color for an action: the same action always gets the same color. */
    fun auto(ref: ActionRef): Long {
        if (ref.isNone) return 0L
        val h = ref.toString().fold(7) { a, c -> a * 31 + c.code }
        return palette[Math.floorMod(h, palette.size)]
    }

    /** The button's own color, else the automatic one when asked for, else 0. */
    fun pick(own: Long, ref: ActionRef, auto: Boolean): Long = if (own != 0L) own else if (ref.color != 0L) ref.color else if (auto) auto(ref) else 0L
}
