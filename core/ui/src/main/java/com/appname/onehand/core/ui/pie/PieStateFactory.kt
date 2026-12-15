package com.appname.onehand.core.ui.pie

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector
import com.appname.onehand.core.actions.NowPlayingState
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.CenterContent
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.ListGeometry
import com.appname.onehand.core.model.PieGeometry
import com.appname.onehand.core.model.PieLayout
import com.appname.onehand.core.model.SliderTarget
import com.appname.onehand.core.ui.R
import java.util.Date
import java.util.Locale

/** Shared sizing rules so the overlay and every preview draw the same pie. */
object PieDimensions {
    const val RING_GAP_DP = 12f
    const val MIN_EDGE_DISTANCE_DP = 24f
    const val RING_WIDTH_DP = 52f

    fun ringWidthDp(style: PieStyle): Float = RING_WIDTH_DP * (style.pieSizeDp / 170f).coerceIn(0.75f, 1.3f)

    /** True when some slice opens a ring as an extension, which needs the outer band. */
    fun hasExtensions(settings: AppSettings): Boolean = settings.slices.any { s ->
        s.tap.kind == com.appname.onehand.core.model.ActionKind.RING && settings.ring(s.tap.id)?.fans == true
    }

    /** True when an outer-ring button opens a ring as a second band outside the outer ring. */
    fun hasRingButtonExtensions(settings: AppSettings): Boolean = settings.outerRingEnabled && settings.ringButtons.any { b ->
        b.kind == com.appname.onehand.core.model.ActionKind.RING && settings.ring(b.id)?.fans == true
    }

    private fun extendsWithRings(settings: AppSettings, ref: com.appname.onehand.core.model.ActionRef): Boolean {
        if (ref.kind != com.appname.onehand.core.model.ActionKind.RING) return false
        val ring = settings.ring(ref.id)?.takeIf { it.fans } ?: return false
        return ring.items.any { it.kind == com.appname.onehand.core.model.ActionKind.RING && settings.ring(it.id)?.fans == true }
    }

    /** A tile of a slice's extension opens a ring of its own: that needs a second band. */
    fun hasSliceSubExtensions(settings: AppSettings): Boolean = settings.slices.any { extendsWithRings(settings, it.tap) }

    /** A tile of an outer-ring button's extension opens a ring of its own: that needs a third band. */
    fun hasRingSubExtensions(settings: AppSettings): Boolean = settings.outerRingEnabled && settings.ringButtons.any { extendsWithRings(settings, it) }

    fun extentDp(settings: AppSettings, style: PieStyle, ring: Boolean = settings.outerRingEnabled): Float =
        style.pieSizeDp + if (ring) RING_GAP_DP + ringWidthDp(style) else 0f

