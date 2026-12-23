package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

/** What kind of target an [ActionRef] points to. */
@Serializable
enum class ActionKind {
    /** Nothing assigned. */
    NONE,

    /** A built-in action from the action registry, [ActionRef.id] is the action id. */
    ACTION,

    /** Launch an installed app. [ActionRef.id] = package name, [ActionRef.extra] = activity class (optional). */
    APP,

    /** A shortcut created through an app's shortcut flow. [ActionRef.extra] = intent URI. */
    SHORTCUT,

    /** Custom intent or URL. [ActionRef.extra] = intent URI or http(s) link. */
    INTENT,

    /** Opens another ring of items. [ActionRef.id] = ring id. */
    RING,

    /** Opens a module panel (Now playing, Clock …). [ActionRef.id] = module id. */
    MODULE,

    /** Shell command through Shizuku. [ActionRef.extra] = command. */
    SHELL,

    /** Key event. [ActionRef.extra] = key code as decimal string. */
    KEYCODE,

    /** Several actions in a row. [ActionRef.extra] = [MacroSpec] as JSON. */
    MACRO,

    /** One action or another depending on a condition. [ActionRef.extra] = [ConditionalSpec] as JSON. */
    CONDITIONAL,

    /** Types text at the caret. [ActionRef.extra] = the text. */
    TEXT,

    /** Floating window of buttons. [ActionRef.extra] = [PanelSpec] as JSON. */
    PANEL,

    /** An app in a free window. [ActionRef.extra] = [AppWindowSpec] as JSON. */
    APP_WINDOW,

    /** Two apps in split screen. [ActionRef.extra] = [AppPairSpec] as JSON. */
    APP_PAIR,
}

/**
 * Serializable pointer to "something that can run". Stored in settings for slices,
 * outer-ring buttons and ring items.
 */
@Serializable
data class ActionRef(
    val kind: ActionKind = ActionKind.NONE,
    val id: String = "",
    val label: String? = null,
    val extra: String? = null,
    /** Name of an icon from the icon library, overrides the default icon. */
    val icon: String? = null,
    /** Short text drawn instead of an icon (for example "9" or "Apps"). Wins over [icon]. */
    val iconText: String? = null,
    /** Own color of the button, ARGB; 0 means the theme color (or the automatic one). */
    val color: Long = 0L,
    /** Grid rings: how many columns this item is wide (1 to 4). */
    val span: Int = 1,
    /** Free grids: position of the item as a fraction (0..1) of the free room; -1 means placed automatically. */
    val fx: Float = -1f,
    val fy: Float = -1f,
) {
    fun withPos(x: Float, y: Float) = copy(fx = x.coerceIn(0f, 1f), fy = y.coerceIn(0f, 1f))
    fun withSpan(span: Int) = copy(span = span.coerceIn(1, 4))
    fun withColor(color: Long) = copy(color = color)
    fun withIcon(icon: String?, text: String?) = copy(icon = icon, iconText = text?.takeIf { it.isNotBlank() })
    val hasCustomIcon: Boolean get() = !icon.isNullOrBlank() || !iconText.isNullOrBlank()

    /** Stable key used to detect duplicates ("In your pie"). */
    val key: String get() = "${kind.name}:$id:${extra.orEmpty()}"

    val isNone: Boolean get() = kind == ActionKind.NONE

    companion object {
        val None = ActionRef()
        fun action(id: String) = ActionRef(ActionKind.ACTION, id)
        fun app(packageName: String, activity: String? = null, label: String? = null) =
            ActionRef(ActionKind.APP, packageName, label, activity)

        fun ring(ringId: String, label: String? = null) = ActionRef(ActionKind.RING, ringId, label)
        fun module(moduleId: String) = ActionRef(ActionKind.MODULE, moduleId)
        fun intent(uri: String, label: String?) = ActionRef(ActionKind.INTENT, uri.hashCode().toString(), label, uri)
        fun intent(spec: IntentSpec, label: String?, icon: String? = null, iconText: String? = null): ActionRef {
            val json = spec.toJson()
            return ActionRef(ActionKind.INTENT, json.hashCode().toString(), label, json, icon, iconText?.takeIf { it.isNotBlank() })
        }
        fun shortcut(uri: String, label: String?) =
            ActionRef(ActionKind.SHORTCUT, uri.hashCode().toString(), label, uri)

        fun shell(command: String, label: String?) =
            ActionRef(ActionKind.SHELL, command.hashCode().toString(), label, command)

        fun macro(spec: MacroSpec, label: String?) = ActionRef(ActionKind.MACRO, spec.toJson().hashCode().toString(), label, spec.toJson())
        fun conditional(spec: ConditionalSpec, label: String?) =
            ActionRef(ActionKind.CONDITIONAL, spec.toJson().hashCode().toString(), label, spec.toJson())

        fun text(text: String, label: String?) = ActionRef(ActionKind.TEXT, text.hashCode().toString(), label, text)
        fun panel(spec: PanelSpec, label: String?) = ActionRef(ActionKind.PANEL, spec.toJson().hashCode().toString(), label, spec.toJson())

        fun appWindow(spec: AppWindowSpec, label: String?) =
            ActionRef(ActionKind.APP_WINDOW, spec.toJson().hashCode().toString(), label, spec.toJson())
        fun appPair(spec: AppPairSpec, label: String?) =
            ActionRef(ActionKind.APP_PAIR, spec.toJson().hashCode().toString(), label, spec.toJson())

        fun keyCode(code: Int, label: String?) = ActionRef(ActionKind.KEYCODE, code.toString(), label, code.toString())
    }
}

