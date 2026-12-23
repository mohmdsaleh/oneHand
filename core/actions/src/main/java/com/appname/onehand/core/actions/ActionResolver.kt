package com.appname.onehand.core.actions

import android.content.Context
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.CallSplit
import com.appname.onehand.core.model.MacroSpec
import com.appname.onehand.core.model.PanelSpec
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Dashboard
import com.appname.onehand.core.model.ActionKind
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.BuiltinRings
import com.appname.onehand.core.model.IntentSpec
import com.appname.onehand.core.model.IntentTarget
import com.appname.onehand.core.model.RingSource
import com.appname.onehand.core.model.RingConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Display information for anything an [ActionRef] can point to. */
data class ResolvedAction(
    val ref: ActionRef,
    val title: String,
    val subtitle: String,
    val category: String,
    val icon: PieIcon,
    val requirements: List<Requirement>,
    val minSdk: Int = Build.VERSION_CODES.O,
    /** Text the user typed as the button text/icon, if any. */
    val customText: String? = null,
    /** The icon without the text override, for layouts that show icon and text together. */
    val baseIcon: PieIcon? = null,
) {
    val supported: Boolean get() = Build.VERSION.SDK_INT >= minSdk

    /** Icon for list buttons: never the text override, which is shown as the label instead. */
    val listIcon: PieIcon get() = baseIcon ?: icon
}

