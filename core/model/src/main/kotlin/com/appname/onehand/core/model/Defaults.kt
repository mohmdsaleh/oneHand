package com.appname.onehand.core.model

/** Ids of built-in actions. Shared by the registry, defaults and tests. */
object ActionIds {
    // Navigation
    const val BACK = "back"
    const val HOME = "home"
    const val RECENTS = "recents"
    const val PREVIOUS_APP = "previous_app"
    const val NOTIFICATIONS = "notifications"
    const val QUICK_SETTINGS = "quick_settings"
    const val CLEAR_NOTIFICATIONS = "clear_notifications"
    const val INTERNET_PANEL = "internet_panel"
    const val NFC_PANEL = "nfc_panel"
    const val VOLUME_PANEL = "volume_panel"
    const val ALL_APPS = "all_apps"
    const val MENU_KEY = "menu_key"
    const val CLOSE_PANEL = "close_panel"
    const val FORWARD = "forward"
    const val SEARCH_KEY = "search_key"
    const val CLOSE_APP = "close_app"
    const val CLEAR_RECENTS = "clear_recents"

    // Device
    const val SCREENSHOT = "screenshot"
    const val LOCK_SCREEN = "lock_screen"
    const val POWER_MENU = "power_menu"
    const val SPLIT_SCREEN = "split_screen"
    const val MOUSE_PAD = "mouse_pad"
    const val KEYBOARD = "keyboard"
    const val NEW_NOTE = "new_note"
    const val NEW_NOTE_PASTE = "new_note_paste"
    const val PASTE_LAST = "paste_last"
    const val REPEAT_LAST = "repeat_last"
    const val OPEN_PIE = "open_pie"
    /** Grid layout helpers: an empty cell and a full-width line. They do nothing when tapped. */
    const val GRID_SPACE = "grid_space"
    /** For a handle's swipe: show only a volume bar, a brightness bar, or both. */
    const val QUICK_VOLUME = "quick_volume"
    const val QUICK_BRIGHTNESS = "quick_brightness"
    const val QUICK_SLIDERS = "quick_sliders"
    const val QUICK_RING_VOLUME = "quick_ring_volume"
    const val QUICK_CALL_VOLUME = "quick_call_volume"
    const val QUICK_COLOR_TEMP = "quick_color_temp"
    const val QUICK_FONT = "quick_font"
    val QUICK_SLIDER_IDS = setOf(QUICK_VOLUME, QUICK_BRIGHTNESS, QUICK_SLIDERS, QUICK_RING_VOLUME, QUICK_CALL_VOLUME, QUICK_COLOR_TEMP, QUICK_FONT)

    /** The bars a quick-slider action shows: its top and bottom bar. */
    fun quickTargets(id: String): Pair<SliderTarget, SliderTarget> = when (id) {
        QUICK_VOLUME -> SliderTarget.MEDIA_VOLUME to SliderTarget.NONE
        QUICK_BRIGHTNESS -> SliderTarget.BRIGHTNESS to SliderTarget.NONE
        QUICK_RING_VOLUME -> SliderTarget.RING_VOLUME to SliderTarget.NONE
        QUICK_CALL_VOLUME -> SliderTarget.CALL_VOLUME to SliderTarget.NONE
        QUICK_COLOR_TEMP -> SliderTarget.COLOR_TEMP to SliderTarget.NONE
        QUICK_FONT -> SliderTarget.FONT_SCALE to SliderTarget.NONE
        else -> SliderTarget.BRIGHTNESS to SliderTarget.MEDIA_VOLUME
    }
    const val GRID_DIVIDER = "grid_divider"
    /** Live widgets that sit in a grid: they take a whole row. */
    const val GRID_W_BRIGHTNESS = "grid_w_brightness"
    const val GRID_W_VOLUME = "grid_w_volume"
    const val GRID_W_CLOCK = "grid_w_clock"
    const val GRID_W_BATTERY = "grid_w_battery"
    const val GRID_W_MEDIA = "grid_w_media"
    const val GRID_W_WIFI = "grid_w_wifi"
    const val GRID_W_BLUETOOTH = "grid_w_bluetooth"
    const val GRID_W_TIMER = "grid_w_timer"
    const val OCR_SCREEN = "ocr_screen"
    const val SHELF_SCREENSHOT = "shelf_screenshot"
    const val SNIP = "smart_screenshot"
    const val LONG_SHOT = "long_screenshot"
    const val DRAWINGS = "my_drawings"
    const val SHELF_COLLECT = "shelf_collect"
    const val GUIDE_RECORD = "guide_record"
    const val SCREEN_SEARCH = "screen_search"
    const val QUICK_BROWSER = "quick_browser"
    const val TEXT_EDITOR = "text_editor"
    const val PHOTO_ANNOTATE = "photo_annotate"
    const val FLASHLIGHT = "flashlight"
    const val AUTO_ROTATE = "auto_rotate"
    const val ROTATE_LEFT = "rotate_left"
    const val ROTATE_RIGHT = "rotate_right"
    const val ADAPTIVE_BRIGHTNESS = "adaptive_brightness"
    const val SCREEN_TIMEOUT = "screen_timeout"
    const val DND = "dnd"
    const val SOUND_MODE = "sound_mode"
    const val VOLUME_UP = "volume_up"
    const val VOLUME_DOWN = "volume_down"
    const val MUTE = "mute"
    const val SHOW_VOLUME = "show_volume"
    const val NIGHT_LIGHT = "night_light"
    const val EXTRA_DIM = "extra_dim"
    const val COLOR_INVERSION = "color_inversion"
    const val GRAYSCALE = "grayscale"
    const val ANSWER_CALL = "answer_call"
    const val A11Y_SHORTCUT = "a11y_shortcut"
    const val A11Y_BUTTON = "a11y_button"
    const val WIFI = "wifi"
    const val BLUETOOTH = "bluetooth"
    const val MOBILE_DATA = "mobile_data"
    const val AIRPLANE = "airplane"
    const val DARK_THEME = "dark_theme"
    const val BATTERY_SAVER = "battery_saver"
    const val LOCATION = "location"
    const val FORCE_STOP = "force_stop"
    const val RESTART = "restart"
    const val RESTART_RECOVERY = "restart_recovery"
    const val RESTART_BOOTLOADER = "restart_bootloader"

