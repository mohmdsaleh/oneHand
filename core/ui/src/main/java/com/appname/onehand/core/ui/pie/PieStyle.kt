package com.appname.onehand.core.ui.pie

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.appname.onehand.core.model.ColorSource
import com.appname.onehand.core.model.ColorStyle
import com.appname.onehand.core.model.OpenAnimation
import com.appname.onehand.core.model.PieThemeId
import com.appname.onehand.core.model.SizeContext
import com.appname.onehand.core.model.ThemeCustomization

/** Fully resolved visual parameters of the pie for one theme + customization. */
@Immutable
data class PieStyle(
    val wedge: Color,
    val wedgeHighlight: Color,
    val wedgeHold: Color,
    val icon: Color,
    val iconHighlight: Color,
    val outline: Color?,
    val outlineWidthDp: Float,
    val track: Color,
    val trackFill: Color,
    val chipBackground: Color,
    val chipText: Color,
    val centerText: Color,
    val scrimAlpha: Float,
    val shadowAlpha: Float,
    val highlightScale: Float,
    val cornerDp: Float,
    val holeFraction: Float,
    val gapDp: Float,
    val iconSizeDp: Float,
    val showLabels: Boolean,
    val animSpeed: Float,
    val openAnimation: OpenAnimation,
    /** Blur radius behind the pie window in dp (glass theme), 0 = none. */
    val windowBlurDp: Float = 0f,
    val listMode: Boolean = false,
    val listWidthDp: Float = 190f,
    val listHeightDp: Float = 46f,
    val listTextSp: Float = 15f,
    val listEdgeDistanceDp: Float = 44f,
    val listShowButtons: Boolean = true,
    val listShowSliders: Boolean = true,
    val listRowGapDp: Float = -1f,
    val listRowOpacity: Float = 1f,
    val listBorderDp: Float = 0f,
    val listTextWeight: Int = 2,
    val listCenterText: Boolean = false,
    val listShowIcons: Boolean = true,
    val listAccentBar: Boolean = false,
    val listGrowDp: Float = 3f,
    val listIconTile: Boolean = false,
    val buttonColorStrength: Float = 0.7f,
    val listSubtitles: Boolean = false,
    val listDividers: Boolean = false,
    val listStickyPercent: Int = 20,
    val listDeadZoneDp: Float = 0f,
    val listReleaseGuardMs: Int = 0,
    val listIconRight: Boolean = false,
    val listAnchor: Int = 0,
    val listButtonColumns: Int = 4,
    val listSliderHeightPercent: Int = 82,
    /** Multiplier for text used as an icon; 1 = automatic fit. */
    val textScale: Float = 1f,
    /** Radius of the pie, resolved to dp for this screen. */
    val pieSizeDp: Float = 170f,
    /** Color of the X that closes a recent app, and of the cross drawn on it. */
    val danger: Color = Color(0xFFFFB4AB),
    val dangerOn: Color = Color(0xFF690005),
)

private fun contrastOn(c: Color): Color = if (c.luminance() > 0.45f) Color(0xFF14202E) else Color(0xFFF1F5FA)

/**
 * Builds the look of the pie. Lengths in [c] and [pieSize] are in the size unit of the settings;
 * [sizes] turns them into dp for the screen being drawn on, so the style always holds dp.
 */
