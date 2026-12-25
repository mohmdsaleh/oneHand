package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

/**
 * Everything that makes up the pie of one handle: its slices, outer ring, sliders, theme and size.
 * Every handle has its own profile, so two handles can open completely different pies.
 */
@Serializable
data class PieProfile(
    val slices: List<SliceConfig> = Defaults.slices,
    val rings: List<RingConfig> = Defaults.rings,
    val outerRingEnabled: Boolean = true,
    val ringStyle: RingStyle = RingStyle.FILLED,
    val ringButtons: List<ActionRef> = Defaults.ringButtons,
    val slidersEnabled: Boolean = true,
    val sliderLayout: SliderLayout = SliderLayout.SPLIT,
    val sliderLengthPercent: Int = 20,
    val sliderButtons: Boolean = false,
    val sliderStepPercent: Int = 10,
    val sliderStyle: SliderStyle = SliderStyle.ARC,
    val sliderLineLengthPercent: Int = 100,
    val sliderThicknessPercent: Int = 100,
    val topSlider: SliderTarget = SliderTarget.BRIGHTNESS,
    val bottomSlider: SliderTarget = SliderTarget.MEDIA_VOLUME,
    val pieTheme: PieThemeId = PieThemeId.EXPRESSIVE,
    val themeCustomizations: Map<PieThemeId, ThemeCustomization> = emptyMap(),
    /** Radius of the pie, in the settings' size unit. */
    val pieSizeDp: Int = 170,
    val fillEdge: Boolean = false,
    val centerContent: CenterContent = CenterContent.CLOCK,
    val centerCustomText: String = "",
    /** Keep this handle's pie open after an action; tap outside to close. */
    val stickyMode: Boolean = false,
    /** With [stickyMode]: close the pie once the final action ran. */
    val closePieAfterAction: Boolean = false,
    /** Distance of straight sliders from the screen edge, in the size unit; -1 is automatic. */
    val sliderEdgeGapDp: Int = -1,
    /** A slider follows how far the finger moves from where it landed, so touching it never makes the value jump. */
    val sliderRelative: Boolean = false,
)

/**
 * One handle on a screen edge: where it is, how it looks, and the pie it opens ([profile]).
 * Lengths are in the settings' size unit.
 */
/** Phone screen, a connected external display (DeX, HDMI, cast screen), or both. */
@Serializable
enum class HandleDisplay {
    PHONE, EXTERNAL, BOTH;

    fun shownOn(isDefaultDisplay: Boolean) = when (this) {
        PHONE -> isDefaultDisplay
        EXTERNAL -> !isDefaultDisplay
        BOTH -> true
    }
}

/** Where windows such as notifications, notes and the app drawer open. */
@Serializable
enum class PanelDisplay { ACTIVE, PHONE, EXTERNAL }