    /** Geometry for the real overlay: anchored at the touch, clamped on screen. */
    fun anchored(
        settings: AppSettings, style: PieStyle, side: Edge, touchY: Float,
        screenW: Float, screenH: Float, density: Float, verticalMargin: Float,
    ): PieLayout {
        if (style.listMode) {
            val y = when (style.listAnchor) { 1 -> screenH / 2f; 2 -> 0f; 3 -> screenH; else -> touchY }
            return ListGeometry.anchored(
                side = side, touchY = y, screenWidth = screenW, screenHeight = screenH,
                width = style.listWidthDp * density, rowHeight = style.listHeightDp * density,
                gap = (if (style.listRowGapDp >= 0f) style.listRowGapDp.coerceAtLeast(2f) else style.gapDp.coerceAtLeast(3f)) * density, edgeDistance = style.listEdgeDistanceDp.coerceAtLeast(MIN_EDGE_DISTANCE_DP) * density,
                sliceCount = settings.slices.size,
                buttonCount = if (style.listShowButtons) settings.ringButtons.size else 0,
                showTopSlider = style.listShowSliders && settings.topSlider != SliderTarget.NONE,
                showBottomSlider = style.listShowSliders && settings.bottomSlider != SliderTarget.NONE,
                sliderButtons = settings.sliderButtons,
                buttonColumns = style.listButtonColumns, sliderHeightPercent = style.listSliderHeightPercent,
                stickyPercent = style.listStickyPercent, deadZone = style.listDeadZoneDp * density,
                verticalMargin = verticalMargin,
                subColumn = hasSliceSubExtensions(settings) || hasRingSubExtensions(settings),
            )
        }
        return PieGeometry.anchored(
            side = side, touchY = touchY, screenWidth = screenW, screenHeight = screenH,
            radius = style.pieSizeDp * density,
            holeFraction = style.holeFraction,
            sliceCount = settings.slices.size,
            fillEdge = settings.fillEdge,
            ringEnabled = settings.outerRingEnabled,
            ringGap = RING_GAP_DP * density,
            ringWidth = ringWidthDp(style) * density,
            ringButtonCount = settings.ringButtons.size,
            slidersEnabled = settings.slidersEnabled,
            flick = settings.flickToSelect,
            verticalMargin = verticalMargin,
            extReserve = hasExtensions(settings),
            ext2Reserve = hasRingButtonExtensions(settings) || hasSliceSubExtensions(settings),
            ext3Reserve = hasRingSubExtensions(settings),
            sliderLayout = settings.sliderLayout,
            sliderLengthPercent = settings.sliderLengthPercent,
            sliderButtons = settings.sliderButtons,
            topSliderOn = settings.topSlider != SliderTarget.NONE,
            bottomSliderOn = settings.bottomSlider != SliderTarget.NONE,
            sliderStyle = settings.sliderStyle,
            sliderLinePercent = settings.sliderLineLengthPercent,
            sliderEdgeGap = if (settings.sliderEdgeGapDp >= 0) settings.sliderEdgeGapDp * density else -1f,
            sliderThicknessPercent = settings.sliderThicknessPercent,
        )
    }

    /** True when the sliders are on screen: the list has its own switch, the pie follows its settings. */
    fun slidersVisible(settings: AppSettings, style: PieStyle): Boolean =
        if (style.listMode) style.listShowSliders else settings.slidersShown

    /** True when the ring buttons are on screen (the list shows them as a row of round buttons). */
    fun ringButtonsVisible(settings: AppSettings, style: PieStyle): Boolean =
        if (style.listMode) style.listShowButtons else settings.outerRingEnabled

    /** Geometry scaled to fit a preview box of [w]x[h] px, anchored to the right edge. */
    fun preview(
        settings: AppSettings, style: PieStyle, w: Float, h: Float, density: Float,
        ring: Boolean = settings.outerRingEnabled, side: Edge = Edge.RIGHT, sliceCount: Int = settings.slices.size,
    ): PieLayout {
        if (style.listMode) return previewList(settings, style, w, h, density, side, sliceCount)
        fun build(px: Float) = PieGeometry(
            side = side,
            centerX = if (side == Edge.RIGHT) w else 0f,
            centerY = h / 2f,
            radius = style.pieSizeDp * px,
            holeFraction = style.holeFraction,
            sliceCount = sliceCount,
            fillEdge = settings.fillEdge,
            ringEnabled = ring,
            ringGap = RING_GAP_DP * px,
            ringWidth = ringWidthDp(style) * px,
            ringButtonCount = settings.ringButtons.size,
            slidersEnabled = settings.slidersEnabled,
            flick = settings.flickToSelect,
            sliderLayout = settings.sliderLayout,
            sliderLengthPercent = settings.sliderLengthPercent,
            sliderButtons = settings.sliderButtons,
            topSliderOn = settings.topSlider != SliderTarget.NONE,
            bottomSliderOn = settings.bottomSlider != SliderTarget.NONE,
            sliderStyle = settings.sliderStyle,
            sliderLinePercent = settings.sliderLineLengthPercent,
            sliderEdgeGap = if (settings.sliderEdgeGapDp >= 0) settings.sliderEdgeGapDp * density else -1f,
            sliderThicknessPercent = settings.sliderThicknessPercent,
        )
        // Fit the pie and its straight sliders in the box, then center the whole group in it.
        val probe = build(density)
        val needH = maxOf(probe.extentAbove, probe.extentBelow, 1f)
        val needW = maxOf(probe.extentInward, 1f)
        val available = (h / 2f - 10f * density).coerceAtLeast(10f)
        val availableW = (w - 24f * density).coerceAtLeast(10f)
        val scale = minOf(1f, available / needH, availableW / needW)
        val g = build(density * scale)
        return g.copy(centerY = h / 2f + (g.extentAbove - g.extentBelow) / 2f)
    }

