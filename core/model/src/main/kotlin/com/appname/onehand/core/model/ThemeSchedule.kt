package com.appname.onehand.core.model

/** Decides light or dark for the app and the pie, including the "dark at night" schedule. */
object ThemeSchedule {
    /** @param from minutes after midnight when dark starts, [to] when it ends; the range may wrap past midnight. */
    fun isDark(mode: ThemeMode, from: Int, to: Int, minutesOfDay: Int, systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.SCHEDULE -> when {
            from == to -> false
            from < to -> minutesOfDay in from until to
            else -> minutesOfDay >= from || minutesOfDay < to
        }
    }

    /** Easing curve for the bounce open animation: overshoots 1 a little, then settles. */
    fun bounce(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val u = x - 1f
        return 1f + c3 * u * u * u + c1 * u * u
    }
}