/** Where an intent is delivered. */
@Serializable
enum class IntentTarget { ACTIVITY, BROADCAST, SERVICE, FOREGROUND_SERVICE }

@Serializable
enum class ExtraType { STRING, INT, LONG, FLOAT, DOUBLE, BOOLEAN }

@Serializable
data class IntentExtra(val key: String = "", val value: String = "", val type: ExtraType = ExtraType.STRING)

/**
 * Everything a custom intent can carry. Stored as JSON in [ActionRef.extra].
 * When [rawUri] is not blank it is parsed with Intent.parseUri and the other fields only add to it.
 */
@Serializable
data class IntentSpec(
    val target: IntentTarget = IntentTarget.ACTIVITY,
    val action: String = "",
    val data: String = "",
    val mimeType: String = "",
    val packageName: String = "",
    val className: String = "",
    val categories: List<String> = emptyList(),
    val extras: List<IntentExtra> = emptyList(),
    val rawUri: String = "",
    val newTask: Boolean = true,
) {
    fun toJson(): String = specJson.encodeToString(serializer(), this)

    /** One-line description for lists. */
    fun summary(): String = when {
        rawUri.isNotBlank() -> rawUri
        action.isNotBlank() -> action + if (data.isNotBlank()) " · $data" else ""
        data.isNotBlank() -> data
        className.isNotBlank() -> "$packageName/$className"
        else -> packageName
    }

    companion object {
        private val specJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun fromJson(raw: String?): IntentSpec? {
            if (raw.isNullOrBlank() || !raw.trimStart().startsWith("{")) return null
            return runCatching { specJson.decodeFromString(serializer(), raw) }.getOrNull()
        }
    }
}

/** A slice of the pie: a tap action plus an optional hold action. */
@Serializable
data class SliceConfig(
    val id: String,
    val tap: ActionRef,
    val hold: ActionRef = ActionRef.None,
    /** Own color of this button, ARGB; 0 means none (the theme color, or the automatic one). */
    val color: Long = 0L,
    /** List theme: title of the section that starts at this row ("Apps", "System"); empty for none. */
    val header: String = "",
)

/** A named ring of items that a slice can open as a sub-ring. */
@Serializable
enum class RingSource { ITEMS, RECENT_APPS }

@Serializable
data class RingConfig(
    val id: String,
    val name: String,
    val items: List<ActionRef>,
    /** Where the items come from: the list below, or the apps used most recently. */
    val source: RingSource = RingSource.ITEMS,
    /** Hovering the slice fans the items out as an extension; releasing on the slice still opens the panel. */
    val extend: Boolean = true,
    /** How the ring opens as a panel: fanned around the pie, or as a grid of icons like an app folder. */
    val look: RingLook = RingLook.PIE,
    /** Columns of the grid (3 to 6). */
    val gridColumns: Int = 4,
    /** Names under the icons of the grid. */
    val gridLabels: Boolean = false,
    /** Opacity of the card, percent (40-100). */
    val gridOpacity: Int = 86,
    /** Size of an icon, dp (44-84). */
    val gridIconDp: Int = 62,
    /** Rounding of the card and the icon tiles, percent of their size (10-50). */
    val gridRoundness: Int = 35,
    /** Where the grid card appears: next to the pie that opened it, or at a fixed place. */
    val gridPlace: GridPlace = GridPlace.AT_RING,
    /** Free layout: items sit where you put them, at any size, on a canvas of [gridFreeHeightDp]. */
    val gridFree: Boolean = false,
    val gridFreeHeightDp: Int = 320,
    /** Free layout: items snap to a grid of this many dp (0 = off); they also line up with each other's edges. */
    val gridSnapDp: Int = 0,
    /** Colors, border, text size and spacing of the grid card. */
    val gridStyle: GridStyle = GridStyle(),
) {
    /** True when hovering its slice or button fans the items out around the pie. */
    val fans: Boolean get() = extend && look == RingLook.PIE
}

@Serializable
enum class RingLook { PIE, GRID, LIST }

/** Where a grid card sits on the screen. */
@Serializable
enum class GridPlace { AT_RING, SIDE, CENTER, TOP, BOTTOM }

/** Rings that always exist. */
object BuiltinRings {
    const val RECENT_ID = "ring_recent_apps"
    val recent = RingConfig(RECENT_ID, "Recent apps", emptyList(), RingSource.RECENT_APPS, extend = true)
    val all: List<RingConfig> = listOf(recent)
}

/** Extra look of a grid card; a color of 0 follows the app theme. */
@Serializable
data class GridStyle(
    val bgColor: Long = 0,
    val textColor: Long = 0,
    /** Tile behind icons that are not app pictures. */
    val tileColor: Long = 0,
    val iconColor: Long = 0,
    val borderDp: Int = 1,
    val borderColor: Long = 0,
    val labelSp: Int = 11,
    /** Space between rows of icons. */
    val gapDp: Int = 10,
    val showTitle: Boolean = false,
    val shadow: Boolean = true,
) {
    fun sanitized() = copy(borderDp = borderDp.coerceIn(0, 8), labelSp = labelSp.coerceIn(8, 20), gapDp = gapDp.coerceIn(0, 32))
}
