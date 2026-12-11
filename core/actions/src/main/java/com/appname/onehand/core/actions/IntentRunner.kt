package com.appname.onehand.core.actions

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.model.ExtraType
import com.appname.onehand.core.model.IntentSpec
import com.appname.onehand.core.model.IntentTarget

/** Builds and delivers the intents of the custom intent editor. */
object IntentRunner {
    /** Builds the intent, or null with the reason in [error] when the spec can't be turned into one. */
    fun build(spec: IntentSpec): Result<Intent> = runCatching {
        val intent = if (spec.rawUri.isNotBlank()) {
            Intent.parseUri(spec.rawUri.trim(), Intent.URI_INTENT_SCHEME or Intent.URI_ANDROID_APP_SCHEME)
        } else {
            Intent()
        }
        if (spec.action.isNotBlank()) intent.action = spec.action.trim()
        else if (intent.action == null && spec.data.isNotBlank()) intent.action = Intent.ACTION_VIEW

        val data = spec.data.trim().takeIf { it.isNotEmpty() }?.let { Uri.parse(it) }
        val mime = spec.mimeType.trim().takeIf { it.isNotEmpty() }
        when {
            data != null && mime != null -> intent.setDataAndType(data, mime)
            data != null -> intent.data = data
            mime != null -> intent.type = mime
        }
        if (spec.packageName.isNotBlank() && spec.className.isNotBlank()) {
            intent.component = ComponentName(spec.packageName.trim(), spec.className.trim())
        } else if (spec.packageName.isNotBlank()) {
            intent.setPackage(spec.packageName.trim())
        }
        spec.categories.map { it.trim() }.filter { it.isNotEmpty() }.forEach { intent.addCategory(it) }
        spec.extras.filter { it.key.isNotBlank() }.forEach { x ->
            val k = x.key.trim()
            when (x.type) {
                ExtraType.STRING -> intent.putExtra(k, x.value)
                ExtraType.INT -> intent.putExtra(k, x.value.trim().toInt())
                ExtraType.LONG -> intent.putExtra(k, x.value.trim().toLong())
                ExtraType.FLOAT -> intent.putExtra(k, x.value.trim().toFloat())
                ExtraType.DOUBLE -> intent.putExtra(k, x.value.trim().toDouble())
                ExtraType.BOOLEAN -> intent.putExtra(k, x.value.trim().equals("true", true))
            }
        }
        require(intent.action != null || intent.component != null || intent.`package` != null || intent.data != null) {
            "Add an action, a link or an app"
        }
        intent
    }

    fun run(ctx: ActionContext, spec: IntentSpec): Boolean = run(ctx.context, spec) { ctx.toast(it) }

    fun run(context: Context, spec: IntentSpec, onError: (String) -> Unit = {}): Boolean {
        val intent = build(spec).getOrElse {
            onError(it.message ?: "Invalid intent")
            return false
        }
        return runCatching {
            when (spec.target) {
                IntentTarget.ACTIVITY -> {
                    if (spec.newTask) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }

                IntentTarget.BROADCAST -> context.sendBroadcast(intent)
                IntentTarget.SERVICE -> context.startService(intent)
                IntentTarget.FOREGROUND_SERVICE ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent) else context.startService(intent)
            }
            true
        }.getOrElse {
            AppLog.log("Intent", "${spec.target} failed: ${it.message}")
            onError(it.message ?: "Failed")
            false
        }
    }
}
