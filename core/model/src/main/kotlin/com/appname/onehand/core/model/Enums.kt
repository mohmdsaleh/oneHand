package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class Edge { LEFT, RIGHT }

@Serializable
enum class PieThemeId { EXPRESSIVE, GLASS, RETRO, MONOLITH, NOIR, BLOOM, NEON, LIST, PAPER, AURORA }

@Serializable
enum class ColorSource { APP_THEME, CUSTOM }

@Serializable
enum class ColorStyle { TONAL, VIBRANT, NEUTRAL }

@Serializable
enum class OpenAnimation { FAN, POP, SLIDE, FADE, BOUNCE, SPIN }

@Serializable
enum class CenterContent { CLOCK, BATTERY, NOTHING, NOW_PLAYING, CUSTOM_TEXT }

@Serializable
enum class SoundMode { OFF, SOFT_TICK, CLICK, CUSTOM }

@Serializable
enum class HandleShape { PILL, THREAD, GLOW, BEADS, DROP, MOON, TAB, AURORA }

@Serializable
enum class HandleColorMode { THEME, ACCENT, CONTRAST, CUSTOM }

@Serializable
enum class UiDensity { AUTO, COMFORTABLE, COMPACT }

@Serializable
enum class ThemeMode { LIGHT, DARK, SYSTEM, SCHEDULE }

@Serializable
enum class AppPalette { LILAC, OCEAN, MINT, SUNSET, ROSE, SLATE, CUSTOM }

@Serializable
enum class HapticStrength { LIGHT, MEDIUM, STRONG }

/** What a slider controls. NONE hides the slider. */
@Serializable
enum class SliderTarget { BRIGHTNESS, MEDIA_VOLUME, RING_VOLUME, ALARM_VOLUME, NOTIFICATION_VOLUME, CALL_VOLUME, COLOR_TEMP, FONT_SCALE, NONE }

@Serializable
enum class RingStyle { FILLED, OUTLINED, DOTS }

/** Where the two arc sliders sit on the outer ring. */
@Serializable
enum class SliderLayout { SPLIT, BOTH_TOP, BOTH_BOTTOM }

/** How sizes are stored and shown: absolute dp, or percent of the screen so they follow the screen (fold phones). */
@Serializable
enum class SizeUnit { DP, PERCENT }

/** Shape of the two sliders: arcs on the outer ring, or straight bars beside the pie. */
@Serializable
enum class SliderStyle { ARC, VERTICAL, HORIZONTAL }
