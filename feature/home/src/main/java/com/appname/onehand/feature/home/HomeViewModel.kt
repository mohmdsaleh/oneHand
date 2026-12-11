package com.appname.onehand.feature.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appname.onehand.core.actions.PermissionChecker
import com.appname.onehand.core.actions.Requirement
import com.appname.onehand.core.data.SettingsRepository
import com.appname.onehand.core.model.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** One missing requirement shown in the "things need attention" card. */
enum class Attention { ACCESSIBILITY, WRITE_SETTINGS, BATTERY, NOTIFICATIONS, DND, SHIZUKU }

fun attentionItems(p: PermissionChecker.State): List<Attention> = buildList {
    if (!p.accessibility) add(Attention.ACCESSIBILITY)
    if (!p.writeSettings) add(Attention.WRITE_SETTINGS)
    if (!p.batteryUnrestricted) add(Attention.BATTERY)
    if (!p.notificationAccess) add(Attention.NOTIFICATIONS)
    if (!p.dndAccess) add(Attention.DND)
    if (p.shizukuRunning && !p.shizukuGranted) add(Attention.SHIZUKU)
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
    private val permissions: PermissionChecker,
) : ViewModel() {
    /** The settings seen through the selected handle, so the preview shows that handle's pie. */
    val settings: StateFlow<AppSettings> = repository.settings
        .map { it.view() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.settings.value.view())

    fun selectHandle(id: String) = repository.edit { it.copy(selectedHandleId = id) }
    val permissionState: StateFlow<PermissionChecker.State> = permissions.state

    fun refresh() {
        permissions.refresh()
    }

    fun setPaused(paused: Boolean) = repository.edit { it.copy(paused = paused) }

    fun fix(item: Attention) {
        when (item) {
            Attention.ACCESSIBILITY -> permissions.request(Requirement.ACCESSIBILITY)
            Attention.WRITE_SETTINGS -> permissions.request(Requirement.WRITE_SETTINGS)
            Attention.BATTERY -> runCatching { context.startActivity(permissions.batteryIntent()) }
            Attention.NOTIFICATIONS -> permissions.request(Requirement.NOTIFICATION_ACCESS)
            Attention.DND -> permissions.request(Requirement.DND_ACCESS)
            Attention.SHIZUKU -> permissions.request(Requirement.SHIZUKU)
        }
    }
}
