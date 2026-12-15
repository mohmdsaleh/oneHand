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
    /** List theme: space between rows, -1 follows the general gap. */
    val listRowGapDp: Int = -1,
    /** List theme: how solid the rows are, percent. */
    val listRowOpacityPercent: Int = 100,
    /** List theme: width of a line around each row, 0 for none. */
    val listBorderDp: Int = 0,
    /** List theme: text weight, 0 = light, 1 = normal, 2 = semi-bold, 3 = bold. */
    val listTextWeight: Int = 2,
    /** List theme: center the text in the row instead of starting at the icon. */
    val listCenterText: Boolean = false,
    /** List theme: show the icons next to the text. */
    val listShowIcons: Boolean = true,
    /** List theme: a coloured bar on the edge of every row. */
    val listAccentBar: Boolean = false,
    /** List theme: how much the row under the finger grows. */
    val listGrowDp: Int = 3,
    /** List theme: the icon's own background tile in the row. */
    val listIconTile: Boolean = false,
    /** Gives every button a color of its own, picked from the action, so they can be told apart quickly. */
    val autoButtonColors: Boolean = false,
    /** List rows: a second, smaller line under the name (what kind of action it is). */
    val listSubtitles: Boolean = false,
    /** List rows: a thin line between rows. */
    val listDividers: Boolean = false,
    /** How much of the button color shows in the fill, percent (20-100). */
    val buttonColorStrength: Int = 70,
    /** List theme: icons on the right end of the row. */
    val listIconRight: Boolean = false,
    /** List theme: where the list sits on the screen: 0 follows the finger, 1 centered, 2 at the top, 3 at the bottom. */
    val listAnchor: Int = 0,
    /** List theme: round buttons per row under the list (2-6). */
    val listButtonColumns: Int = 4,
    /** List theme: height of the slider bars relative to a row, percent. */
    val listSliderHeightPercent: Int = 82,
    /** List theme: how far past a row's edge the finger may go before the next row is picked, percent of a row. */
    val listStickyPercent: Int = 20,
    /** List theme: strip at the top and bottom of every row where nothing is picked. */
    val listDeadZoneDp: Int = 0,
    /** List theme: lifting the finger sooner than this after it reached a row picks nothing (0 = off). */
    val listReleaseGuardMs: Int = 0,
    /** Size of text used as a button's icon, 100 = automatic. The text is fitted to the button either way. */
    val textScalePercent: Int = 100,
) {
    /** The list theme's sizes multiplied by [pct] percent. */
    fun scaledBy(pct: Int): ThemeCustomization {
        if (pct == 100) return this
        return mapSizes { kotlin.math.max(0, (it * pct / 100f).toInt()) }.copy(listTextSp = kotlin.math.max(8, (listTextSp * pct / 100f).toInt()))
    }

    /** Applies [f] to every field that is a length, which follow the size unit. */
    fun mapSizes(f: (Int) -> Int): ThemeCustomization = copy(
        cornerDp = f(cornerDp), gapDp = f(gapDp), iconSizeDp = f(iconSizeDp),
        listWidthDp = f(listWidthDp), listHeightDp = f(listHeightDp), listEdgeDistanceDp = f(listEdgeDistanceDp),
        listRowGapDp = if (listRowGapDp < 0) listRowGapDp else f(listRowGapDp), listDeadZoneDp = f(listDeadZoneDp),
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

/** Ready-made looks for the list theme; they change only the list's own fields. */
enum class ListPreset { COMPACT, CARDS, PILLS, MINIMAL, OUTLINED }

object ListPresets {
    fun apply(c: ThemeCustomization, p: ListPreset): ThemeCustomization = when (p) {
        ListPreset.COMPACT -> c.copy(
            listHeightDp = 36, listWidthDp = 170, listTextSp = 13, iconSizeDp = 20, cornerDp = 10, listRowGapDp = 3,
            listRowOpacityPercent = 100, listBorderDp = 0, listIconTile = false, listAccentBar = false, listTextWeight = 2, listGrowDp = 2,
        )
        ListPreset.CARDS -> c.copy(
            listHeightDp = 56, listWidthDp = 210, listTextSp = 16, iconSizeDp = 26, cornerDp = 16, listRowGapDp = 8,
            shadowPercent = 35, listRowOpacityPercent = 100, listBorderDp = 0, listIconTile = true, listAccentBar = false, listTextWeight = 2, listGrowDp = 4,
        )
        ListPreset.PILLS -> c.copy(
            listHeightDp = 44, listWidthDp = 190, listTextSp = 15, iconSizeDp = 22, cornerDp = 40, listRowGapDp = 6,
            listRowOpacityPercent = 100, listBorderDp = 0, listIconTile = true, listAccentBar = false, listTextWeight = 2, listGrowDp = 4,
        )
        ListPreset.MINIMAL -> c.copy(
            listHeightDp = 42, listTextSp = 15, cornerDp = 12, listRowGapDp = 4, shadowPercent = 0,
            listRowOpacityPercent = 45, listBorderDp = 1, listIconTile = false, listAccentBar = false, listTextWeight = 1, listGrowDp = 2,
        )
        ListPreset.OUTLINED -> c.copy(
            listHeightDp = 46, cornerDp = 14, listRowGapDp = 6, shadowPercent = 0,
            listRowOpacityPercent = 30, listBorderDp = 2, listIconTile = false, listAccentBar = true, listTextWeight = 3, listGrowDp = 3,
        )
    }
}
