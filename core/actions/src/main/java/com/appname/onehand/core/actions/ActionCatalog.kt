package com.appname.onehand.core.actions

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.SearchManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.view.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.AllInbox
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Brightness1
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhonelinkRing
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.core.content.ContextCompat
import com.appname.onehand.core.model.ActionIds
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ActionRegistry @Inject constructor() {
    val all: List<Action> = ActionCatalog.build()
    private val byId: Map<String, Action> = all.associateBy { it.id }

    operator fun get(id: String): Action? = byId[id]

    fun byCategory(category: ActionCategory): List<Action> = all.filter { it.category == category }

    /** Shown in the "Suggested" grid after the Now playing module. */
    val suggestedIds: List<String> = listOf(
        ActionIds.SCREENSHOT, ActionIds.FLASHLIGHT, ActionIds.LOCK_SCREEN, ActionIds.PLAY_PAUSE, ActionIds.DND,
    )
}

object ActionCatalog {
    private val N = ActionCategory.NAVIGATION
    private val D = ActionCategory.DEVICE
    private val T = ActionCategory.TEXT
    private val O = ActionCategory.OPEN
    private const val SDK_P = Build.VERSION_CODES.P
    private const val SDK_Q = Build.VERSION_CODES.Q
    private const val SDK_R = Build.VERSION_CODES.R
    private const val SDK_S = Build.VERSION_CODES.S

    fun build(): List<Action> = navigation() + device() + media() + text() + open()

