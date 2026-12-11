package com.appname.onehand

import android.app.Application
import com.appname.onehand.core.data.AppLog
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class OneHandApp : Application() {
    @javax.inject.Inject lateinit var autoBackup: com.appname.onehand.core.data.AutoBackup

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        autoBackup.start()
        runCatching {
            val manager = getSystemService(android.content.pm.ShortcutManager::class.java)
            manager.dynamicShortcuts = listOf(
                android.content.pm.ShortcutInfo.Builder(this, "show_pie")
                    .setShortLabel(getString(R.string.shortcut_show_pie))
                    .setLongLabel(getString(R.string.shortcut_show_pie_long))
                    .setIcon(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_tile))
                    .setIntent(
                        android.content.Intent(android.content.Intent.ACTION_VIEW)
                            .setClassName(packageName, ShowPieActivity::class.java.name),
                    )
                    .build(),
            )
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            AppLog.log("Crash", "${error.javaClass.simpleName}: ${error.message} @ ${error.stackTrace.firstOrNull()}")
            previous?.uncaughtException(thread, error)
        }
    }
}
