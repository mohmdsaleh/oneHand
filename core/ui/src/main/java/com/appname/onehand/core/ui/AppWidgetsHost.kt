package com.appname.onehand.core.ui

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Hosts Android app widgets inside grids: hands out widget ids, binds them to their providers and keeps them updating. */
object AppWidgetsHost {
    private const val HOST_ID = 4711
    private var host: AppWidgetHost? = null
    private var users = 0

    fun host(context: Context): AppWidgetHost =
        host ?: AppWidgetHost(context.applicationContext, HOST_ID).also { host = it }

    /** Starts delivering widget updates while a grid that shows widgets is on screen. */
    fun acquire(context: Context) {
        val h = host(context)
        if (users++ == 0) runCatching { h.startListening() }
    }

    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) runCatching { host?.stopListening() }
    }

    fun providers(context: Context): List<AppWidgetProviderInfo> =
        AppWidgetManager.getInstance(context).installedProviders.orEmpty()

    fun allocate(context: Context): Int = host(context).allocateAppWidgetId()

    fun delete(context: Context, widgetId: Int) { runCatching { host(context).deleteAppWidgetId(widgetId) } }

    /** True when the widget could be bound at once; otherwise the user has to allow it (see [bindIntent]). */
    fun bind(context: Context, widgetId: Int, provider: ComponentName): Boolean =
        runCatching { AppWidgetManager.getInstance(context).bindAppWidgetIdIfAllowed(widgetId, provider) }.getOrDefault(false)

    /**
     * Starts the whole add-a-widget flow in a small invisible screen: it binds the widget (asking the user to allow it the first time)
     * and runs the widget's own setup screen if it has one. The system's allow screen only appears when it is started for a result,
     * which a service or a plain startActivity cannot do.
     */
    fun bindFlow(context: Context, widgetId: Int, provider: ComponentName): Intent =
        Intent(context, WidgetBindActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The system's "allow this app to create widgets" screen. */
    fun bindIntent(widgetId: Int, provider: ComponentName): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The widget's own setup screen, for widgets that have one. */
    fun configureIntent(info: AppWidgetProviderInfo, widgetId: Int): Intent? =
        info.configure?.let {
            Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setComponent(it)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
