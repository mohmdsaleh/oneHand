package com.appname.onehand.feature.settings

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appname.onehand.core.actions.ComponentNames
import com.appname.onehand.core.actions.PermissionChecker
import com.appname.onehand.core.actions.Requirement
import com.appname.onehand.core.actions.SystemControls
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.data.BackupManager
import com.appname.onehand.core.data.ServiceStatus
import com.appname.onehand.core.data.SettingsRepository
import com.appname.onehand.core.model.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
    private val backup: BackupManager,
    private val permissions: PermissionChecker,
    private val controls: SystemControls,
    private val autoBackup: com.appname.onehand.core.data.AutoBackup,
    private val resolver: com.appname.onehand.core.actions.ActionResolver,
    private val shizuku: com.appname.onehand.core.actions.ShizukuShell,
) : ViewModel() {
    val settings: StateFlow<AppSettings> = repository.settings
    val permissionState: StateFlow<PermissionChecker.State> = permissions.state
    val status: StateFlow<ServiceStatus.State> = ServiceStatus.state
    val log: StateFlow<List<String>> = AppLog.entries

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val messages: SharedFlow<Int> = _messages

    fun edit(transform: (AppSettings) -> AppSettings) = repository.edit(transform)

    /** Hides (or restores) the Android system's own notification channels, through Shizuku. Tells the person what happened. */
    /** Lets the notification panel read SMS and codes that Android 15+ hides from listeners. */
    fun allowSensitive() {
        viewModelScope.launch {
            val ok = shizuku.allowSensitiveNotifications(context.packageName)
            android.widget.Toast.makeText(context, context.getString(if (ok) R.string.notif_sens_done else R.string.notif_sens_failed), android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun silenceSystemNotices(hide: Boolean) {
        viewModelScope.launch {
            val n = shizuku.setChannelImportance(if (hide) 0 else 2)
            val msg = when {
                n > 0 -> context.getString(R.string.notif_sys_done, n)
                n == 0 -> context.getString(R.string.notif_sys_nothing)
                n == -1 -> context.getString(R.string.notif_sys_no_shizuku)
                else -> context.getString(R.string.notif_sys_failed)
            }
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun refresh() {
        permissions.refresh()
    }

    /** The settings as JSON text, for sharing. */
    fun settingsJson(): String = com.appname.onehand.core.data.SettingsJson.encodePretty(repository.settings.value)

    fun export(uri: Uri) = viewModelScope.launch {
        _messages.emit(if (backup.export(uri).isSuccess) R.string.backup_saved else R.string.backup_failed)
    }

    fun import(uri: Uri) = viewModelScope.launch {
        _messages.emit(if (backup.import(uri).isSuccess) R.string.backup_restored else R.string.backup_invalid)
    }

    /** Back to the factory pie and look; the app stays set up (no onboarding again). */
    fun resetAll() = repository.edit { AppSettings(onboardingDone = true) }

    fun diagnose(settings: AppSettings, state: PermissionChecker.State) =
        com.appname.onehand.core.actions.Diagnostics.issues(
            settings, state,
            requirementsOf = { resolver.resolve(it).requirements },
            supported = { resolver.resolve(it).supported },
        )

    fun titleOf(ref: com.appname.onehand.core.model.ActionRef): String = resolver.resolve(ref).title

    fun request(r: Requirement): Boolean = permissions.request(r)

    val autoBackupFolder: StateFlow<String?> = autoBackup.folder
    val autoBackupOk: StateFlow<Boolean?> = autoBackup.lastResult

    fun setAutoBackupFolder(uri: Uri?) = autoBackup.setFolder(uri)

    fun restoreFromFolder() = viewModelScope.launch {
        _messages.emit(if (autoBackup.restore()) R.string.backup_restored else R.string.backup_folder_none)
    }

    fun batteryIntent() = permissions.batteryIntent()

    fun clearLog() = AppLog.clear()

    /**
     * Soft restart rebuilds every overlay window. With WRITE_SECURE_SETTINGS we can also toggle
     * the accessibility service off and on, which is a real restart.
     */
    fun restartService() = viewModelScope.launch {
        ServiceStatus.send(ServiceStatus.Command.RESTART_OVERLAYS)
        if (!controls.hasSecureSettings()) {
            _messages.emit(R.string.restart_soft)
            return@launch
        }
        val me = ComponentName(context.packageName, ComponentNames.ACCESSIBILITY_SERVICE).flattenToString()
        val cr = context.contentResolver
        val current = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val others = current.split(':').filter { it.isNotBlank() && it != me }
        runCatching {
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, others.joinToString(":"))
            delay(700)
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, (others + me).joinToString(":"))
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        }.onSuccess {
            AppLog.log("Reliability", "Service restarted")
            _messages.emit(R.string.restart_hard)
        }.onFailure { _messages.emit(R.string.restart_soft) }
    }
}
