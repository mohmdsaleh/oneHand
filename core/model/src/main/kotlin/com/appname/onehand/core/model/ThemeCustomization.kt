package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

/** Every tunable value of a pie theme. Defaults depend on the theme, see [PieThemeDefaults]. */
@Serializable
data class ThemeCustomization(
    val colorSource: ColorSource = ColorSource.APP_THEME,
    val colorStyle: ColorStyle = ColorStyle.TONAL,
    /** ARGB, used when [colorSource] is CUSTOM. */
    val highlightColor: Long = 0xFFA8D1FF,
    /** ARGB, used when [colorSource] is CUSTOM. */
    val backgroundColor: Long = 0xFF1E2733,
    val holePercent: Int = 42,
    val cornerDp: Int = 12,
    val gapDp: Int = 4,
    val shadowPercent: Int = 30,
    val dimPercent: Int = 40,
    val iconSizeDp: Int = 24,
    val showLabels: Boolean = false,
    val animSpeedPercent: Int = 100,
    val openAnimation: OpenAnimation = OpenAnimation.FAN,
    /** Glass theme: how see-through the slices are, 0 = solid, 100 = almost invisible. */
    val glassTransparency: Int = 42,
    /** Glass theme: blur of whatever is behind the pie (Android 12+ on devices that support it). */
    val glassBlur: Int = 40,
    /** List theme: width of the buttons. */
    val listWidthDp: Int = 190,
    /** List theme: height of every button. */
    val listHeightDp: Int = 46,
    /** List theme: text size inside the buttons. */
    val listTextSp: Int = 15,
    /** List theme: dead strip between the screen edge and the list, so the swipe doesn't land on a button. */
    val listEdgeDistanceDp: Int = 44,
    /** List theme: show the ring buttons as a row of round buttons under the list. */
    val listShowButtons: Boolean = true,
    /** List theme: show the two sliders as bars under the list. */
    val listShowSliders: Boolean = true,
    /** Size of text used as a button's icon, 100 = automatic. The text is fitted to the button either way. */
    val textScalePercent: Int = 100,
) {
    /** Applies [f] to every field that is a length, which follow the size unit. */
    fun mapSizes(f: (Int) -> Int): ThemeCustomization = copy(
        cornerDp = f(cornerDp), gapDp = f(gapDp), iconSizeDp = f(iconSizeDp),
        listWidthDp = f(listWidthDp), listHeightDp = f(listHeightDp), listEdgeDistanceDp = f(listEdgeDistanceDp),
    )
}

object PieThemeDefaults {
    /** Defaults of [id], with the lengths in [unit] (percent uses a nominal 360 dp wide screen). */
    fun forTheme(id: PieThemeId, unit: SizeUnit = SizeUnit.DP): ThemeCustomization {
        val dp = inDp(id)
        return if (unit == SizeUnit.DP) dp else dp.mapSizes { SizeConversion.nominalPermille(it, SizeConversion.NOMINAL_SHORT_DP) }
    }

    private fun inDp(id: PieThemeId): ThemeCustomization = when (id) {
        PieThemeId.EXPRESSIVE -> ThemeCustomization()
        PieThemeId.GLASS -> ThemeCustomization(
            holePercent = 38, cornerDp = 18, gapDp = 3, shadowPercent = 20, dimPercent = 25,
            openAnimation = OpenAnimation.POP,
        )

        PieThemeId.RETRO -> ThemeCustomization(
            colorSource = ColorSource.CUSTOM, highlightColor = 0xFFFF7F66, backgroundColor = 0xFF3B2A22,
            holePercent = 36, cornerDp = 6, gapDp = 5, shadowPercent = 0, dimPercent = 35,
            openAnimation = OpenAnimation.SLIDE,
        )

        PieThemeId.MONOLITH -> ThemeCustomization(
            colorSource = ColorSource.CUSTOM, highlightColor = 0xFF1F4E9C, backgroundColor = 0xFFE6ECF4,
            holePercent = 44, cornerDp = 10, gapDp = 3, shadowPercent = 25, dimPercent = 30,
        )

        PieThemeId.NOIR -> ThemeCustomization(
            colorSource = ColorSource.CUSTOM, highlightColor = 0xFFFFFFFF, backgroundColor = 0xFF000000,
            colorStyle = ColorStyle.NEUTRAL, holePercent = 40, cornerDp = 4, gapDp = 2,
            shadowPercent = 0, dimPercent = 55, openAnimation = OpenAnimation.FADE,
        )

        PieThemeId.BLOOM -> ThemeCustomization(
            colorStyle = ColorStyle.VIBRANT, holePercent = 30, cornerDp = 22, gapDp = 6,
            shadowPercent = 35, dimPercent = 30, openAnimation = OpenAnimation.POP,
        )

        PieThemeId.LIST -> ThemeCustomization(
            holePercent = 40, cornerDp = 23, gapDp = 6, shadowPercent = 25, dimPercent = 40,
            openAnimation = OpenAnimation.SLIDE,
        )

        PieThemeId.PAPER -> ThemeCustomization(
            colorSource = ColorSource.CUSTOM, highlightColor = 0xFF2B2B2B, backgroundColor = 0xFFF6F1E7,
            holePercent = 40, cornerDp = 14, gapDp = 4, shadowPercent = 12, dimPercent = 25,
            openAnimation = OpenAnimation.BOUNCE,
        )

        PieThemeId.AURORA -> ThemeCustomization(
            colorStyle = ColorStyle.VIBRANT, holePercent = 34, cornerDp = 16, gapDp = 3,
            shadowPercent = 30, dimPercent = 35, openAnimation = OpenAnimation.SPIN,
        )

        PieThemeId.NEON -> ThemeCustomization(
            colorSource = ColorSource.CUSTOM, highlightColor = 0xFF39FFB0, backgroundColor = 0xFF0B0F1A,
            colorStyle = ColorStyle.VIBRANT, holePercent = 46, cornerDp = 8, gapDp = 4,
            shadowPercent = 10, dimPercent = 50,
        )
    }
}
