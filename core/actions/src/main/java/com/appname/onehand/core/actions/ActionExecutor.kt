package com.appname.onehand.core.actions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.model.ActionKind
import com.appname.onehand.core.model.ActionRef
import kotlinx.coroutines.delay
import com.appname.onehand.core.model.ConditionalSpec
import com.appname.onehand.core.model.MacroSpec
import com.appname.onehand.core.model.PanelSpec
import com.appname.onehand.core.model.IntentSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Runs any [ActionRef]: built-in actions, apps, shortcuts, rings, modules, shell and key events. */
@Singleton
class ActionExecutor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val registry: ActionRegistry,
    private val resolver: ActionResolver,
    private val permissions: PermissionChecker,
    private val apps: InstalledApps,
    private val shell: ShizukuShell,
    private val controls: SystemControls,
    private val recents: RecentApps,
) {
    /** The last action that ran from a button; "Repeat last" runs it again. */
    @Volatile private var lastRef: ActionRef? = null

    suspend fun execute(ref: ActionRef, host: ActionHost?): Boolean = execute(ref, host, 0)

    private suspend fun execute(ref: ActionRef, host: ActionHost?, depth: Int): Boolean = withContext(Dispatchers.Main) {
        if (ref.isNone) return@withContext false
        val resolved = resolver.resolve(ref)
        if (!resolved.supported) {
            toast(context.getString(R.string.toast_needs_android, androidVersionName(resolved.minSdk)))
            return@withContext false
        }
        val state = permissions.refresh()
        val missing = state.missing(resolved.requirements.filter { it != Requirement.ACCESSIBILITY || host == null })
        if (missing.isNotEmpty()) {
            val first = missing.first()
            toast(context.getString(first.badgeRes))
            permissions.request(first)
            return@withContext false
        }
        val ctx = ActionContext(context, host, shell, controls, recents)
        if (ref.kind == ActionKind.ACTION && ref.id == com.appname.onehand.core.model.ActionIds.REPEAT_LAST) {
            val last = lastRef
            return@withContext if (last == null || depth >= MacroSpec.MAX_DEPTH) false else execute(last, host, depth + 1)
        }
        if (depth == 0) lastRef = ref
        runCatching { run(ref, ctx, host, depth) }
            .onFailure { AppLog.log("Action", "${ref.key} failed: ${it.message}") }
            .getOrDefault(false)
    }

    private suspend fun run(ref: ActionRef, ctx: ActionContext, host: ActionHost?, depth: Int): Boolean = when (ref.kind) {
        ActionKind.NONE -> false
        ActionKind.ACTION -> registry[ref.id]?.execute(ctx) ?: false
        ActionKind.APP -> apps.launchIntent(ref.id, ref.extra)?.let { ctx.start(it) } ?: false
        ActionKind.APP_WINDOW -> {
            val spec = com.appname.onehand.core.model.AppWindowSpec.fromJson(ref.extra)
            if (spec == null) {
                false
            } else {
                if (!AppLaunchers.freeformSupported(context)) ctx.toast(R.string.toast_no_freeform)
                AppLaunchers.openWindow(context, apps, spec).also { if (!it) ctx.toast(R.string.toast_nothing_to_open) }
            }
        }

        ActionKind.APP_PAIR -> {
            val spec = com.appname.onehand.core.model.AppPairSpec.fromJson(ref.extra)
            val service = if (spec == null) null else ctx.requireHost()
            if (spec == null || service == null) {
                false
            } else {
                when (AppLaunchers.openPair(context, apps, service, spec)) {
                    AppLaunchers.PairResult.OK -> true
                    AppLaunchers.PairResult.MISSING_APP -> { ctx.toast(R.string.toast_nothing_to_open); false }
                    AppLaunchers.PairResult.NO_SPLIT -> { ctx.toast(R.string.toast_no_split); false }
                }
            }
        }

        ActionKind.SHORTCUT -> openUri(ctx, ref.extra.orEmpty())
        ActionKind.INTENT -> {
            val spec = IntentSpec.fromJson(ref.extra)
            if (spec != null) IntentRunner.run(ctx, spec) else openUri(ctx, ref.extra.orEmpty())
        }
        ActionKind.RING -> host?.openRing(ref.id)?.let { true } ?: false
        ActionKind.MODULE -> host?.showModule(ref.id)?.let { true } ?: false
        ActionKind.SHELL -> {
            val r = shell.exec(ref.extra.orEmpty())
            if (!r.ok) ctx.toast(R.string.toast_command_failed)
            r.ok
        }

        ActionKind.MACRO -> {
            val spec = MacroSpec.fromJson(ref.extra)
            if (spec == null || depth >= MacroSpec.MAX_DEPTH) {
                false
            } else {
                var ok = true
                spec.runnable().forEachIndexed { i, step ->
                    if (i > 0 && spec.delayMs > 0) delay(spec.delayMs.toLong())
                    if (!execute(step, host, depth + 1)) ok = false
                }
                ok
            }
        }

        ActionKind.CONDITIONAL -> {
            val spec = ConditionalSpec.fromJson(ref.extra)
            val chosen = spec?.pick(ConditionProbe.read(context, host))
            if (chosen == null || chosen.isNone || depth >= MacroSpec.MAX_DEPTH) false else execute(chosen, host, depth + 1)
        }

        ActionKind.TEXT -> {
            val text = ref.extra.orEmpty()
            if (text.isEmpty() || host == null) false
            else host.insertText(text).also { if (!it) ctx.toast(R.string.toast_no_text_field) }
        }

        ActionKind.PANEL -> {
            val spec = PanelSpec.fromJson(ref.extra)
            if (spec == null || host == null) false else { host.showButtonPanel(spec); true }
        }

        ActionKind.KEYCODE -> {
            val code = ref.extra?.toIntOrNull() ?: 0
            if (KeyCodes.isMediaKey(code)) {
                dispatchMediaKey(ctx, code)
                true
            } else {
                shell.exec("input keyevent $code").ok
            }
        }
    }

    private fun openUri(ctx: ActionContext, uri: String): Boolean {
        if (uri.isBlank()) return false
        val intent = if (uri.startsWith("http://") || uri.startsWith("https://")) {
            Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        } else {
            runCatching { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) }.getOrNull()
                ?: Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        }
        val ok = ctx.start(intent)
        if (!ok) ctx.toast(R.string.toast_nothing_to_open)
        return ok
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