@Singleton
class ActionResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val registry: ActionRegistry,
    private val apps: InstalledApps,
) {
    /** Resolves [ref] and applies the icon or text the user picked for it. */
    fun resolve(ref: ActionRef, rings: List<RingConfig> = emptyList()): ResolvedAction {
        val base = resolveBase(ref, rings)
        val text = ref.iconText?.takeIf { it.isNotBlank() }
        val custom = IconLibrary[ref.icon]
        return when {
            text != null -> base.copy(icon = PieIcon.Text(text), customText = text, baseIcon = custom?.let { PieIcon.Vector(it) } ?: base.icon)
            custom != null -> base.copy(icon = PieIcon.Vector(custom), baseIcon = PieIcon.Vector(custom))
            else -> base
        }
    }

    private fun resolveBase(ref: ActionRef, rings: List<RingConfig>): ResolvedAction {
        fun s(id: Int): String = context.getString(id)
        return when (ref.kind) {
            ActionKind.NONE -> ResolvedAction(
                ref, s(R.string.empty_slot), s(R.string.empty_slot_sub), "", PieIcon.Vector(Icons.Rounded.AddCircleOutline), emptyList(),
            )

            ActionKind.ACTION -> {
                val a = registry[ref.id]
                if (a == null && com.appname.onehand.core.model.AppWidgetRefs.isWidget(ref)) {
                    ResolvedAction(ref, ref.label ?: s(R.string.appwidget_title), s(R.string.appwidget_sub), "", PieIcon.Vector(Icons.Rounded.Widgets), emptyList())
                } else if (a == null) {
                    ResolvedAction(ref, ref.label ?: ref.id, s(R.string.unknown_action), "", PieIcon.Vector(Icons.Rounded.Extension), emptyList())
                } else {
                    ResolvedAction(
                        ref, s(a.titleRes), s(a.subtitleRes), s(a.category.labelRes), PieIcon.Vector(a.icon),
                        a.requirements, a.minSdk,
                    )
                }
            }

            ActionKind.APP -> {
                val label = ref.label ?: apps.label(ref.id) ?: ref.id
                val icon = apps.icon(ref.id)?.let { PieIcon.Bitmap(it) } ?: PieIcon.Vector(Icons.Rounded.Apps)
                ResolvedAction(ref, label, s(R.string.kind_app_sub), s(R.string.cat_app), icon, emptyList())
            }

            ActionKind.APP_WINDOW -> {
                val spec = com.appname.onehand.core.model.AppWindowSpec.fromJson(ref.extra)
                val name = spec?.app?.label.orEmpty()
                val icon = spec?.let { apps.icon(it.app.packageName) }?.let { PieIcon.Bitmap(it) }
                    ?: PieIcon.Vector(Icons.Rounded.PictureInPicture)
                ResolvedAction(ref, ref.label ?: name, s(R.string.kind_window_sub), s(R.string.cat_app), icon, emptyList())
            }

            ActionKind.APP_PAIR -> {
                val spec = com.appname.onehand.core.model.AppPairSpec.fromJson(ref.extra)
                val name = spec?.let { "${it.first.label} + ${it.second.label}" }.orEmpty()
                val icon = spec?.let { apps.pairIcon(it.first.packageName, it.second.packageName) }?.let { PieIcon.Bitmap(it) }
                    ?: PieIcon.Vector(Icons.Rounded.VerticalSplit)
                ResolvedAction(ref, ref.label ?: name, s(R.string.kind_pair_sub), s(R.string.cat_app), icon, listOf(Requirement.ACCESSIBILITY))
            }

            ActionKind.SHORTCUT -> ResolvedAction(
                ref, ref.label ?: s(R.string.kind_shortcut), s(R.string.kind_shortcut_sub), s(R.string.cat_shortcut),
                PieIcon.Vector(Icons.Rounded.Link), emptyList(),
            )

            ActionKind.INTENT -> {
                val spec = IntentSpec.fromJson(ref.extra)
                ResolvedAction(
                    ref, ref.label ?: s(R.string.kind_intent), spec?.summary() ?: ref.extra.orEmpty(), s(R.string.cat_shortcut),
                    PieIcon.Vector(
                        when (spec?.target) {
                            IntentTarget.BROADCAST -> Icons.Rounded.CellTower
                            IntentTarget.SERVICE, IntentTarget.FOREGROUND_SERVICE -> Icons.Rounded.Settings
                            else -> Icons.Rounded.Link
                        },
                    ),
                    emptyList(),
                )
            }

            ActionKind.RING -> {
                val ring = rings.firstOrNull { it.id == ref.id }
                    ?: BuiltinRings.all.firstOrNull { it.id == ref.id }
                if (ring?.source == RingSource.RECENT_APPS) {
                    ResolvedAction(
                        ref, ring.name, s(R.string.ring_recent_sub), s(R.string.cat_ring),
                        PieIcon.Vector(Icons.Rounded.History), listOf(Requirement.USAGE_ACCESS),
                    )
                } else {
                    ResolvedAction(
                        ref, ring?.name ?: ref.label ?: s(R.string.kind_ring),
                        context.resources.getQuantityString(R.plurals.ring_items, ring?.items?.size ?: 0, ring?.items?.size ?: 0),
                        s(R.string.cat_ring), PieIcon.Vector(Icons.Rounded.DonutLarge), emptyList(),
                    )
                }
            }

            ActionKind.MODULE -> {
                val m = Modules[ref.id]
                if (m == null) {
                    ResolvedAction(ref, ref.id, s(R.string.unknown_action), s(R.string.cat_module), PieIcon.Vector(Icons.Rounded.Extension), emptyList())
                } else {
                    ResolvedAction(ref, s(m.titleRes), s(m.subtitleRes), s(R.string.cat_module), PieIcon.Vector(m.icon), m.requirements)
                }
            }

            ActionKind.SHELL -> ResolvedAction(
                ref, ref.label ?: s(R.string.kind_shell), ref.extra.orEmpty(), s(R.string.cat_developer),
                PieIcon.Vector(Icons.Rounded.Code), listOf(Requirement.SHIZUKU),
            )

            ActionKind.MACRO -> {
                val n = MacroSpec.fromJson(ref.extra)?.runnable()?.size ?: 0
                ResolvedAction(
                    ref, ref.label ?: s(R.string.kind_macro), context.getString(R.string.kind_macro_sub, n), s(R.string.cat_developer),
                    PieIcon.Vector(Icons.Rounded.PlaylistPlay), emptyList(),
                )
            }

            ActionKind.CONDITIONAL -> ResolvedAction(
                ref, ref.label ?: s(R.string.kind_conditional), s(R.string.kind_conditional_sub), s(R.string.cat_developer),
                PieIcon.Vector(Icons.Rounded.CallSplit), emptyList(),
            )

            ActionKind.TEXT -> ResolvedAction(
                ref, ref.label ?: ref.extra.orEmpty().lineSequence().firstOrNull().orEmpty().take(20).ifBlank { s(R.string.kind_text) },
                ref.extra.orEmpty().replace('\n', ' ').take(60), s(R.string.cat_text),
                PieIcon.Vector(Icons.Rounded.TextFields), emptyList(),
            )

            ActionKind.PANEL -> {
                val spec = PanelSpec.fromJson(ref.extra)
                ResolvedAction(
                    ref, ref.label ?: spec?.title?.ifBlank { null } ?: s(R.string.kind_panel),
                    context.getString(R.string.kind_panel_sub, spec?.buttons?.size ?: 0), s(R.string.cat_text),
                    PieIcon.Vector(Icons.Rounded.Dashboard), emptyList(),
                )
            }

            ActionKind.KEYCODE -> ResolvedAction(
                ref, ref.label ?: s(R.string.kind_keycode), context.getString(R.string.kind_keycode_sub, ref.extra.orEmpty()),
                s(R.string.cat_developer), PieIcon.Vector(Icons.Rounded.Keyboard),
                if (KeyCodes.isMediaKey(ref.extra?.toIntOrNull() ?: 0)) emptyList() else listOf(Requirement.SHIZUKU),
            )
        }
    }
}

/** "Android 12" style name for an API level, used in "Needs Android X" badges. */
fun androidVersionName(sdk: Int): String = when (sdk) {
    26 -> "8"
    27 -> "8.1"
    28 -> "9"
    29 -> "10"
    30 -> "11"
    31 -> "12"
    32 -> "12L"
    33 -> "13"
    34 -> "14"
    35 -> "15"
    else -> sdk.toString()
}

object KeyCodes {
    fun isMediaKey(code: Int): Boolean = code in setOf(
        android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_MEDIA_PLAY,
        android.view.KeyEvent.KEYCODE_MEDIA_PAUSE, android.view.KeyEvent.KEYCODE_MEDIA_NEXT,
        android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, android.view.KeyEvent.KEYCODE_MEDIA_STOP,
        android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, android.view.KeyEvent.KEYCODE_MEDIA_REWIND,
        android.view.KeyEvent.KEYCODE_HEADSETHOOK,
    )
}
