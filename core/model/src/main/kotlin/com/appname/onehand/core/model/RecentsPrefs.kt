package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** How a list of recent apps is drawn. */
@Serializable
enum class RecentsShape { PILLS, ROWS, ICONS }

/** How many recent apps show and how the list looks; one set for the whole app, scaled per screen with [ScreenTweaks]. */
@Serializable
data class RecentsPrefs(
    val count: Int = 10,
    /** Open as a list next to the finger (like an extension) instead of a panel in the middle. */
    val beside: Boolean = true,
    val shape: RecentsShape = RecentsShape.PILLS,
    val rowDp: Int = 52,
    val gapDp: Int = 4,
    val iconDp: Int = 40,
    val textSp: Int = 14,
    val widthDp: Int = 200,
    val cornerDp: Int = 18,
    val opacity: Int = 94,
    val closeButton: Boolean = true,
    /** Colors; 0 follows the app theme. */
    val bgColor: Long = 0,
    val textColor: Long = 0,
    val borderColor: Long = 0,
    val borderDp: Int = 0,
    val boldText: Boolean = true,
    val showText: Boolean = true,
    /** The app that is open now is in the list too, as on the system's Recents screen. */
    val showCurrent: Boolean = true,
    /** Resting on an app shows a small picture of it (needs Shizuku). */
    val peek: Boolean = true,
    /** An app can be dragged out of the list into split screen or a free window. */
    val dragOut: Boolean = true,
) {
    fun sanitized() = copy(
        count = count.coerceIn(1, 20), rowDp = rowDp.coerceIn(28, 120), gapDp = gapDp.coerceIn(0, 40),
        iconDp = iconDp.coerceIn(16, 96), textSp = textSp.coerceIn(9, 28), widthDp = widthDp.coerceIn(120, 600),
        cornerDp = cornerDp.coerceIn(0, 60), opacity = opacity.coerceIn(30, 100), borderDp = borderDp.coerceIn(0, 8),
    )

    /** Every length multiplied by [pct] percent, for a screen that needs bigger or smaller lists. */
    fun scaled(pct: Int): RecentsPrefs {
        if (pct == 100) return this
        fun f(v: Int) = (v * pct / 100f).roundToInt()
        return copy(rowDp = f(rowDp), gapDp = f(gapDp), iconDp = f(iconDp), textSp = f(textSp), widthDp = f(widthDp), cornerDp = f(cornerDp)).sanitized()
    }
}

/** Size adjustments for one particular screen (the key is a [DisplayKey]), e.g. the cover screen of a foldable. */
@Serializable
data class ScreenTweaks(
    val pieSizePercent: Int = 100,
    val listSizePercent: Int = 100,
    val recentsSizePercent: Int = 100,
    /** How many recent apps on this screen; 0 follows [RecentsPrefs.count]. */
    val recentsCount: Int = 0,
) {
    fun sanitized() = copy(
        pieSizePercent = pieSizePercent.coerceIn(40, 200), listSizePercent = listSizePercent.coerceIn(40, 200),
        recentsSizePercent = recentsSizePercent.coerceIn(40, 200), recentsCount = recentsCount.coerceIn(0, 20),
    )
}

/** A named setup tied to screens: which handles show there and the sizes to use, e.g. "Outer", "Inner" or "DeX". */
@Serializable
data class ScreenProfile(
    val id: String,
    val name: String,
    /** Screens ([DisplayKey]) that use this setup. */
    val screens: List<String> = emptyList(),
    /** Handles shown on those screens. */
    val handleIds: List<String> = emptyList(),
    val tweaks: ScreenTweaks = ScreenTweaks(),
)
