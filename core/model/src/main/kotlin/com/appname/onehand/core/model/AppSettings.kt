package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

@Serializable
data class HandleSideConfig(
    val lengthDp: Int = 120,
    val thicknessDp: Int = 6,
    /** Vertical position of the handle center, percent of screen height. */
    val positionPercent: Int = 55,
)

/** The single persisted settings object (one JSON document in DataStore). */
@Serializable
data class AppSettings(
    val schemaVersion: Int = 1,
    val paused: Boolean = false,
    val onboardingDone: Boolean = false,

    /**
     * The handles. Each has its own look and its own pie ([HandleConfig.profile]). This list is the
     * truth; the pie fields below are only the *view* of one handle (see [view]) that the editing screens
     * read and write, and they are also what an old settings file stored before handles existed.
     */
    val handles: List<HandleConfig> = emptyList(),
    /** The handle the Slices, Rings, Look and Handle screens are editing. */
    val selectedHandleId: String? = null,
    /** Pies the user saved by name; the built-in ones are in [BuiltinPresets]. */
    val presets: List<Preset> = emptyList(),

    // Pie of the handle in view: slices & rings
    val slices: List<SliceConfig> = Defaults.slices,
    val rings: List<RingConfig> = Defaults.rings,
    val outerRingEnabled: Boolean = true,
    val ringStyle: RingStyle = RingStyle.FILLED,
    val ringButtons: List<ActionRef> = Defaults.ringButtons,
    val slidersEnabled: Boolean = true,
    val sliderLayout: SliderLayout = SliderLayout.SPLIT,
    /** Length of each arc slider as a percent of the ring. */
    val sliderLengthPercent: Int = 20,
    /** Show a + and a - button at the ends of every slider. */
    val sliderButtons: Boolean = false,
    /** How much one press of + or - changes the value, in percent. */
    val sliderStepPercent: Int = 10,
    /** Arcs on the ring, or straight vertical or horizontal bars beside the pie. */
    val sliderStyle: SliderStyle = SliderStyle.ARC,
    /** Length of a straight slider as a percent of the pie's radius. */
    val sliderLineLengthPercent: Int = 100,
    val sliderEdgeGapDp: Int = -1,
    val sliderRelative: Boolean = false,
    /** Thickness of the sliders, percent of the normal thickness. */
    val sliderThicknessPercent: Int = 100,
    val topSlider: SliderTarget = SliderTarget.BRIGHTNESS,
    val bottomSlider: SliderTarget = SliderTarget.MEDIA_VOLUME,

    /**
     * Unit of every length in these settings (pie size, handle length and thickness, the shape,
     * icon and list sizes of the themes). DP: the number is dp. PERCENT: the number is tenths of a
     * percent of the screen, so sizes follow the screen, which suits foldable phones.
     */
    val sizeUnit: SizeUnit = SizeUnit.DP,

    // Look
    val pieTheme: PieThemeId = PieThemeId.EXPRESSIVE,
    val themeCustomizations: Map<PieThemeId, ThemeCustomization> = emptyMap(),
    /** Radius of the pie, in [sizeUnit]. */
    val pieSizeDp: Int = 170,
    val fillEdge: Boolean = false,
    val centerContent: CenterContent = CenterContent.CLOCK,
    val centerCustomText: String = "",
    val soundMode: SoundMode = SoundMode.OFF,
    val soundVolume: Int = 60,
    val customSoundUri: String? = null,

    // Handles as stored before there were several of them; only read when migrating (see [normalized]).
    val leftEdge: Boolean = true,
    val rightEdge: Boolean = true,
    val handleSameBothSides: Boolean = true,
    val leftHandle: HandleSideConfig = HandleSideConfig(),
    val rightHandle: HandleSideConfig = HandleSideConfig(),
    val handleShape: HandleShape = HandleShape.PILL,
    val handleColorMode: HandleColorMode = HandleColorMode.THEME,
    val handleCustomColor: Long = 0xFFA8D1FF,
    val handleOpacity: Int = 60,
    val stayAboveKeyboard: Boolean = true,

    // Where it works
    val pauseInGames: Boolean = true,
    val pauseInFullscreen: Boolean = true,
    val pauseOnLockScreen: Boolean = true,
    val pauseInLandscape: Boolean = false,
    val pauseInExcludedApps: Boolean = true,
    val excludedApps: Set<String> = emptySet(),

    // App theme
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Spacing of the app: automatic (compact on tablets), comfortable or compact. */
    val uiDensity: UiDensity = UiDensity.AUTO,
    /** Text size of the whole app, in percent. */
    val uiTextScalePercent: Int = 100,
    /** With [ThemeMode.SCHEDULE]: dark from this minute of the day... */
    val darkFromMinutes: Int = 20 * 60,
    /** ...until this one. */
    val darkToMinutes: Int = 7 * 60,
    val dynamicColor: Boolean = false,
    val appPalette: AppPalette = AppPalette.OCEAN,
    val customPaletteColor: Long = 0xFF7FB2FF,

    // Feel
    val haptics: Boolean = true,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
    val flickToSelect: Boolean = false,
    val holdDelayMs: Int = 500,
    /** The pie stays open after an action fires; tap outside to close it. */
    val stickyMode: Boolean = false,
    /** With [stickyMode]: close the pie once the final action ran. Off keeps it open. */
    val closePieAfterAction: Boolean = false,

    // Mouse pad
    /** Pointer speed, percent. */
    val mouseSpeedPercent: Int = 100,
    val mouseScrollPercent: Int = 100,
    /** Content follows the fingers, like on a phone. Off is the classic touchpad direction. */
    val mouseNaturalScroll: Boolean = true,
    /** Size of the touchpad window and of the pointer, in [sizeUnit]. */
    val mousePadWidthDp: Int = 300,
    val mousePadHeightDp: Int = 190,
    val mouseCursorSizeDp: Int = 24,
    /** Size of the floating keyboard, percent. */
    val keyboardScalePercent: Int = 100,
    val keyboardLayout: KbLayoutId = KbLayoutId.EN,
    /** Width of the floating keyboard as a percent of the screen; 0 picks a width that suits the screen. */
    val keyboardWidthPercent: Int = 0,
    val keyboardKeyHeightDp: Int = 38,
    val keyboardMode: KbMode = KbMode.AUTO,
    val keyboardOpacityPercent: Int = 100,
    val keyboardCornerDp: Int = 18,
    val keyboardHaptics: Boolean = true,
    /** Delay before a held key repeats. */
    val keyboardRepeatDelayMs: Int = 420,
    val keyboardShowFnRow: Boolean = false,
    val keyboardShowNavRow: Boolean = false,
    /** Your own symbols, shown as one extra row of keys above the keyboard (for example the ones programmers need). */
    val keyboardExtraKeys: String = "",
    /** The keys of the row the person arranged, separated by spaces; see [CustomRow]. */
    val keyboardCustomRow: String = "",
    /** Caps Lock acts as Ctrl and the left Ctrl key as Caps Lock. */
    val keyboardSwapCapsCtrl: Boolean = false,
    /** How much the pointer speeds up when the finger moves fast, percent. */
    val mouseAccelerationPercent: Int = 60,
    val mousePadOpacityPercent: Int = 100,
    val mouseTapToClick: Boolean = true,
    val mouseHaptics: Boolean = true,
    /** The Back / Forward buttons and the horizontal scroll strip under the touch area. */
    val mouseShowSideRow: Boolean = true,
    /** Tap the bottom-right corner of the pad for a right click, the top-right for a middle click. */
    val mouseCornerTaps: Boolean = true,
    /** Three fingers swipe between apps (left/right), open Recents (up) or go Home (down). */
    val mouseThreeFingerSwipe: Boolean = true,
    val cursorShape: CursorShape = CursorShape.ARROW,
    val cursorTrail: Boolean = false,
    /** Mouse and keyboard settings per situation, and which app uses which. */
    val inputProfiles: List<InputProfile> = emptyList(),
    val inputProfileByApp: Map<String, String> = emptyMap(),
    /** Shortcuts on a real keyboard that run actions. */
    val keyShortcuts: List<KeyShortcut> = emptyList(),
    /** Module panels open as separate movable, resizable windows instead of one modal panel. */
    val floatingWindows: Boolean = false,
    /** Floating windows and panels are closed when the phone locks or the screen goes off, so they never sit over the lock screen. */
    val closeFloatingOnLock: Boolean = true,
    /** The smart screenshot opens with everything it recognised already outlined. */
    val snipShowElements: Boolean = false,

    /** Text snippets: typing a trigger in any field offers or inserts a ready text. */
    /** Language(s) the screen-text reader looks for. */
    val ocrLanguage: OcrLanguage = OcrLanguage.BOTH,

    /** Recent apps: how many, and how the list looks. */
    val recents: RecentsPrefs = RecentsPrefs(),
    /** Size adjustments per screen, by [DisplayKey]: the inner and outer screen of a foldable can differ. */
    val screenTweaks: Map<String, ScreenTweaks> = emptyMap(),
    /** Named setups tied to screens; where one applies it decides which handles show and the sizes. */
    val screenProfiles: List<ScreenProfile> = emptyList(),

    val snippetsEnabled: Boolean = true,
    val snippets: List<Snippet> = emptyList(),

    // Screens
    /** Where notifications, notes and other windows open: the screen last used, or always one of them. */
    val panelDisplay: PanelDisplay = PanelDisplay.ACTIVE,

    // Notifications panel
    val notificationPrefs: NotificationPrefs = NotificationPrefs(),

    // Reliability
    val watchdog: Boolean = true,
) {
    /** Mouse and keyboard settings with the profile of [pkg]'s app applied. */
    fun inputFor(pkg: String?): EffectiveInput {
        val p = pkg?.let { inputProfileByApp[it] }?.let { id -> inputProfiles.firstOrNull { it.id == id } }
        return EffectiveInput(
            p?.mouseSpeedPercent ?: mouseSpeedPercent, p?.mouseScrollPercent ?: mouseScrollPercent,
            p?.mouseNaturalScroll ?: mouseNaturalScroll, p?.keyboardScalePercent ?: keyboardScalePercent,
            p?.keyboardLayout ?: keyboardLayout,
        )
    }

    fun customization(theme: PieThemeId = pieTheme): ThemeCustomization =
        themeCustomizations[theme] ?: PieThemeDefaults.forTheme(theme, sizeUnit)

    // ------------------------------------------------------------------ handles

    /** The pie settings currently in the flat fields, as a profile. */
    fun profile(): PieProfile = PieProfile(
        slices, rings, outerRingEnabled, ringStyle, ringButtons, slidersEnabled, sliderLayout,
        sliderLengthPercent, sliderButtons, sliderStepPercent, sliderStyle, sliderLineLengthPercent, sliderThicknessPercent,
        topSlider, bottomSlider, pieTheme, themeCustomizations, pieSizeDp, fillEdge, centerContent, centerCustomText,
        stickyMode, closePieAfterAction, sliderEdgeGapDp, sliderRelative,
    )

    /** Puts [p] into the flat fields. */
    fun withProfile(p: PieProfile): AppSettings = copy(
        slices = p.slices, rings = p.rings, outerRingEnabled = p.outerRingEnabled, ringStyle = p.ringStyle,
        ringButtons = p.ringButtons, slidersEnabled = p.slidersEnabled, sliderLayout = p.sliderLayout,
        sliderLengthPercent = p.sliderLengthPercent, sliderButtons = p.sliderButtons,
        sliderStepPercent = p.sliderStepPercent, sliderStyle = p.sliderStyle,
        sliderLineLengthPercent = p.sliderLineLengthPercent, sliderThicknessPercent = p.sliderThicknessPercent,
        topSlider = p.topSlider, bottomSlider = p.bottomSlider,
        pieTheme = p.pieTheme, themeCustomizations = p.themeCustomizations, pieSizeDp = p.pieSizeDp,
        fillEdge = p.fillEdge, centerContent = p.centerContent, centerCustomText = p.centerCustomText,
        stickyMode = p.stickyMode, closePieAfterAction = p.closePieAfterAction, sliderEdgeGapDp = p.sliderEdgeGapDp, sliderRelative = p.sliderRelative,
    )

    /** The handle being edited (the first one when none is selected or the selection is gone). */
    val selectedHandle: HandleConfig?
        get() = handles.firstOrNull { it.id == selectedHandleId } ?: handles.firstOrNull()

    /** The settings seen through handle [id]: its pie profile in the flat fields. Everything else is shared. */
    fun view(id: String? = selectedHandleId): AppSettings {
        val h = handles.firstOrNull { it.id == id } ?: handles.firstOrNull() ?: return this
        return withProfile(h.profile).copy(selectedHandleId = h.id)
    }

    /** Built-in presets followed by the user's own. */
    val allPresets: List<Preset> get() = BuiltinPresets.all + presets

    fun preset(id: String?): Preset? = if (id == null) null else allPresets.firstOrNull { it.id == id }

    /** Id of the preset handle [id] uses while app [pkg] is in front, or null for the handle's own pie. */
    fun appPresetId(id: String?, pkg: String?): String? {
        if (pkg == null) return null
        val h = handles.firstOrNull { it.id == id } ?: return null
        return h.appProfiles[pkg]?.takeIf { preset(it) != null }
    }

    /** Like [view], but showing the pie of the preset tied to app [pkg] when there is one. */
    /** The pie reduced to nothing but the given sliders. Used for a handle that only shows a volume or brightness bar. */
    fun asSliderOnly(top: SliderTarget, bottom: SliderTarget, look: QuickSliderLook? = null): AppSettings {
        val base = copy(
            slices = emptyList(), ringButtons = emptyList(), outerRingEnabled = false, slidersEnabled = true,
            topSlider = top, bottomSlider = bottom,
            // A bar alone: no clock or battery beside it.
            centerContent = CenterContent.NOTHING,
            // The list look draws nothing without rows.
            pieTheme = if (pieTheme == PieThemeId.LIST) AppSettings().pieTheme else pieTheme,
        )
        // A curved bar lives on the outer ring, which is off here: show a straight one instead.
        if (look == null || !look.custom) return if (base.sliderStyle == SliderStyle.ARC) base.copy(sliderStyle = SliderStyle.VERTICAL) else base
        val l = look.sanitized()
        // One bar only: put it where the look says (top or bottom).
        val single = (top == SliderTarget.NONE) != (bottom == SliderTarget.NONE)
        val only = if (top != SliderTarget.NONE) top else bottom
        val placed = if (single) {
            if (l.atTop) base.copy(topSlider = only, bottomSlider = SliderTarget.NONE, sliderLayout = SliderLayout.BOTH_TOP)
            else base.copy(topSlider = SliderTarget.NONE, bottomSlider = only, sliderLayout = SliderLayout.BOTH_BOTTOM)
        } else base
        val tinted = if (l.color != 0L) {
            val c = placed.customization()
            placed.copy(themeCustomizations = placed.themeCustomizations + (placed.pieTheme to c.copy(colorSource = ColorSource.CUSTOM, highlightColor = l.color)))
        } else placed
        return tinted.copy(
            sliderStyle = l.style,
            // A curved bar that was asked for needs its ring.
            outerRingEnabled = l.style == SliderStyle.ARC,
            sliderLineLengthPercent = l.lengthPercent,
            sliderLengthPercent = (l.lengthPercent / 5).coerceIn(5, 60),
            sliderThicknessPercent = l.thicknessPercent,
            sliderEdgeGapDp = l.edgeGapDp,
        )
    }

    /** The pie showing the items of one ring as its slices (nested rings fan out as usual), without ring buttons or sliders. */
    fun asQuickPie(refs: List<ActionRef>): AppSettings = copy(
        slices = refs.take(MAX_SLICES).mapIndexed { i, r -> SliceConfig("q$i", r) },
        ringButtons = emptyList(), outerRingEnabled = false, slidersEnabled = false,
        topSlider = SliderTarget.NONE, bottomSlider = SliderTarget.NONE,
    )

    /** The pie turned into a plain list of [refs]: no ring buttons, no sliders. Used for a handle that opens a ring on swipe. */
    fun asQuickList(refs: List<ActionRef>): AppSettings = copy(
        slices = refs.take(QUICK_LIST_MAX).mapIndexed { i, r -> SliceConfig("q$i", r) },
        ringButtons = emptyList(), outerRingEnabled = false, slidersEnabled = false,
        topSlider = SliderTarget.NONE, bottomSlider = SliderTarget.NONE, pieTheme = PieThemeId.LIST,
    )

    /** The setup that applies to screen [key], if one was tied to it. */
    fun profileFor(key: String): ScreenProfile? = screenProfiles.firstOrNull { key in it.screens }

    /** Handles that belong on screen [key]: its setup's handles, or those not limited to other screens. */
    fun handlesFor(key: String): List<HandleConfig> {
        val p = profileFor(key)
        return if (p != null) handles.filter { it.enabled && it.id in p.handleIds }
        else handles.filter { it.enabled && (it.onlyScreens.isEmpty() || key in it.onlyScreens) }
    }

    /** Size adjustments for screen [key]: from its setup, or the plain per-screen ones. */
    fun tweaksFor(key: String): ScreenTweaks? = profileFor(key)?.tweaks ?: screenTweaks[key]

    fun viewFor(id: String?, pkg: String?): AppSettings {
        val base = view(id)
        val preset = preset(appPresetId(base.selectedHandleId, pkg)) ?: return base
        return base.withProfile(preset.profile)
    }

    /**
     * Stores an edited [view] of handle [id]: the global settings are taken from [edited] and the
     * pie fields go back into the handle's profile.
     */
    fun mergeView(id: String, edited: AppSettings): AppSettings {
        val profile = edited.profile()
        return edited.copy(handles = edited.handles.map { if (it.id == id) it.copy(profile = profile) else it })
    }

    /**
     * Brings old or half-filled settings into shape: without handles they are built from the old
     * left/right fields (the pie fields become the pie of both), and the selection always points at a
     * handle that exists.
     */
    fun normalized(): AppSettings {
        if (handles.isEmpty()) {
            val profile = profile()
            fun side(edge: Edge): HandleConfig {
                val cfg = if (handleSameBothSides || edge == Edge.LEFT) leftHandle else rightHandle
                return HandleConfig(
                    id = if (edge == Edge.RIGHT) HandleIds.RIGHT else HandleIds.LEFT,
                    name = if (edge == Edge.RIGHT) "Right" else "Left",
                    enabled = if (edge == Edge.RIGHT) rightEdge else leftEdge,
                    edge = edge,
                    lengthDp = cfg.lengthDp, thicknessDp = cfg.thicknessDp, positionPercent = cfg.positionPercent,
                    shape = handleShape, colorMode = handleColorMode, customColor = handleCustomColor, opacity = handleOpacity,
                    profile = profile,
                )
            }
            val migrated = listOf(side(Edge.RIGHT), side(Edge.LEFT))
            return copy(handles = migrated, selectedHandleId = migrated.first().id, schemaVersion = SCHEMA).sanitized()
        }
        // Version 2: "keep the pie open" belongs to each handle. Old settings had one global switch; copy it.
        if (schemaVersion < SCHEMA) {
            return copy(
                handles = handles.map { it.copy(profile = it.profile.copy(stickyMode = stickyMode, closePieAfterAction = closePieAfterAction)) },
                schemaVersion = SCHEMA,
            ).normalized()
        }
        return sanitized().let { clean ->
            if (clean.handles.any { it.id == clean.selectedHandleId }) clean
            else clean.copy(selectedHandleId = clean.handles.first().id)
        }
    }

    /**
     * Clamps every number and trims every list to what the UI can produce, so a hand-edited or
     * damaged backup can't create an unusable pie (negative sizes, hundreds of slices, no handles).
     */
    fun sanitized(): AppSettings {
        val unique = handles.distinctBy { it.id }.take(HandleIds.MAX_HANDLES).map { it.sanitized() }
        return copy(
            handles = unique.ifEmpty { handles.take(1).map { it.sanitized() } },
            holdDelayMs = holdDelayMs.coerceIn(HOLD_MIN, HOLD_MAX),
            snippets = SnippetMatcher.sanitize(snippets),
            notificationPrefs = notificationPrefs.sanitized(),
            keyboardScalePercent = keyboardScalePercent.coerceIn(60, 140),
            keyboardWidthPercent = if (keyboardWidthPercent == 0) 0 else keyboardWidthPercent.coerceIn(40, 100),
            keyboardKeyHeightDp = keyboardKeyHeightDp.coerceIn(28, 64),
            keyboardOpacityPercent = keyboardOpacityPercent.coerceIn(30, 100),
            rings = rings.map { it.copy(gridColumns = it.gridColumns.coerceIn(3, 6), gridOpacity = it.gridOpacity.coerceIn(40, 100), gridIconDp = it.gridIconDp.coerceIn(44, 84), gridRoundness = it.gridRoundness.coerceIn(10, 50)) },
            keyboardExtraKeys = keyboardExtraKeys.filter { !it.isWhitespace() }.take(24),
            keyboardCornerDp = keyboardCornerDp.coerceIn(4, 28),
            keyboardRepeatDelayMs = keyboardRepeatDelayMs.coerceIn(200, 800),
            mouseAccelerationPercent = mouseAccelerationPercent.coerceIn(0, 100),
            mousePadOpacityPercent = mousePadOpacityPercent.coerceIn(30, 100),
            uiTextScalePercent = uiTextScalePercent.coerceIn(80, 130),
            inputProfiles = inputProfiles.distinctBy { it.id }.take(20).map {
                it.copy(
                    name = it.name.take(30), mouseSpeedPercent = it.mouseSpeedPercent.coerceIn(30, 300),
                    mouseScrollPercent = it.mouseScrollPercent.coerceIn(30, 300), keyboardScalePercent = it.keyboardScalePercent.coerceIn(60, 140),
                )
            },
            inputProfileByApp = inputProfileByApp.filterValues { id -> inputProfiles.any { it.id == id } },
            keyShortcuts = keyShortcuts.filter { KeyShortcuts.isValid(it) }.distinctBy { listOf(it.keyCode, it.ctrl, it.shift, it.alt, it.meta) }.take(40),
            darkFromMinutes = darkFromMinutes.coerceIn(0, 1439),
            darkToMinutes = darkToMinutes.coerceIn(0, 1439),
            soundVolume = soundVolume.coerceIn(0, 100),
            handleOpacity = handleOpacity.coerceIn(0, 100),
            screenProfiles = screenProfiles.take(8).map { it.copy(name = it.name.take(30), screens = it.screens.take(8), tweaks = it.tweaks.sanitized()) },
            recents = recents.sanitized(),
            screenTweaks = screenTweaks.entries.take(12).associate { it.key.take(20) to it.value.sanitized() },
            mouseSpeedPercent = mouseSpeedPercent.coerceIn(20, 500),
            mouseScrollPercent = mouseScrollPercent.coerceIn(20, 500),
            mousePadWidthDp = mousePadWidthDp.coerceIn(120, 2000),
            mousePadHeightDp = mousePadHeightDp.coerceIn(100, 2000),
            mouseCursorSizeDp = mouseCursorSizeDp.coerceIn(8, 128),
            sliderStepPercent = sliderStepPercent.coerceIn(1, 50),
            sliderLengthPercent = sliderLengthPercent.coerceIn(5, 60),
            sliderLineLengthPercent = sliderLineLengthPercent.coerceIn(20, 400),
            sliderEdgeGapDp = sliderEdgeGapDp.coerceIn(-1, 400),
            sliderThicknessPercent = sliderThicknessPercent.coerceIn(20, 300),
            pieSizeDp = pieSizeDp.coerceIn(20, 5000),
            presets = presets.distinctBy { it.id }.take(50).map { it.copy(name = it.name.take(40), profile = it.profile.copy(slices = it.profile.slices.take(MAX_SLICES), ringButtons = it.profile.ringButtons.take(MAX_RING_BUTTONS))) },
            slices = slices.take(MAX_SLICES),
            ringButtons = ringButtons.take(MAX_RING_BUTTONS),
        )
    }

    /** Whether the sliders are shown in the pie: arcs live on the outer ring, straight bars don't need it. */
    val slidersShown: Boolean get() = slidersEnabled && (outerRingEnabled || sliderStyle != SliderStyle.ARC)

    /** User rings plus the built-in ones. */
    val allRings: List<RingConfig> get() = rings + BuiltinRings.all

    fun ring(id: String): RingConfig? = allRings.firstOrNull { it.id == id }

    /** Every action key currently used by the pie (slices, holds and ring buttons). */
    fun usedKeys(): Set<String> = buildSet {
        slices.forEach { add(it.tap.key); if (!it.hold.isNone) add(it.hold.key) }
    }

    companion object {
        const val SCHEMA = 2
        const val MAX_SLICES = 7
        const val QUICK_LIST_MAX = 9
        const val MAX_RING_BUTTONS = 8
        const val HOLD_MIN = 200
        const val HOLD_MAX = 1500
    }
}