    private fun navigation(): List<Action> = listOf(
        GlobalAction(ActionIds.BACK, R.string.a_back, R.string.a_back_sub, N, Icons.AutoMirrored.Rounded.ArrowBack, AccessibilityService.GLOBAL_ACTION_BACK),
        GlobalAction(ActionIds.HOME, R.string.a_home, R.string.a_home_sub, N, Icons.Rounded.Home, AccessibilityService.GLOBAL_ACTION_HOME),
        GlobalAction(ActionIds.RECENTS, R.string.a_recents, R.string.a_recents_sub, N, Icons.Rounded.Apps, AccessibilityService.GLOBAL_ACTION_RECENTS),
        CustomAction(ActionIds.PREVIOUS_APP, R.string.a_previous_app, R.string.a_previous_app_sub, N, Icons.Rounded.SwapHoriz, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            val host = ctx.requireHost() ?: return@CustomAction false
            // 1) Go straight to the newest app in Recents that isn't the one in front, in Recents order.
            val previous = if (ctx.recents.hasAccess()) ctx.recents.previous(host.activePackage() ?: host.foregroundPackage) else null
            if (previous != null && ctx.recents.launch(previous) { ctx.start(it) }) return@CustomAction true
            // 2) No recents source: swipe along the gesture bar, or press Recents twice on 3-button navigation.
            if (ctx.controls.secureInt("navigation_mode", 0) == 2 && host.swipeAlongBottom(true)) {
                true
            } else {
                host.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS)
                delay(110)
                host.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS)
            }
        },
        GlobalAction(ActionIds.NOTIFICATIONS, R.string.a_notifications, R.string.a_notifications_sub, N, Icons.Rounded.Notifications, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
        GlobalAction(ActionIds.QUICK_SETTINGS, R.string.a_quick_settings, R.string.a_quick_settings_sub, N, Icons.Rounded.Tune, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS),
        CustomAction(ActionIds.CLEAR_NOTIFICATIONS, R.string.a_clear_notifications, R.string.a_clear_notifications_sub, N, Icons.Rounded.ClearAll, listOf(Requirement.NOTIFICATION_ACCESS)) { ctx ->
            val ok = NowPlayingBridge.clearAllNotifications(ctx.context)
            if (!ok) ctx.toast(R.string.toast_listener_not_connected)
            ok
        },
        PanelAction(ActionIds.INTERNET_PANEL, R.string.a_internet_panel, R.string.a_internet_panel_sub, N, Icons.Rounded.Wifi, Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_WIRELESS_SETTINGS),
        PanelAction(ActionIds.NFC_PANEL, R.string.a_nfc_panel, R.string.a_nfc_panel_sub, N, Icons.Rounded.Nfc, Settings.Panel.ACTION_NFC, Settings.ACTION_NFC_SETTINGS),
        CustomAction(ActionIds.VOLUME_PANEL, R.string.a_volume_panel, R.string.a_volume_panel_sub, N, Icons.AutoMirrored.Rounded.VolumeUp) { ctx ->
            if (Build.VERSION.SDK_INT >= SDK_Q && ctx.start(Intent(Settings.Panel.ACTION_VOLUME))) true
            else { ctx.controls.adjustVolume(AudioManager.ADJUST_SAME); true }
        },
        CustomAction(ActionIds.ALL_APPS, R.string.a_all_apps, R.string.a_all_apps_sub, N, Icons.Rounded.Apps, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            val host = ctx.requireHost() ?: return@CustomAction false
            if (Build.VERSION.SDK_INT >= SDK_S && host.performGlobal(AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_ALL_APPS)) true
            else { host.showAppDrawer(); true }
        },
        ShellAction(ActionIds.MENU_KEY, R.string.a_menu_key, R.string.a_menu_key_sub, N, Icons.Rounded.Menu) { "input keyevent ${KeyEvent.KEYCODE_MENU}" },
        CustomAction(ActionIds.CLOSE_PANEL, R.string.a_close_panel, R.string.a_close_panel_sub, N, Icons.Rounded.Close, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            val host = ctx.requireHost() ?: return@CustomAction false
            if (Build.VERSION.SDK_INT >= SDK_S) host.performGlobal(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            else host.performGlobal(AccessibilityService.GLOBAL_ACTION_BACK)
        },
        ShellAction(ActionIds.FORWARD, R.string.a_forward, R.string.a_forward_sub, N, Icons.AutoMirrored.Rounded.ArrowForward) { "input keyevent ${KeyEvent.KEYCODE_FORWARD}" },
        ShellAction(ActionIds.SEARCH_KEY, R.string.a_search_key, R.string.a_search_key_sub, N, Icons.Rounded.Search) { "input keyevent ${KeyEvent.KEYCODE_SEARCH}" },
        CustomAction(ActionIds.CLOSE_APP, R.string.a_close_app, R.string.a_close_app_sub, N, Icons.Rounded.Cancel, listOf(Requirement.SHIZUKU)) { ctx ->
            val pkg = foregroundApp(ctx) ?: return@CustomAction false
            ctx.host?.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME)
            delay(250)
            ctx.recents.close(pkg)
        },
        CustomAction(ActionIds.CLEAR_RECENTS, R.string.a_clear_recents, R.string.a_clear_recents_sub, N, Icons.Rounded.ClearAll, listOf(Requirement.SHIZUKU)) { ctx ->
            val ok = ctx.shell.removeAllRecentTasks()
            ctx.toast(if (ok) R.string.toast_recents_cleared else R.string.toast_command_failed)
            ok
        },
    )

    @SuppressLint("MissingPermission")
    private fun device(): List<Action> = listOf(
        GlobalAction(ActionIds.SCREENSHOT, R.string.a_screenshot, R.string.a_screenshot_sub, D, Icons.Rounded.Screenshot, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, SDK_P),
        GlobalAction(ActionIds.LOCK_SCREEN, R.string.a_lock_screen, R.string.a_lock_screen_sub, D, Icons.Rounded.Lock, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, SDK_P),
        GlobalAction(ActionIds.POWER_MENU, R.string.a_power_menu, R.string.a_power_menu_sub, D, Icons.Rounded.PowerSettingsNew, AccessibilityService.GLOBAL_ACTION_POWER_DIALOG),
        GlobalAction(ActionIds.SPLIT_SCREEN, R.string.a_split_screen, R.string.a_split_screen_sub, D, Icons.Rounded.VerticalSplit, AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN),
        CustomAction(ActionIds.MOUSE_PAD, R.string.a_mouse_pad, R.string.a_mouse_pad_sub, D, Icons.Rounded.Mouse, listOf(Requirement.ACCESSIBILITY, Requirement.SHIZUKU)) { ctx ->
            ctx.requireHost()?.showMousePad()?.let { true } ?: false
        },
        CustomAction(ActionIds.OPEN_PIE, R.string.a_open_pie, R.string.a_open_pie_sub, D, Icons.Rounded.Keyboard, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.showPie()?.let { true } ?: false
        },
        CustomAction(ActionIds.GRID_SPACE, R.string.a_grid_space, R.string.a_grid_space_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.GRID_DIVIDER, R.string.a_grid_divider, R.string.a_grid_divider_sub, D, Icons.Rounded.HorizontalRule) { _ -> true },
        CustomAction(ActionIds.GRID_W_BRIGHTNESS, R.string.a_gw_brightness, R.string.a_gw_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.GRID_W_VOLUME, R.string.a_gw_volume, R.string.a_gw_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.GRID_W_CLOCK, R.string.a_gw_clock, R.string.a_gw_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.GRID_W_BATTERY, R.string.a_gw_battery, R.string.a_gw_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.GRID_W_MEDIA, R.string.a_gw_media, R.string.a_gw_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.GRID_W_WIFI, R.string.a_gw_wifi, R.string.a_gw_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.GRID_W_BLUETOOTH, R.string.a_gw_bluetooth, R.string.a_gw_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.GRID_W_TIMER, R.string.a_gw_timer, R.string.a_gw_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.QUICK_VOLUME, R.string.a_q_volume, R.string.a_q_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.QUICK_BRIGHTNESS, R.string.a_q_brightness, R.string.a_q_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.QUICK_SLIDERS, R.string.a_q_sliders, R.string.a_q_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.QUICK_RING_VOLUME, R.string.a_q_ring, R.string.a_q_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.QUICK_CALL_VOLUME, R.string.a_q_call, R.string.a_q_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.QUICK_COLOR_TEMP, R.string.a_q_temp, R.string.a_q_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.QUICK_FONT, R.string.a_q_font, R.string.a_q_sub, D, Icons.Rounded.CropFree) { _ -> true },
        CustomAction(ActionIds.OCR_SCREEN, R.string.a_ocr, R.string.a_ocr_sub, D, Icons.Rounded.DocumentScanner, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.startOcr()?.let { true } ?: false
        },
        CustomAction(ActionIds.SNIP, R.string.a_snip, R.string.a_snip_sub, D, Icons.Rounded.CropFree, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.startSnip()?.let { true } ?: false
        },
        CustomAction(ActionIds.PHOTO_ANNOTATE, R.string.a_photo_annotate, R.string.a_photo_annotate_sub, D, Icons.Rounded.PhotoCamera, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.takePhoto()?.let { true } ?: false
        },
        CustomAction(ActionIds.QUICK_BROWSER, R.string.a_quick_browser, R.string.a_quick_browser_sub, D, Icons.Rounded.TravelExplore, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.toggleQuickBrowser()?.let { true } ?: false
        },
        CustomAction(ActionIds.SCREEN_SEARCH, R.string.a_screen_search, R.string.a_screen_search_sub, D, Icons.Rounded.ImageSearch, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.startScreenSearch()?.let { true } ?: false
        },
        CustomAction(ActionIds.GUIDE_RECORD, R.string.a_guide_record, R.string.a_guide_record_sub, D, Icons.Rounded.FiberManualRecord, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.toggleGuideRecording()?.let { true } ?: false
        },
        CustomAction(ActionIds.SHELF_COLLECT, R.string.a_collect, R.string.a_collect_sub, D, Icons.Rounded.AllInbox, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.toggleCollect()?.let { true } ?: false
        },
        CustomAction(ActionIds.TEXT_EDITOR, R.string.a_editor, R.string.a_editor_sub, D, Icons.Rounded.EditNote, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.openTextEditor()?.let { true } ?: false
        },
        CustomAction(ActionIds.DRAWINGS, R.string.a_drawings, R.string.a_drawings_sub, D, Icons.Rounded.PhotoLibrary, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.openDrawings()?.let { true } ?: false
        },
        CustomAction(ActionIds.LONG_SHOT, R.string.a_long_shot, R.string.a_long_shot_sub, D, Icons.Rounded.CropFree, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.startLongShot()?.let { true } ?: false
        },
        CustomAction(ActionIds.SHELF_SCREENSHOT, R.string.a_shelf_shot, R.string.a_shelf_shot_sub, D, Icons.Rounded.DocumentScanner, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.shelfScreenshot()?.let { true } ?: false
        },
        CustomAction(ActionIds.NEW_NOTE, R.string.a_new_note, R.string.a_new_note_sub, D, Icons.Rounded.NoteAdd) { ctx ->
            ctx.requireHost()?.newNote(false)?.let { true } ?: false
        },
        CustomAction(ActionIds.NEW_NOTE_PASTE, R.string.a_new_note_paste, R.string.a_new_note_paste_sub, D, Icons.Rounded.NoteAdd) { ctx ->
            ctx.requireHost()?.newNote(true)?.let { true } ?: false
        },
        CustomAction(ActionIds.PASTE_LAST, R.string.a_paste_last, R.string.a_paste_last_sub, D, Icons.Rounded.ContentPaste, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.pasteClipboard() ?: false
        },
        // The executor handles this one itself: it runs whatever action ran before it.
        CustomAction(ActionIds.REPEAT_LAST, R.string.a_repeat_last, R.string.a_repeat_last_sub, D, Icons.Rounded.RestartAlt, emptyList()) { false },
        CustomAction(ActionIds.KEYBOARD, R.string.a_keyboard, R.string.a_keyboard_sub, D, Icons.Rounded.Keyboard, listOf(Requirement.ACCESSIBILITY, Requirement.SHIZUKU)) { ctx ->
            ctx.requireHost()?.showKeyboard()?.let { true } ?: false
        },
        CustomAction(ActionIds.FLASHLIGHT, R.string.a_flashlight, R.string.a_flashlight_sub, D, Icons.Rounded.FlashlightOn) { ctx ->
            val ok = ctx.controls.toggleTorch()
            if (!ok) ctx.toast(R.string.toast_no_flashlight)
            ok
        },
        CustomAction(ActionIds.AUTO_ROTATE, R.string.a_auto_rotate, R.string.a_auto_rotate_sub, D, Icons.Rounded.ScreenRotation, listOf(Requirement.WRITE_SETTINGS)) { ctx ->
            val on = ctx.controls.systemInt(Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            val ok = ctx.controls.putSystemInt(Settings.System.ACCELEROMETER_ROTATION, if (on) 0 else 1)
            if (ok) ctx.toast(if (on) R.string.toast_turned_off else R.string.toast_turned_on, ctx.context.getString(R.string.a_auto_rotate))
            ok
        },
        CustomAction(ActionIds.ROTATE_LEFT, R.string.a_rotate_left, R.string.a_rotate_left_sub, D, Icons.Rounded.RotateLeft, listOf(Requirement.WRITE_SETTINGS)) { ctx ->
            rotate(ctx, Surface.ROTATION_90)
        },
        CustomAction(ActionIds.ROTATE_RIGHT, R.string.a_rotate_right, R.string.a_rotate_right_sub, D, Icons.Rounded.RotateRight, listOf(Requirement.WRITE_SETTINGS)) { ctx ->
            rotate(ctx, Surface.ROTATION_270)
        },
        CustomAction(ActionIds.ADAPTIVE_BRIGHTNESS, R.string.a_adaptive_brightness, R.string.a_adaptive_brightness_sub, D, Icons.Rounded.BrightnessAuto, listOf(Requirement.WRITE_SETTINGS)) { ctx ->
            val auto = ctx.controls.systemInt(Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            val ok = ctx.controls.putSystemInt(
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (auto) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
            )
            if (ok) ctx.toast(if (auto) R.string.toast_turned_off else R.string.toast_turned_on, ctx.context.getString(R.string.a_adaptive_brightness))
            ok
        },
        CustomAction(ActionIds.SCREEN_TIMEOUT, R.string.a_screen_timeout, R.string.a_screen_timeout_sub, D, Icons.Rounded.Timer, listOf(Requirement.WRITE_SETTINGS)) { ctx ->
            val steps = listOf(15_000, 30_000, 60_000, 120_000, 300_000, 600_000)
            val current = ctx.controls.systemInt(Settings.System.SCREEN_OFF_TIMEOUT, 30_000)
            val next = steps.firstOrNull { it > current } ?: steps.first()
            val ok = ctx.controls.putSystemInt(Settings.System.SCREEN_OFF_TIMEOUT, next)
            if (ok) {
                val label = if (next < 60_000) ctx.context.getString(R.string.seconds_short, next / 1000)
                else ctx.context.getString(R.string.minutes_short, next / 60_000)
                ctx.toast(R.string.toast_timeout, label)
            }
            ok
        },
        CustomAction(ActionIds.DND, R.string.a_dnd, R.string.a_dnd_sub, D, Icons.Rounded.DoNotDisturbOn, listOf(Requirement.DND_ACCESS)) { ctx ->
            val nm = ctx.context.getSystemService(NotificationManager::class.java) ?: return@CustomAction false
            val on = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
            nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            ctx.toast(if (on) R.string.toast_turned_off else R.string.toast_turned_on, ctx.context.getString(R.string.a_dnd))
            true
        },
        CustomAction(ActionIds.SOUND_MODE, R.string.a_sound_mode, R.string.a_sound_mode_sub, D, Icons.Rounded.PhonelinkRing, listOf(Requirement.DND_ACCESS)) { ctx ->
            val audio = ctx.controls.audioManager
            val next = when (audio.ringerMode) {
                AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                else -> AudioManager.RINGER_MODE_NORMAL
            }
            runCatching { audio.ringerMode = next }
            ctx.toast(
                when (next) {
                    AudioManager.RINGER_MODE_NORMAL -> R.string.toast_ring
                    AudioManager.RINGER_MODE_VIBRATE -> R.string.toast_vibrate
                    else -> R.string.toast_silent
                },
            )
            true
        },
        CustomAction(ActionIds.VOLUME_UP, R.string.a_volume_up, R.string.a_volume_up_sub, D, Icons.AutoMirrored.Rounded.VolumeUp) { ctx -> ctx.controls.adjustVolume(AudioManager.ADJUST_RAISE); true },
        CustomAction(ActionIds.VOLUME_DOWN, R.string.a_volume_down, R.string.a_volume_down_sub, D, Icons.AutoMirrored.Rounded.VolumeDown) { ctx -> ctx.controls.adjustVolume(AudioManager.ADJUST_LOWER); true },
        CustomAction(ActionIds.MUTE, R.string.a_mute, R.string.a_mute_sub, D, Icons.AutoMirrored.Rounded.VolumeOff) { ctx -> ctx.controls.adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE); true },
        CustomAction(ActionIds.SHOW_VOLUME, R.string.a_show_volume, R.string.a_show_volume_sub, D, Icons.AutoMirrored.Rounded.VolumeUp) { ctx -> ctx.controls.adjustVolume(AudioManager.ADJUST_SAME); true },
        SecureToggleAction(ActionIds.NIGHT_LIGHT, R.string.a_night_light, R.string.a_night_light_sub, Icons.Rounded.NightsStay, "night_display_activated"),
        ShellToggleAction(
            ActionIds.EXTRA_DIM, R.string.a_extra_dim, R.string.a_extra_dim_sub, Icons.Rounded.Brightness1,
            isOn = { it.controls.secureInt("reduce_bright_colors_activated", 0) == 1 },
            onCommand = "settings put secure reduce_bright_colors_activated 1",
            offCommand = "settings put secure reduce_bright_colors_activated 0",
        ),
        SecureToggleAction(ActionIds.COLOR_INVERSION, R.string.a_color_inversion, R.string.a_color_inversion_sub, Icons.Rounded.InvertColors, "accessibility_display_inversion_enabled"),
        SecureToggleAction(
            ActionIds.GRAYSCALE, R.string.a_grayscale, R.string.a_grayscale_sub, Icons.Rounded.FilterBAndW,
            "accessibility_display_daltonizer_enabled",
        ) { ctx, on -> if (on) ctx.controls.putSecureInt("accessibility_display_daltonizer", 0) },
        CustomAction(ActionIds.ANSWER_CALL, R.string.a_answer_call, R.string.a_answer_call_sub, D, Icons.Rounded.Call) { ctx ->
            answerOrHangUp(ctx)
            true
        },
        GlobalAction(ActionIds.A11Y_SHORTCUT, R.string.a_a11y_shortcut, R.string.a_a11y_shortcut_sub, D, Icons.Rounded.AccessibilityNew, AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_SHORTCUT, SDK_S),
        GlobalAction(ActionIds.A11Y_BUTTON, R.string.a_a11y_button, R.string.a_a11y_button_sub, D, Icons.Rounded.Accessibility, AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_BUTTON, SDK_R),
        ShellToggleAction(
            ActionIds.WIFI, R.string.a_wifi, R.string.a_wifi_sub, Icons.Rounded.Wifi,
            isOn = { ctx -> ctx.context.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == true },
            onCommand = "svc wifi enable", offCommand = "svc wifi disable",
        ),
        ShellToggleAction(
            ActionIds.BLUETOOTH, R.string.a_bluetooth, R.string.a_bluetooth_sub, Icons.Rounded.Bluetooth,
            isOn = { ctx -> ctx.controls.globalInt("bluetooth_on", 0) != 0 },
            onCommand = "cmd bluetooth_manager enable || svc bluetooth enable",
            offCommand = "cmd bluetooth_manager disable || svc bluetooth disable",
        ),
        ShellToggleAction(
            ActionIds.MOBILE_DATA, R.string.a_mobile_data, R.string.a_mobile_data_sub, Icons.Rounded.NetworkCell,
            isOn = { ctx -> ctx.controls.globalInt("mobile_data", 1) == 1 },
            onCommand = "svc data enable", offCommand = "svc data disable",
        ),
        ShellToggleAction(
            ActionIds.AIRPLANE, R.string.a_airplane, R.string.a_airplane_sub, Icons.Rounded.AirplanemodeActive,
            isOn = { ctx -> ctx.controls.globalInt(Settings.Global.AIRPLANE_MODE_ON, 0) == 1 },
            onCommand = "cmd connectivity airplane-mode enable || (settings put global airplane_mode_on 1 && am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true)",
            offCommand = "cmd connectivity airplane-mode disable || (settings put global airplane_mode_on 0 && am broadcast -a android.intent.action.AIRPLANE_MODE --ez state false)",
        ),
        ShellToggleAction(
            ActionIds.DARK_THEME, R.string.a_dark_theme, R.string.a_dark_theme_sub, Icons.Rounded.DarkMode,
            isOn = { ctx -> isSystemDark(ctx.context) },
            onCommand = "cmd uimode night yes", offCommand = "cmd uimode night no",
        ),
        ShellToggleAction(
            ActionIds.BATTERY_SAVER, R.string.a_battery_saver, R.string.a_battery_saver_sub, Icons.Rounded.BatteryAlert,
            isOn = { ctx -> ctx.context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true },
            onCommand = "cmd power set-mode 1 || settings put global low_power 1",
            offCommand = "cmd power set-mode 0 || settings put global low_power 0",
        ),
        ShellToggleAction(
            ActionIds.LOCATION, R.string.a_location, R.string.a_location_sub, Icons.Rounded.LocationOn,
            isOn = { ctx -> isLocationOn(ctx.context) },
            onCommand = "cmd location set-location-enabled true || settings put secure location_mode 3",
            offCommand = "cmd location set-location-enabled false || settings put secure location_mode 0",
        ),
        CustomAction(ActionIds.FORCE_STOP, R.string.a_force_stop, R.string.a_force_stop_sub, D, Icons.Rounded.Block, listOf(Requirement.SHIZUKU)) { ctx ->
            val pkg = foregroundApp(ctx) ?: return@CustomAction false
            val ok = ctx.shell.exec("am force-stop $pkg").ok
            if (ok) ctx.toast(R.string.toast_stopped)
            ok
        },
        ShellAction(ActionIds.RESTART, R.string.a_restart, R.string.a_restart_sub, D, Icons.Rounded.RestartAlt) { "svc power reboot" },
        ShellAction(ActionIds.RESTART_RECOVERY, R.string.a_restart_recovery, R.string.a_restart_recovery_sub, D, Icons.Rounded.SettingsBackupRestore) { "svc power reboot recovery" },
        ShellAction(ActionIds.RESTART_BOOTLOADER, R.string.a_restart_bootloader, R.string.a_restart_bootloader_sub, D, Icons.Rounded.DeveloperMode) { "svc power reboot bootloader" },
    )

    private fun media(): List<Action> = listOf(
        MediaKeyAction(ActionIds.PLAY_PAUSE, R.string.a_play_pause, R.string.a_play_pause_sub, Icons.Rounded.Pause, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
        MediaKeyAction(ActionIds.PREV_TRACK, R.string.a_prev_track, R.string.a_prev_track_sub, Icons.Rounded.SkipPrevious, KeyEvent.KEYCODE_MEDIA_PREVIOUS),
        MediaKeyAction(ActionIds.NEXT_TRACK, R.string.a_next_track, R.string.a_next_track_sub, Icons.Rounded.SkipNext, KeyEvent.KEYCODE_MEDIA_NEXT),
        CustomAction(ActionIds.MEDIA_OUTPUT, R.string.a_media_output, R.string.a_media_output_sub, ActionCategory.MEDIA, Icons.Rounded.Cast) { ctx ->
            openMediaOutput(ctx)
        },
    )

    private fun text(): List<Action> = listOf(
        CustomAction(ActionIds.PAGE_UP, R.string.a_page_up, R.string.a_page_up_sub, T, Icons.Rounded.KeyboardArrowUp, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.scroll(forward = false, toEnd = false) ?: false
        },
        CustomAction(ActionIds.PAGE_DOWN, R.string.a_page_down, R.string.a_page_down_sub, T, Icons.Rounded.KeyboardArrowDown, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.scroll(forward = true, toEnd = false) ?: false
        },
        CustomAction(ActionIds.SCROLL_TOP, R.string.a_scroll_top, R.string.a_scroll_top_sub, T, Icons.Rounded.VerticalAlignTop, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.scroll(forward = false, toEnd = true) ?: false
        },
        CustomAction(ActionIds.SCROLL_BOTTOM, R.string.a_scroll_bottom, R.string.a_scroll_bottom_sub, T, Icons.Rounded.VerticalAlignBottom, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            ctx.requireHost()?.scroll(forward = true, toEnd = true) ?: false
        },
        CustomAction(ActionIds.SWITCH_KEYBOARD, R.string.a_switch_keyboard, R.string.a_switch_keyboard_sub, T, Icons.Rounded.Keyboard, listOf(Requirement.ACCESSIBILITY)) { ctx ->
            val ok = ctx.requireHost()?.switchToNextKeyboard() ?: false
            if (!ok) ctx.toast(R.string.toast_no_keyboard)
            ok
        },
    )

    private fun open(): List<Action> = listOf(
        IntentAction(ActionIds.WIFI_SETTINGS, R.string.a_wifi_settings, R.string.a_wifi_settings_sub, O, Icons.Rounded.Wifi) {
            listOf(Intent(Settings.ACTION_WIFI_SETTINGS))
        },
        IntentAction(ActionIds.BLUETOOTH_SETTINGS, R.string.a_bluetooth_settings, R.string.a_bluetooth_settings_sub, O, Icons.Rounded.Bluetooth) {
            listOf(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        },
        IntentAction(ActionIds.BATTERY_SETTINGS, R.string.a_battery_settings, R.string.a_battery_settings_sub, O, Icons.Rounded.BatteryFull) {
            listOf(Intent(Intent.ACTION_POWER_USAGE_SUMMARY), Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        },
        IntentAction(ActionIds.DATA_USAGE, R.string.a_data_usage, R.string.a_data_usage_sub, O, Icons.Rounded.DataUsage) {
            listOf(Intent("android.settings.DATA_USAGE_SETTINGS"), Intent(Settings.ACTION_WIRELESS_SETTINGS))
        },
        IntentAction(ActionIds.ASSISTANT, R.string.a_assistant, R.string.a_assistant_sub, O, Icons.Rounded.Assistant) {
            listOf(Intent(Intent.ACTION_VOICE_COMMAND), Intent(Intent.ACTION_ASSIST))
        },
        IntentAction(ActionIds.WEB_SEARCH, R.string.a_web_search, R.string.a_web_search_sub, O, Icons.Rounded.Search) {
            listOf(
                Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, ""),
                Intent("android.search.action.GLOBAL_SEARCH"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/")),
            )
        },
        IntentAction(ActionIds.APP_INFO, R.string.a_app_info, R.string.a_app_info_sub, O, Icons.Rounded.Info) { ctx ->
            val pkg = ctx.host?.foregroundPackage ?: ctx.context.packageName
            listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
        },
        IntentAction(ActionIds.TIMER, R.string.a_timer, R.string.a_timer_sub, O, Icons.Rounded.Timer) {
            listOf(Intent(AlarmClock.ACTION_SHOW_TIMERS), Intent(AlarmClock.ACTION_SET_TIMER))
        },
        IntentAction(ActionIds.ALARMS, R.string.a_alarms, R.string.a_alarms_sub, O, Icons.Rounded.Alarm) {
            listOf(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        },
        IntentAction(ActionIds.HOTSPOT_SETTINGS, R.string.a_hotspot_settings, R.string.a_hotspot_settings_sub, O, Icons.Rounded.WifiTethering) {
            listOf(
                Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
                Intent("android.settings.TETHER_SETTINGS"),
                Intent(Settings.ACTION_WIRELESS_SETTINGS),
            )
        },
        IntentAction(ActionIds.DISPLAY_SETTINGS, R.string.a_display_settings, R.string.a_display_settings_sub, O, Icons.Rounded.SettingsBrightness) {
            listOf(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        },
        IntentAction(ActionIds.SOUND_SETTINGS, R.string.a_sound_settings, R.string.a_sound_settings_sub, O, Icons.AutoMirrored.Rounded.VolumeUp) {
            listOf(Intent(Settings.ACTION_SOUND_SETTINGS))
        },
        IntentAction(ActionIds.LOCATION_SETTINGS, R.string.a_location_settings, R.string.a_location_settings_sub, O, Icons.Rounded.LocationOn) {
            listOf(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        },
        IntentAction(ActionIds.MODES_SETTINGS, R.string.a_modes_settings, R.string.a_modes_settings_sub, O, Icons.Rounded.DoNotDisturbOn) {
            listOf(Intent("android.settings.ZEN_MODE_SETTINGS"), Intent(Settings.ACTION_SOUND_SETTINGS))
        },
        IntentAction(ActionIds.DEVELOPER_OPTIONS, R.string.a_developer_options, R.string.a_developer_options_sub, O, Icons.Rounded.Code) {
            listOf(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        },
    )

    // ---- helpers ----

    private fun foregroundApp(ctx: ActionContext): String? {
        val pkg = ctx.host?.foregroundPackage
        if (pkg == null || pkg == ctx.context.packageName) {
            ctx.toast(R.string.toast_no_app)
            return null
        }
        return pkg
    }

    private fun rotate(ctx: ActionContext, rotation: Int): Boolean {
        val c = ctx.controls
        return c.putSystemInt(Settings.System.ACCELEROMETER_ROTATION, 0) &&
            c.putSystemInt(Settings.System.USER_ROTATION, rotation)
    }

    private fun isSystemDark(context: Context): Boolean {
        val ui = context.getSystemService(UiModeManager::class.java)
        if (ui != null && ui.nightMode == UiModeManager.MODE_NIGHT_YES) return true
        return (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    @Suppress("DEPRECATION")
    private fun isLocationOn(context: Context): Boolean =
        Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, 0) != Settings.Secure.LOCATION_MODE_OFF

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun answerOrHangUp(ctx: ActionContext) {
        val audio = ctx.controls.audioManager
        val telecom = ctx.context.getSystemService(TelecomManager::class.java)
        val granted = ContextCompat.checkSelfPermission(ctx.context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted && telecom != null) {
            val handled = runCatching {
                when (audio.mode) {
                    AudioManager.MODE_RINGTONE -> { telecom.acceptRingingCall(); true }
                    AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION ->
                        if (Build.VERSION.SDK_INT >= SDK_P) telecom.endCall() else false
                    else -> false
                }
            }.getOrDefault(false)
            if (handled) return
        }
        dispatchMediaKey(ctx, KeyEvent.KEYCODE_HEADSETHOOK)
    }

    private fun openMediaOutput(ctx: ActionContext): Boolean {
        if (Build.VERSION.SDK_INT >= 34) {
            val shown = runCatching {
                val cls = Class.forName("android.media.MediaRouter2")
                val router = cls.getMethod("getInstance", Context::class.java).invoke(null, ctx.context)
                cls.getMethod("showSystemOutputSwitcher").invoke(router) as Boolean
            }.getOrDefault(false)
            if (shown) return true
        }
        val pkg = ctx.host?.foregroundPackage ?: ctx.context.packageName
        return ctx.startFirst(
            Intent("com.android.settings.panel.action.MEDIA_OUTPUT")
                .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", pkg),
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
        )
    }
}
