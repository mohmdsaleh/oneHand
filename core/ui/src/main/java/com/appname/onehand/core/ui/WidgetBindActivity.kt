package com.appname.onehand.core.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle

/** Invisible screen that binds an app widget for a grid: the system asks permission only for a caller that waits for a result. */
class WidgetBindActivity : Activity() {
    private var widgetId = -1

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val provider = intent.getParcelableExtra<ComponentName>(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER)
        if (widgetId < 0 || provider == null) { finish(); return }
        if (AppWidgetsHost.bind(this, widgetId, provider)) { configureOrFinish(); return }
        runCatching {
            startActivityForResult(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider),
                REQ_BIND,
            )
        }.onFailure { finish() }
    }

    private fun configureOrFinish() {
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
        if (info?.configure == null) { finish(); return }
        runCatching { AppWidgetsHost.host(this).startAppWidgetConfigureActivityForResult(this, widgetId, 0, REQ_CONFIG, null) }
            .onFailure { finish() }
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_BIND && resultCode == RESULT_OK) configureOrFinish() else finish()
    }

    private companion object {
        const val REQ_BIND = 1
        const val REQ_CONFIG = 2
    }
}
