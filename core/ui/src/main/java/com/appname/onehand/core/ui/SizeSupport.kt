package com.appname.onehand.core.ui

import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.SizeContext
import com.appname.onehand.core.model.SizeConversion
import com.appname.onehand.core.model.SizeUnit
import com.appname.onehand.core.ui.components.LabeledSlider
import kotlin.math.roundToInt

/** Full size of the display the app is on, in pixels (the inner or the outer screen of a foldable). */
fun displaySizePx(context: Context): Pair<Int, Int> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            val b = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            return b.width() to b.height()
        }
    }
    val m = context.resources.displayMetrics
    return m.widthPixels to m.heightPixels
}

/** Resolves stored lengths for the screen the app is on; recomputed when the screen changes (folding). */
@Composable
fun rememberSizeContext(settings: AppSettings): SizeContext {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    return remember(settings.sizeUnit, config, context) {
        val (w, h) = displaySizePx(context)
        SizeContext.of(settings, w, h, context.resources.displayMetrics.density)
    }
}

/** "170 dp" or "47.2 %". */
fun sizeLabel(stored: Int, unit: SizeUnit): String =
    if (unit == SizeUnit.DP) "$stored dp" else "%.1f %%".format(stored / 10f)

/**
 * A slider for a length. In dp mode it moves in dp over [dpRange]. In percent mode the same range is
 * expressed as a share of a nominal screen ([referenceDp] wide, or tall for a length along the edge)
 * and the value is stored in tenths of a percent.
 */
@Composable
fun SizeSlider(
    title: String,
    value: Int,
    unit: SizeUnit,
    dpRange: IntRange,
    onChange: (Int) -> Unit,
    referenceDp: Float = SizeConversion.NOMINAL_SHORT_DP,
    hint: String? = null,
) {
    if (unit == SizeUnit.DP) {
        LabeledSlider(title, sizeLabel(value, unit), value.toFloat(), { onChange(it.roundToInt()) }, dpRange.first.toFloat()..dpRange.last.toFloat())
    } else {
        val lo = SizeConversion.nominalPermille(dpRange.first, referenceDp)
        val hi = SizeConversion.nominalPermille(dpRange.last, referenceDp)
        val step = if (hi - lo <= 120) 1 else 5
        LabeledSlider(
            title, sizeLabel(value, unit), value.toFloat(),
            { onChange(((it / step).roundToInt() * step).coerceIn(lo, hi)) },
            lo.toFloat()..hi.toFloat(),
        )
    }
    if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
