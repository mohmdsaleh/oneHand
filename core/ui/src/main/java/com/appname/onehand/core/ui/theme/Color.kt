package com.appname.onehand.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.appname.onehand.core.model.AppPalette
import kotlin.math.max
import kotlin.math.min

/** Seed colors for the six preset app themes. */
object Palettes {
    val presets: List<AppPalette> = listOf(
        AppPalette.LILAC, AppPalette.OCEAN, AppPalette.MINT, AppPalette.SUNSET, AppPalette.ROSE, AppPalette.SLATE,
    )

    fun seed(palette: AppPalette, custom: Long): Color = when (palette) {
        AppPalette.LILAC -> Color(0xFF8E6CEF)
        AppPalette.OCEAN -> Color(0xFF3F86D6)
        AppPalette.MINT -> Color(0xFF2FB38E)
        AppPalette.SUNSET -> Color(0xFFEE7B3A)
        AppPalette.ROSE -> Color(0xFFE0507F)
        AppPalette.SLATE -> Color(0xFF5E7290)
        AppPalette.CUSTOM -> Color(custom)
    }

    /** Two-stop gradient used by the swatches in Settings. */
    fun swatch(palette: AppPalette, custom: Long): Pair<Color, Color> {
        val h = hueOf(seed(palette, custom))
        return Color.hsl(h, 0.85f, 0.78f) to Color.hsl(h, 0.6f, 0.45f)
    }
}

fun hueOf(c: Color): Float {
    val r = c.red
    val g = c.green
    val b = c.blue
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val d = mx - mn
    if (d < 1e-5f) return 0f
    val h = when (mx) {
        r -> ((g - b) / d) % 6f
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } * 60f
    return (h + 360f) % 360f
}

private fun hsl(h: Float, s: Float, l: Float): Color = Color.hsl(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

/** Builds a full Material 3 scheme from a seed hue. Ocean dark gives the deep-navy reference look. */
fun schemeFromSeed(seed: Color, dark: Boolean): ColorScheme {
    val h = hueOf(seed)
    val t = h + 60f
    return if (dark) {
        darkColorScheme(
            primary = hsl(h, 1f, 0.83f),
            onPrimary = hsl(h, 1f, 0.17f),
            primaryContainer = hsl(h, 0.55f, 0.28f),
            onPrimaryContainer = hsl(h, 1f, 0.91f),
            inversePrimary = hsl(h, 0.6f, 0.40f),
            secondary = hsl(h, 0.30f, 0.78f),
            onSecondary = hsl(h, 0.30f, 0.18f),
            secondaryContainer = hsl(h, 0.25f, 0.25f),
            onSecondaryContainer = hsl(h, 0.40f, 0.90f),
            tertiary = hsl(t, 0.60f, 0.82f),
            onTertiary = hsl(t, 0.50f, 0.20f),
            tertiaryContainer = hsl(t, 0.30f, 0.30f),
            onTertiaryContainer = hsl(t, 0.80f, 0.92f),
            background = hsl(h, 0.33f, 0.11f),
            onBackground = hsl(h, 0.20f, 0.90f),
            surface = hsl(h, 0.33f, 0.11f),
            onSurface = hsl(h, 0.20f, 0.90f),
            surfaceVariant = hsl(h, 0.20f, 0.24f),
            onSurfaceVariant = hsl(h, 0.15f, 0.76f),
            surfaceTint = hsl(h, 1f, 0.83f),
            inverseSurface = hsl(h, 0.20f, 0.90f),
            inverseOnSurface = hsl(h, 0.30f, 0.15f),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            outline = hsl(h, 0.10f, 0.56f),
            outlineVariant = hsl(h, 0.15f, 0.30f),
            scrim = Color.Black,
            surfaceBright = hsl(h, 0.20f, 0.26f),
            surfaceDim = hsl(h, 0.33f, 0.11f),
            surfaceContainerLowest = hsl(h, 0.33f, 0.08f),
            surfaceContainerLow = hsl(h, 0.30f, 0.13f),
            surfaceContainer = hsl(h, 0.26f, 0.16f),
            surfaceContainerHigh = hsl(h, 0.22f, 0.20f),
            surfaceContainerHighest = hsl(h, 0.20f, 0.24f),
        )
    } else {
        lightColorScheme(
            primary = hsl(h, 0.60f, 0.40f),
            onPrimary = Color.White,
            primaryContainer = hsl(h, 1f, 0.90f),
            onPrimaryContainer = hsl(h, 0.80f, 0.15f),
            inversePrimary = hsl(h, 1f, 0.83f),
            secondary = hsl(h, 0.20f, 0.40f),
            onSecondary = Color.White,
            secondaryContainer = hsl(h, 0.40f, 0.88f),
            onSecondaryContainer = hsl(h, 0.40f, 0.15f),
            tertiary = hsl(t, 0.35f, 0.42f),
            onTertiary = Color.White,
            tertiaryContainer = hsl(t, 0.90f, 0.92f),
            onTertiaryContainer = hsl(t, 0.60f, 0.18f),
            background = hsl(h, 0.60f, 0.98f),
            onBackground = hsl(h, 0.20f, 0.12f),
            surface = hsl(h, 0.60f, 0.98f),
            onSurface = hsl(h, 0.20f, 0.12f),
            surfaceVariant = hsl(h, 0.25f, 0.90f),
            onSurfaceVariant = hsl(h, 0.12f, 0.30f),
            surfaceTint = hsl(h, 0.60f, 0.40f),
            inverseSurface = hsl(h, 0.20f, 0.18f),
            inverseOnSurface = hsl(h, 0.40f, 0.95f),
            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            outline = hsl(h, 0.08f, 0.48f),
            outlineVariant = hsl(h, 0.15f, 0.80f),
            scrim = Color.Black,
            surfaceBright = hsl(h, 0.60f, 0.98f),
            surfaceDim = hsl(h, 0.20f, 0.87f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hsl(h, 0.40f, 0.96f),
            surfaceContainer = hsl(h, 0.35f, 0.94f),
            surfaceContainerHigh = hsl(h, 0.30f, 0.92f),
            surfaceContainerHighest = hsl(h, 0.25f, 0.90f),
        )
    }
}