    private fun previewList(
        settings: AppSettings, style: PieStyle, w: Float, h: Float, density: Float, side: Edge, sliceCount: Int,
    ): ListGeometry {
        fun build(scale: Float) = ListGeometry.anchored(
            side = side, touchY = h / 2f, screenWidth = w, screenHeight = h,
            width = style.listWidthDp * density * scale, rowHeight = style.listHeightDp * density * scale,
            gap = (if (style.listRowGapDp >= 0f) style.listRowGapDp.coerceAtLeast(2f) else style.gapDp.coerceAtLeast(3f)) * density * scale, edgeDistance = style.listEdgeDistanceDp.coerceAtLeast(MIN_EDGE_DISTANCE_DP) * density * scale,
            sliceCount = sliceCount, buttonCount = if (style.listShowButtons) settings.ringButtons.size else 0,
            showTopSlider = style.listShowSliders && settings.topSlider != SliderTarget.NONE,
                showBottomSlider = style.listShowSliders && settings.bottomSlider != SliderTarget.NONE,
                sliderButtons = settings.sliderButtons,
            buttonColumns = style.listButtonColumns, sliderHeightPercent = style.listSliderHeightPercent,
        )
        val full = build(1f)
        val fitH = (h - 16f * density) / full.totalHeight
        val fitW = (w - 16f * density) / (full.width + full.edgeDistance)
        return build(minOf(1f, fitH, fitW).coerceAtLeast(0.2f))
    }

}

object SliderVisuals {
    fun icon(target: SliderTarget): ImageVector = when (target) {
        SliderTarget.BRIGHTNESS -> Icons.Rounded.WbSunny
        SliderTarget.MEDIA_VOLUME -> Icons.AutoMirrored.Rounded.VolumeUp
        SliderTarget.RING_VOLUME -> Icons.Rounded.NotificationsActive
        SliderTarget.ALARM_VOLUME -> Icons.Rounded.Alarm
        SliderTarget.NOTIFICATION_VOLUME -> Icons.Rounded.Notifications
        SliderTarget.CALL_VOLUME -> Icons.Rounded.Call
        SliderTarget.COLOR_TEMP -> Icons.Rounded.Thermostat
        SliderTarget.FONT_SCALE -> Icons.Rounded.TextFields
        SliderTarget.NONE -> Icons.Rounded.VisibilityOff
    }

    fun labelRes(target: SliderTarget): Int = when (target) {
        SliderTarget.BRIGHTNESS -> R.string.slider_brightness
        SliderTarget.MEDIA_VOLUME -> R.string.slider_media
        SliderTarget.RING_VOLUME -> R.string.slider_ring
        SliderTarget.ALARM_VOLUME -> R.string.slider_alarm
        SliderTarget.NOTIFICATION_VOLUME -> R.string.slider_notification
        SliderTarget.CALL_VOLUME -> R.string.slider_call
        SliderTarget.COLOR_TEMP -> R.string.slider_color_temp
        SliderTarget.FONT_SCALE -> R.string.slider_font
        SliderTarget.NONE -> R.string.slider_none
    }
}

/** Text shown in the hole of the pie. */
object CenterText {
    fun compute(context: Context, settings: AppSettings, nowPlaying: NowPlayingState, now: Long = System.currentTimeMillis()): Pair<String?, String?> =
        when (settings.centerContent) {
            CenterContent.NOTHING -> null to null
            CenterContent.CLOCK -> {
                val date = Date(now)
                val pattern = if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm"
                val time = java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(date)
                val day = java.text.SimpleDateFormat("d EEE", Locale.getDefault()).format(date)
                time to day
            }

            CenterContent.BATTERY -> {
                val intent: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                "$pct%" to context.getString(if (charging) R.string.center_charging else R.string.center_battery)
            }

            CenterContent.NOW_PLAYING ->
                if (nowPlaying.active) nowPlaying.title.ifBlank { "♪" } to nowPlaying.artist.ifBlank { null }
                else "♪" to context.getString(R.string.center_nothing_playing)

            CenterContent.CUSTOM_TEXT -> settings.centerCustomText.ifBlank { null } to null
        }
}
