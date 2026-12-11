package com.appname.onehand.core.actions

import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.graphics.vector.ImageVector

/** Shared base with the common metadata. */
abstract class BaseAction(
    final override val id: String,
    final override val titleRes: Int,
    final override val subtitleRes: Int,
    final override val category: ActionCategory,
    final override val icon: ImageVector,
    final override val requirements: List<Requirement> = emptyList(),
    final override val minSdk: Int = Build.VERSION_CODES.O,
) : Action

/** Runs an AccessibilityService global action. */
class GlobalAction(
    id: String, title: Int, subtitle: Int, category: ActionCategory, icon: ImageVector,
    private val globalAction: Int,
    minSdk: Int = Build.VERSION_CODES.O,
) : BaseAction(id, title, subtitle, category, icon, listOf(Requirement.ACCESSIBILITY), minSdk) {
    override suspend fun execute(ctx: ActionContext): Boolean =
        ctx.requireHost()?.performGlobal(globalAction) ?: false
}

/** Opens the first intent that resolves. */
class IntentAction(
    id: String, title: Int, subtitle: Int, category: ActionCategory, icon: ImageVector,
    minSdk: Int = Build.VERSION_CODES.O,
    private val intents: (ActionContext) -> List<Intent>,
) : BaseAction(id, title, subtitle, category, icon, emptyList(), minSdk) {
    override suspend fun execute(ctx: ActionContext): Boolean {
        val ok = intents(ctx).any { ctx.start(it) }
        if (!ok) ctx.toast(R.string.toast_nothing_to_open)
        return ok
    }
}

/** Opens a floating Settings panel (Android 10+) or falls back to a full settings page. */
class PanelAction(
    id: String, title: Int, subtitle: Int, category: ActionCategory, icon: ImageVector,
    private val panelAction: String,
    private val fallbackAction: String,
) : BaseAction(id, title, subtitle, category, icon) {
    override suspend fun execute(ctx: ActionContext): Boolean {
        val primary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(panelAction) else Intent(fallbackAction)
        return ctx.startFirst(primary, Intent(fallbackAction), Intent(Settings.ACTION_SETTINGS))
    }
}

/** Sends a media key to the active media session. */
class MediaKeyAction(
    id: String, title: Int, subtitle: Int, icon: ImageVector,
    private val keyCode: Int,
) : BaseAction(id, title, subtitle, ActionCategory.MEDIA, icon) {
    override suspend fun execute(ctx: ActionContext): Boolean {
        dispatchMediaKey(ctx, keyCode)
        return true
    }
}

fun dispatchMediaKey(ctx: ActionContext, keyCode: Int) {
    val now = SystemClock.uptimeMillis()
    val audio = ctx.controls.audioManager
    audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
    audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
}

/** Runs a fixed shell command through Shizuku. */
class ShellAction(
    id: String, title: Int, subtitle: Int, category: ActionCategory, icon: ImageVector,
    private val command: (ActionContext) -> String?,
) : BaseAction(id, title, subtitle, category, icon, listOf(Requirement.SHIZUKU)) {
    override suspend fun execute(ctx: ActionContext): Boolean {
        val cmd = command(ctx) ?: return false
        val r = ctx.shell.exec(cmd)
        if (!r.ok) ctx.toast(R.string.toast_command_failed)
        return r.ok
    }
}

/** On/off toggle implemented with two shell commands and a state reader. */
class ShellToggleAction(
    id: String, title: Int, subtitle: Int, icon: ImageVector,
    private val isOn: (ActionContext) -> Boolean,
    private val onCommand: String,
    private val offCommand: String,
) : BaseAction(id, title, subtitle, ActionCategory.DEVICE, icon, listOf(Requirement.SHIZUKU)) {
    override suspend fun execute(ctx: ActionContext): Boolean {
        val turnOn = !isOn(ctx)
        val r = ctx.shell.exec(if (turnOn) onCommand else offCommand)
        if (r.ok) ctx.toast(if (turnOn) R.string.toast_turned_on else R.string.toast_turned_off, ctx.context.getString(titleRes))
        else ctx.toast(R.string.toast_command_failed)
        return r.ok
    }
}

/** Toggles a Settings.Secure integer (WRITE_SECURE_SETTINGS or Shizuku). */
class SecureToggleAction(
    id: String, title: Int, subtitle: Int, icon: ImageVector,
    private val key: String,
    private val extra: suspend (ActionContext, Boolean) -> Unit = { _, _ -> },
) : BaseAction(id, title, subtitle, ActionCategory.DEVICE, icon, listOf(Requirement.ADVANCED)) {
    override suspend fun execute(ctx: ActionContext): Boolean {
        val turnOn = ctx.controls.secureInt(key, 0) == 0
        extra(ctx, turnOn)
        val ok = ctx.controls.putSecureInt(key, if (turnOn) 1 else 0)
        if (ok) ctx.toast(if (turnOn) R.string.toast_turned_on else R.string.toast_turned_off, ctx.context.getString(titleRes))
        else ctx.toast(R.string.toast_command_failed)
        return ok
    }
}

/** Free-form action for logic that does not fit the other types. */
class CustomAction(
    id: String, title: Int, subtitle: Int, category: ActionCategory, icon: ImageVector,
    requirements: List<Requirement> = emptyList(),
    minSdk: Int = Build.VERSION_CODES.O,
    private val block: suspend (ActionContext) -> Boolean,
) : BaseAction(id, title, subtitle, category, icon, requirements, minSdk) {
    override suspend fun execute(ctx: ActionContext): Boolean = block(ctx)
}
