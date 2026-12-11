package com.appname.onehand.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.appname.onehand.core.actions.ActionExecutor
import com.appname.onehand.core.actions.ActionRegistry
import com.appname.onehand.core.actions.ActionResolver
import com.appname.onehand.core.actions.Feedback
import com.appname.onehand.core.actions.InstalledApps
import com.appname.onehand.core.actions.PermissionChecker
import com.appname.onehand.core.actions.ShizukuShell
import com.appname.onehand.core.actions.SystemControls
import com.appname.onehand.core.data.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** Singletons reachable from composables that have no ViewModel (previews, pickers). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface UiDeps {
    fun resolver(): ActionResolver
    fun registry(): ActionRegistry
    fun controls(): SystemControls
    fun apps(): InstalledApps
    fun recents(): com.appname.onehand.core.actions.RecentApps
    fun permissions(): PermissionChecker
    fun feedback(): Feedback
    fun executor(): ActionExecutor
    fun shell(): ShizukuShell
    fun settingsRepository(): SettingsRepository
}

@Composable
fun rememberUiDeps(): UiDeps {
    val app = LocalContext.current.applicationContext
    return remember(app) { EntryPointAccessors.fromApplication(app, UiDeps::class.java) }
}
