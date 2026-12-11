package com.appname.onehand.core.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Exports and imports every setting, slice and ring as one JSON document through SAF. */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
) {
    suspend fun export(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val text = SettingsJson.encodePretty(repository.settings.value)
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
                ?: error("Cannot open file")
            AppLog.log("Backup", "Exported settings")
        }
    }

    suspend fun import(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: error("Cannot open file")
            val parsed = SettingsJson.decodeOrNull(text) ?: error("Not a valid backup")
            repository.replaceAll(parsed.copy(onboardingDone = true))
            AppLog.log("Backup", "Restored settings")
        }
    }
}
