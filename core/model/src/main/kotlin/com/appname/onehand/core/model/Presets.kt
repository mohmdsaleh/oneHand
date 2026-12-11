package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

/** A named, reusable pie: slices, rings, sliders and look. Applied to a handle or tied to an app. */
@Serializable
data class Preset(
    val id: String,
    val name: String,
    val profile: PieProfile,
)

/** Ready-made pies. They are never stored, so improving them in an update reaches everyone. */
object BuiltinPresets {
    private fun slices(vararg actions: String) = actions.mapIndexed { i, a -> SliceConfig("p_${a}_$i", ActionRef.action(a)) }

    val gaming = Preset(
        "builtin_gaming", "Gaming",
        PieProfile(
            slices = slices(ActionIds.SCREENSHOT, ActionIds.DND, ActionIds.VOLUME_PANEL, ActionIds.HOME, ActionIds.BACK),
            ringButtons = listOf(ActionRef.action(ActionIds.DND), ActionRef.action(ActionIds.SCREENSHOT)),
            topSlider = SliderTarget.BRIGHTNESS, bottomSlider = SliderTarget.MEDIA_VOLUME,
        ),
    )
    val reading = Preset(
        "builtin_reading", "Reading",
        PieProfile(
            slices = slices(ActionIds.PAGE_UP, ActionIds.PAGE_DOWN, ActionIds.SCROLL_TOP, ActionIds.SCROLL_BOTTOM, ActionIds.BACK, ActionIds.HOME),
            ringButtons = listOf(ActionRef.action(ActionIds.NIGHT_LIGHT), ActionRef.action(ActionIds.AUTO_ROTATE), ActionRef.action(ActionIds.DARK_THEME)),
            topSlider = SliderTarget.BRIGHTNESS, bottomSlider = SliderTarget.NONE,
        ),
    )
    val media = Preset(
        "builtin_media", "Media",
        PieProfile(
            slices = slices(ActionIds.PLAY_PAUSE, ActionIds.PREV_TRACK, ActionIds.NEXT_TRACK, ActionIds.MEDIA_OUTPUT, ActionIds.BACK, ActionIds.HOME),
            ringButtons = listOf(ActionRef.action(ActionIds.MUTE), ActionRef.action(ActionIds.ROTATE_LEFT), ActionRef.action(ActionIds.SCREENSHOT)),
            topSlider = SliderTarget.MEDIA_VOLUME, bottomSlider = SliderTarget.BRIGHTNESS,
        ),
    )
    val camera = Preset(
        "builtin_camera", "Camera",
        PieProfile(
            slices = slices(ActionIds.VOLUME_UP, ActionIds.VOLUME_DOWN, ActionIds.FLASHLIGHT, ActionIds.BACK, ActionIds.HOME),
            ringButtons = listOf(ActionRef.action(ActionIds.FLASHLIGHT), ActionRef.action(ActionIds.AUTO_ROTATE)),
            slidersEnabled = false,
        ),
    )

    val all: List<Preset> = listOf(gaming, reading, media, camera)
}