fun resolvePieStyle(theme: PieThemeId, c: ThemeCustomization, scheme: ColorScheme, sizes: SizeContext, pieSize: Int): PieStyle {
    var wedge: Color
    var highlight: Color
    if (c.colorSource == ColorSource.CUSTOM) {
        wedge = Color(c.backgroundColor)
        highlight = Color(c.highlightColor)
        when (c.colorStyle) {
            ColorStyle.VIBRANT -> wedge = lerp(wedge, highlight, 0.18f)
            ColorStyle.NEUTRAL -> highlight = lerp(highlight, contrastOn(wedge), 0.15f)
            ColorStyle.TONAL -> Unit
        }
    } else {
        when (c.colorStyle) {
            ColorStyle.TONAL -> {
                wedge = lerp(scheme.surfaceContainerHigh, scheme.primary, 0.22f)
                highlight = scheme.primary
            }

            ColorStyle.VIBRANT -> {
                wedge = scheme.primaryContainer
                highlight = scheme.tertiary
            }

            ColorStyle.NEUTRAL -> {
                wedge = scheme.surfaceContainerHighest
                highlight = scheme.onSurface
            }
        }
    }

    var outline: Color? = null
    var outlineWidth = 0f
    var scale = 1.06f
    when (theme) {
        PieThemeId.EXPRESSIVE -> scale = 1.12f
        PieThemeId.GLASS -> {
            // 0 % transparency is solid, 100 % is almost invisible; the edge gets brighter as it clears.
            val t = (c.glassTransparency / 100f).coerceIn(0f, 1f)
            wedge = wedge.copy(alpha = (1f - t * 0.92f).coerceIn(0.06f, 1f))
            highlight = highlight.copy(alpha = (1f - t * 0.45f).coerceIn(0.4f, 1f))
            outline = Color.White.copy(alpha = 0.1f + 0.2f * t)
            outlineWidth = 1f
        }

        PieThemeId.LIST -> scale = 1.03f

        PieThemeId.RETRO -> {
            outline = Color(0xFFF3E3C3)
            outlineWidth = 2f
        }

        PieThemeId.MONOLITH -> scale = 1.05f
        PieThemeId.NOIR -> {
            outline = Color.White.copy(alpha = 0.65f)
            outlineWidth = 1.5f
            scale = 1.04f
        }

        PieThemeId.BLOOM -> scale = 1.14f
        PieThemeId.PAPER -> {
            outline = Color(0xFF2B2B2B).copy(alpha = 0.55f)
            outlineWidth = 1.25f
            scale = 1.05f
        }

        PieThemeId.AURORA -> {
            wedge = lerp(wedge, scheme.tertiary, 0.3f)
            highlight = lerp(highlight, scheme.secondary, 0.35f)
            outline = Color.White.copy(alpha = 0.18f)
            outlineWidth = 1f
            scale = 1.1f
        }
        PieThemeId.NEON -> {
            outline = highlight.copy(alpha = 0.7f)
            outlineWidth = 1.5f
        }
    }

    val iconColor = when (theme) {
        PieThemeId.RETRO -> Color(0xFFF3E3C3)
        PieThemeId.NEON -> highlight
        else -> contrastOn(wedge.copy(alpha = 1f))
    }
    val chipBg = when (theme) {
        PieThemeId.RETRO -> Color(0xFFF3E3C3)
        PieThemeId.NOIR -> Color.White
        else -> Color.White
    }
    return PieStyle(
        wedge = wedge,
        wedgeHighlight = highlight,
        wedgeHold = lerp(highlight, scheme.tertiary, 0.55f),
        icon = iconColor,
        iconHighlight = contrastOn(highlight.copy(alpha = 1f)),
        outline = outline,
        outlineWidthDp = outlineWidth,
        track = wedge,
        trackFill = highlight,
        chipBackground = chipBg,
        chipText = Color(0xFF14202E),
        centerText = Color.White,
        scrimAlpha = c.dimPercent / 100f,
        shadowAlpha = c.shadowPercent / 100f,
        highlightScale = scale,
        cornerDp = sizes.dp(c.cornerDp),
        holeFraction = c.holePercent / 100f,
        gapDp = sizes.dp(c.gapDp),
        iconSizeDp = sizes.dp(c.iconSizeDp),
        pieSizeDp = sizes.dp(pieSize),
        danger = scheme.error,
        dangerOn = scheme.onError,
        showLabels = c.showLabels,
        animSpeed = (c.animSpeedPercent / 100f).coerceIn(0.25f, 3f),
        openAnimation = c.openAnimation,
        windowBlurDp = if (theme == PieThemeId.GLASS) c.glassBlur * 0.32f else 0f,
        listMode = theme == PieThemeId.LIST,
        listWidthDp = sizes.dp(c.listWidthDp),
        listHeightDp = sizes.dp(c.listHeightDp),
        listTextSp = c.listTextSp.toFloat(),
        listEdgeDistanceDp = sizes.dp(c.listEdgeDistanceDp),
        listShowButtons = c.listShowButtons,
        listShowSliders = c.listShowSliders,
        listRowGapDp = if (c.listRowGapDp < 0) -1f else sizes.dp(c.listRowGapDp),
        listRowOpacity = c.listRowOpacityPercent.coerceIn(30, 100) / 100f,
        listBorderDp = c.listBorderDp.coerceIn(0, 6).toFloat(),
        listTextWeight = c.listTextWeight.coerceIn(0, 3),
        listCenterText = c.listCenterText,
        listShowIcons = c.listShowIcons,
        listAccentBar = c.listAccentBar,
        listGrowDp = c.listGrowDp.coerceIn(0, 10).toFloat(),
        listIconTile = c.listIconTile,
        listSubtitles = c.listSubtitles,
        listDividers = c.listDividers,
        buttonColorStrength = (c.buttonColorStrength / 100f).coerceIn(0.2f, 1f),
        listStickyPercent = c.listStickyPercent.coerceIn(0, 60),
        listDeadZoneDp = sizes.dp(c.listDeadZoneDp).coerceIn(0f, 30f),
        listReleaseGuardMs = c.listReleaseGuardMs.coerceIn(0, 600),
        listIconRight = c.listIconRight,
        listAnchor = c.listAnchor.coerceIn(0, 3),
        listButtonColumns = c.listButtonColumns.coerceIn(2, 6),
        listSliderHeightPercent = c.listSliderHeightPercent.coerceIn(50, 120),
        textScale = c.textScalePercent / 100f,
    )
}

/** Fill of a button: the theme fill, tinted with the button's own color when it has one. */
fun PieStyle.itemFill(base: Color, item: PieItemUi, highlighted: Boolean = false): Color =
    if (item.tint == 0L) base else lerp(base, Color(item.tint), if (highlighted) minOf(1f, buttonColorStrength + 0.25f) else buttonColorStrength)

/** Icon and text color on [fill]; readable on any tint. Untinted items keep [default]. */
fun contentOn(fill: Color, item: PieItemUi, default: Color): Color =
    if (item.tint == 0L) default else if (fill.luminance() > 0.55f) Color(0xFF111111) else Color.White
