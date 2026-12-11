package com.appname.onehand.core.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appname.onehand.core.model.AppSettings

fun isDark(settings: AppSettings, systemDark: Boolean): Boolean {
    val now = java.util.Calendar.getInstance()
    val minutes = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
    return com.appname.onehand.core.model.ThemeSchedule.isDark(
        settings.themeMode, settings.darkFromMinutes, settings.darkToMinutes, minutes, systemDark,
    )
}

/** Same color logic for the app and the overlay (which has no Activity theme). */
fun appColorScheme(context: Context, settings: AppSettings, dark: Boolean): ColorScheme =
    if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        schemeFromSeed(Palettes.seed(settings.appPalette, settings.customPaletteColor), dark)
    }

fun systemIsDark(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val base = Typography()
val AppTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun AppTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = isDark(settings, isSystemInDarkTheme())
    val scheme = appColorScheme(LocalContext.current, settings, dark)
    val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val compact = when (settings.uiDensity) {
        com.appname.onehand.core.model.UiDensity.COMPACT -> true
        com.appname.onehand.core.model.UiDensity.COMFORTABLE -> false
        com.appname.onehand.core.model.UiDensity.AUTO -> width >= 600
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Tablets get tighter spacing and slightly smaller text; the person's own text size comes on top.
    val fontScale = density.fontScale * settings.uiTextScalePercent / 100f * (if (compact) 0.92f else 1f)
    androidx.compose.runtime.CompositionLocalProvider(
        LocalCompactUi provides compact,
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, fontScale),
    ) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}

/** True on tablets (or when chosen in Settings): tighter paddings and smaller controls. */
val LocalCompactUi = androidx.compose.runtime.staticCompositionLocalOf { false }
