package com.appname.onehand.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.appname.onehand.core.model.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

/**
 * Single source of truth for every setting. Both the Compose UI and the accessibility service
 * observe [settings], so a change on any screen reaches the real edge handles instantly.
 */
@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val key = stringPreferencesKey("settings_json")
    private val _loaded = MutableStateFlow(false)

    /** True after the first value was read from disk. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    val settings: StateFlow<AppSettings> = context.settingsStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs -> decode(prefs[key]) }
        .onEach { _loaded.value = true }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings().normalized())

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsStore.edit { prefs ->
            val current = decode(prefs[key])
            prefs[key] = SettingsJson.encode(transform(current).normalized())
        }
    }

    /** Fire-and-forget variant for UI callbacks. */
    fun edit(transform: (AppSettings) -> AppSettings) {
        scope.launch { update(transform) }
    }

    suspend fun replaceAll(settings: AppSettings) {
        context.settingsStore.edit { it[key] = SettingsJson.encode(settings.normalized()) }
    }

    private fun decode(raw: String?): AppSettings =
        (if (raw.isNullOrBlank()) AppSettings() else SettingsJson.decodeOrNull(raw) ?: AppSettings()).normalized()
}

object SettingsJson {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        prettyPrint = false
    }
    private val pretty = Json(json) { prettyPrint = true }

    fun encode(settings: AppSettings): String = json.encodeToString(AppSettings.serializer(), settings)
    fun encodePretty(settings: AppSettings): String = pretty.encodeToString(AppSettings.serializer(), settings)
    fun decodeOrNull(raw: String): AppSettings? =
        runCatching { json.decodeFromString(AppSettings.serializer(), raw) }.getOrNull()
}