@Serializable
data class HandleConfig(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val edge: Edge = Edge.RIGHT,
    val lengthDp: Int = 120,
    val thicknessDp: Int = 6,
    /** Vertical position of the handle center, percent of screen height. */
    val positionPercent: Int = 55,
    val shape: HandleShape = HandleShape.PILL,
    val colorMode: HandleColorMode = HandleColorMode.THEME,
    val customColor: Long = 0xFFA8D1FF,
    val opacity: Int = 60,
    val profile: PieProfile = PieProfile(),
    /** App package to preset id: while that app is in front this handle opens the preset's pie instead. */
    val appProfiles: Map<String, String> = emptyMap(),
    val gestures: HandleGestures = HandleGestures(),
    /** Milliseconds after the pie or list opens during which nothing can be picked, so you can look first. 0 is off. */
    val openLockMs: Int = 0,
    /** Off: swiping inward from this handle opens nothing; only its tap, double tap and hold gestures work. */
    val swipeOpens: Boolean = true,
    /** Screens ([DisplayKey]) this handle shows on; empty means all of them. */
    val onlyScreens: List<String> = emptyList(),
    /** Apps this handle shows in; empty means every app. */
    val onlyApps: List<String> = emptyList(),
    /** A ring to show as a short list by the finger when swiping inward, instead of the pie. Empty: the normal pie. */
    val swipeRing: String = "",
    /** What swiping inward does: any action, ring, module, panel or app. None: the normal pie (or [swipeRing]). */
    val swipeAction: ActionRef = ActionRef.None,
    /** Swiping inward opens a different thing depending on the angle of the swipe (see [SwipeSector]). */
    val sectorsEnabled: Boolean = false,
    val sectors: List<SwipeSector> = emptyList(),
    /** How far to swipe inward before a sector opens, percent of the screen width. */
    val sectorDistancePercent: Int = 18,
    /** What a swipe that goes further opens, when the swipe (not a sector) opens something. */
    val longSwipeAction: ActionRef = ActionRef.None,
    /** How far that further swipe goes, percent of the screen width; used by sectors with a second action too. */
    val longSwipePercent: Int = 45,
    /** After a swipe opens a grid, a list or a panel: lifting the finger over an item opens it, no tap needed. Off: the panel just stays open. */
    val swipeLaunchOnRelease: Boolean = true,
    /** Look of the single bar shown by a slider-only swipe; inherits the pie's slider settings until [QuickSliderLook.custom]. */
    val quickSlider: QuickSliderLook = QuickSliderLook(),
    /** With [swipeOpens] off: a swipe from this handle is left to the phone (back gesture and so on). */
    val swipeToSystem: Boolean = true,
    /** Which screen this handle lives on. */
    val display: HandleDisplay = HandleDisplay.PHONE,
    /** Position and size for particular display resolutions ([DisplayKey]); the plain fields apply to the rest. */
    val layouts: Map<String, HandleLayout> = emptyMap(),
) {
    /** What swiping inward opens, if not the normal pie. */
    fun swipeIsQuickSlider(): Boolean = swipeRef().let { it.kind == ActionKind.ACTION && it.id in ActionIds.QUICK_SLIDER_IDS }

    fun swipeRef(): ActionRef = swipeAction.takeIf { !it.isNone } ?: swipeRing.takeIf { it.isNotBlank() }?.let { ActionRef.ring(it) } ?: ActionRef.None

    /** Whether this handle should be on screen right now: on the right screen and in the right app. */
    fun visibleInApp(pkg: String?): Boolean = onlyApps.isEmpty() || (pkg != null && pkg in onlyApps)

    fun visibleOn(screenKey: String, pkg: String?): Boolean =
        (onlyScreens.isEmpty() || screenKey in onlyScreens) && (onlyApps.isEmpty() || (pkg != null && pkg in onlyApps))

    fun layoutFor(displayKey: String): HandleLayout =
        layouts[displayKey] ?: HandleLayout(positionPercent, lengthDp, thicknessDp)

    fun sanitized(): HandleConfig = copy(
        layouts = layouts.entries.take(12).associate { (k, v) ->
            k.take(20) to HandleLayout(v.positionPercent.coerceIn(0, 100), v.lengthDp.coerceIn(5, 5000), v.thicknessDp.coerceIn(1, 500))
        },
        name = name.take(40),
        appProfiles = appProfiles.entries.take(200).associate { it.key.take(200) to it.value.take(64) },
        lengthDp = lengthDp.coerceIn(5, 5000),
        thicknessDp = thicknessDp.coerceIn(1, 500),
        positionPercent = positionPercent.coerceIn(0, 100),
        opacity = opacity.coerceIn(0, 100),
        openLockMs = openLockMs.coerceIn(0, 3000),
        sectors = SwipeSectors.sanitized(sectors),
        sectorDistancePercent = sectorDistancePercent.coerceIn(5, 70),
        longSwipePercent = longSwipePercent.coerceIn(15, 90),
        profile = profile.copy(
            slices = profile.slices.take(AppSettings.MAX_SLICES),
            ringButtons = profile.ringButtons.take(AppSettings.MAX_RING_BUTTONS),
            sliderLengthPercent = profile.sliderLengthPercent.coerceIn(5, 60),
            sliderStepPercent = profile.sliderStepPercent.coerceIn(1, 50),
            sliderLineLengthPercent = profile.sliderLineLengthPercent.coerceIn(20, 400),
            sliderEdgeGapDp = profile.sliderEdgeGapDp.coerceIn(-1, 400),
            sliderThicknessPercent = profile.sliderThicknessPercent.coerceIn(20, 300),
            pieSizeDp = profile.pieSizeDp.coerceIn(20, 5000),
        ),
    )
}

object HandleIds {
    const val RIGHT = "h_right"
    const val LEFT = "h_left"
    const val MAX_HANDLES = 8
}

/** The bar a slider-only handle shows: its own length, thickness, color and place instead of the pie's. */
@Serializable
data class QuickSliderLook(
    val custom: Boolean = false,
    val style: SliderStyle = SliderStyle.VERTICAL,
    /** Length of the bar, percent of the normal length (20-400). */
    val lengthPercent: Int = 100,
    val thicknessPercent: Int = 100,
    /** ARGB of the filled part; 0 follows the theme. */
    val color: Long = 0,
    /** With two bars, which one is first (top); with one bar, whether it sits at the top or bottom. */
    val atTop: Boolean = true,
    /** Distance from the screen edge in dp; -1 is automatic. */
    val edgeGapDp: Int = -1,
    /** Moves the bar up (positive) or down from where it would be, in dp. */
    val shiftDp: Int = 0,
    /** Beside the finger, moving with it, or pinned at [xPercent], [yPercent] of the screen. */
    val place: BarPlace = BarPlace.AT_FINGER,
    val xPercent: Int = 85,
    val yPercent: Int = 50,
    /** How far the value moves for the same drag, percent. */
    val speedPercent: Int = 100,
    val showPercent: Boolean = true,
) {
    fun sanitized() = copy(
        lengthPercent = lengthPercent.coerceIn(20, 400),
        thicknessPercent = thicknessPercent.coerceIn(20, 300),
        edgeGapDp = edgeGapDp.coerceIn(-1, 400),
        shiftDp = shiftDp.coerceIn(-300, 300),
        xPercent = xPercent.coerceIn(0, 100),
        yPercent = yPercent.coerceIn(0, 100),
        speedPercent = speedPercent.coerceIn(25, 400),
    )
}
