package com.appname.onehand.core.actions

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.ui.graphics.vector.ImageVector
import com.appname.onehand.core.model.ModuleIds

/** A module is a small floating panel opened from the pie (Now playing, Clock …). */
data class ModuleInfo(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector,
    val requirements: List<Requirement> = emptyList(),
)

object Modules {
    val all: List<ModuleInfo> = listOf(
        ModuleInfo(ModuleIds.NOW_PLAYING, R.string.m_now_playing, R.string.m_now_playing_sub, Icons.Rounded.MusicNote, listOf(Requirement.NOTIFICATION_ACCESS)),
        ModuleInfo(ModuleIds.RECENT_APPS, R.string.m_recent_apps, R.string.m_recent_apps_sub, Icons.Rounded.History, listOf(Requirement.USAGE_ACCESS)),
        ModuleInfo(ModuleIds.CLOCK, R.string.m_clock, R.string.m_clock_sub, Icons.Rounded.Schedule),
        ModuleInfo(ModuleIds.BATTERY, R.string.m_battery, R.string.m_battery_sub, Icons.Rounded.BatteryFull),
        ModuleInfo(ModuleIds.BRIGHTNESS, R.string.m_brightness, R.string.m_brightness_sub, Icons.Rounded.Brightness6, listOf(Requirement.WRITE_SETTINGS)),
        ModuleInfo(ModuleIds.NOTIFICATION_LIST, R.string.m_notifications, R.string.m_notifications_sub, Icons.Rounded.Notifications, listOf(Requirement.NOTIFICATION_ACCESS)),
        ModuleInfo(ModuleIds.CLIPBOARD, R.string.m_clipboard, R.string.m_clipboard_sub, Icons.Rounded.ContentPaste),
        ModuleInfo(ModuleIds.NOTES, R.string.m_notes, R.string.m_notes_sub, Icons.Rounded.EditNote),
        ModuleInfo(ModuleIds.TIMER, R.string.m_timer, R.string.m_timer_sub, Icons.Rounded.Timer),
        ModuleInfo(ModuleIds.CALCULATOR, R.string.m_calculator, R.string.m_calculator_sub, Icons.Rounded.Calculate),
        ModuleInfo(ModuleIds.OCR_RESULT, R.string.m_ocr, R.string.m_ocr_sub, Icons.Rounded.DocumentScanner),
        ModuleInfo(ModuleIds.SHELF, R.string.m_shelf, R.string.m_shelf_sub, Icons.Rounded.Inventory2),
        ModuleInfo(ModuleIds.VOLUMES, R.string.m_volumes, R.string.m_volumes_sub, Icons.Rounded.Equalizer),
    )

    operator fun get(id: String): ModuleInfo? = all.firstOrNull { it.id == id }
}
