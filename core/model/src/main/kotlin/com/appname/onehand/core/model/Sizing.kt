package com.appname.onehand.core.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns a stored length into dp on the screen the menu is drawn on.
 *
 * DP: the stored number is dp and is used as it is, so it looks the same on every screen.
 * PERCENT: the stored number is tenths of a percent of the screen's short side (of its height for
 * the length of a handle along the edge), so the menu grows and shrinks with the screen. That is
 * what a foldable needs: its inner and outer screens differ a lot in size.
 */
class SizeContext(
    val unit: SizeUnit,
    val shortSidePx: Float,
    val heightPx: Float,
    val density: Float,
) {
    private val d: Float get() = max(density, 0.01f)

    /** A length (size, thickness, corner, gap …) as dp. */
    fun dp(stored: Int): Float = if (unit == SizeUnit.DP) stored.toFloat() else stored / 1000f * shortSidePx / d

    /** A length measured along the screen edge (the handle's length) as dp. */
    fun edgeLengthDp(stored: Int): Float = if (unit == SizeUnit.DP) stored.toFloat() else stored / 1000f * heightPx / d

    companion object {
        fun of(settings: AppSettings, widthPx: Int, heightPx: Int, density: Float) =
            SizeContext(settings.sizeUnit, min(widthPx, heightPx).toFloat(), heightPx.toFloat(), density)
    }
}

/** Converts stored lengths between dp and percent. */
object SizeConversion {
    /** Screen size used where no real screen is at hand: the defaults of a theme in percent. */
    const val NOMINAL_SHORT_DP = 360f
    const val NOMINAL_HEIGHT_DP = 800f

    fun nominalPermille(dp: Int, referenceDp: Float): Int = (dp / referenceDp * 1000f).roundToInt()

    /** Converts one stored length. [referencePx] is the screen length the percent is taken of. */
    fun value(v: Int, from: SizeUnit, to: SizeUnit, referencePx: Float, density: Float): Int {
        if (from == to) return v
        val ref = max(referencePx, 1f)
        val d = max(density, 0.01f)
        return if (to == SizeUnit.PERCENT) (v * d / ref * 1000f).roundToInt() else (v / 1000f * ref / d).roundToInt()
    }

    /**
     * Converts every length of [s] to [to] using the real screen, so nothing changes size when the
     * unit is switched: the lengths of every handle and of the pie behind it (every theme, also the
     * ones never edited), and the mouse pad and pointer sizes.
     */
    fun convert(s: AppSettings, to: SizeUnit, widthPx: Int, heightPx: Int, density: Float): AppSettings {
        val from = s.sizeUnit
        if (from == to) return s
        val short = min(widthPx, heightPx).toFloat()
        val height = heightPx.toFloat()
        fun along(v: Int) = value(v, from, to, short, density)
        fun edge(v: Int) = value(v, from, to, height, density)
        val handles = s.handles.map { h ->
            val view = s.view(h.id)
            val themes = PieThemeId.entries.associateWith { id -> view.customization(id).mapSizes(::along) }
            h.copy(
                lengthDp = edge(h.lengthDp),
                thicknessDp = max(1, along(h.thicknessDp)),
                profile = h.profile.copy(pieSizeDp = along(h.profile.pieSizeDp), themeCustomizations = themes),
            )
        }
        val converted = s.copy(
            sizeUnit = to,
            handles = handles,
            mousePadWidthDp = along(s.mousePadWidthDp),
            mousePadHeightDp = along(s.mousePadHeightDp),
            mouseCursorSizeDp = along(s.mouseCursorSizeDp),
        )
        // Keep the flat view in step with the handle being edited.
        return converted.view(converted.selectedHandleId)
    }
}