    // Media
    const val PLAY_PAUSE = "play_pause"
    const val PREV_TRACK = "prev_track"
    const val NEXT_TRACK = "next_track"
    const val MEDIA_OUTPUT = "media_output"

    // Text
    const val PAGE_UP = "page_up"
    const val PAGE_DOWN = "page_down"
    const val SCROLL_TOP = "scroll_top"
    const val SCROLL_BOTTOM = "scroll_bottom"
    const val SWITCH_KEYBOARD = "switch_keyboard"

    // Open
    const val WIFI_SETTINGS = "wifi_settings"
    const val BLUETOOTH_SETTINGS = "bluetooth_settings"
    const val BATTERY_SETTINGS = "battery_settings"
    const val DATA_USAGE = "data_usage"
    const val ASSISTANT = "assistant"
    const val WEB_SEARCH = "web_search"
    const val APP_INFO = "app_info"
    const val TIMER = "timer"
    const val ALARMS = "alarms"
    const val HOTSPOT_SETTINGS = "hotspot_settings"
    const val DISPLAY_SETTINGS = "display_settings"
    const val SOUND_SETTINGS = "sound_settings"
    const val LOCATION_SETTINGS = "location_settings"
    const val MODES_SETTINGS = "modes_settings"
    const val DEVELOPER_OPTIONS = "developer_options"
}

object ModuleIds {
    const val NOW_PLAYING = "now_playing"
    const val CLOCK = "clock"
    const val BATTERY = "battery"
    const val BRIGHTNESS = "brightness"
    const val VOLUMES = "volumes"
    const val RECENT_APPS = "recent_apps"
    const val CLIPBOARD = "clipboard"
    const val NOTIFICATION_LIST = "notification_list"
    const val NOTES = "notes"
    const val TIMER = "timer_module"
    const val CALCULATOR = "calculator"
    const val OCR_RESULT = "ocr_result"
    const val SHELF = "shelf"
}

object Defaults {
    val slices: List<SliceConfig> = listOf(
        SliceConfig("s_qs", ActionRef.action(ActionIds.QUICK_SETTINGS)),
        SliceConfig("s_notif", ActionRef.action(ActionIds.NOTIFICATIONS)),
        SliceConfig("s_back", ActionRef.action(ActionIds.BACK)),
        SliceConfig("s_home", ActionRef.action(ActionIds.HOME)),
        SliceConfig("s_recents", ActionRef.action(ActionIds.RECENTS)),
        SliceConfig("s_apps", ActionRef.action(ActionIds.ALL_APPS)),
        SliceConfig("s_search", ActionRef.action(ActionIds.WEB_SEARCH)),
    )

    val ringButtons: List<ActionRef> = listOf(
        ActionRef.action(ActionIds.SCREENSHOT),
        ActionRef.action(ActionIds.FLASHLIGHT),
        ActionRef.action(ActionIds.DND),
        ActionRef.action(ActionIds.LOCK_SCREEN),
        ActionRef.action(ActionIds.AUTO_ROTATE),
        ActionRef.action(ActionIds.POWER_MENU),
    )

    val rings: List<RingConfig> = listOf(
        RingConfig(
            id = "ring_toggles",
            name = "Toggles",
            items = listOf(
                ActionRef.action(ActionIds.INTERNET_PANEL),
                ActionRef.action(ActionIds.FLASHLIGHT),
                ActionRef.action(ActionIds.AUTO_ROTATE),
                ActionRef.action(ActionIds.DND),
                ActionRef.action(ActionIds.SOUND_MODE),
            ),
        ),
        RingConfig(
            id = "ring_media",
            name = "Media",
            items = listOf(
                ActionRef.action(ActionIds.PREV_TRACK),
                ActionRef.action(ActionIds.PLAY_PAUSE),
                ActionRef.action(ActionIds.NEXT_TRACK),
                ActionRef.action(ActionIds.MEDIA_OUTPUT),
            ),
        ),
    )
}
