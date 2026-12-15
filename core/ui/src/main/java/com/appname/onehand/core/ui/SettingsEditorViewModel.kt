package com.appname.onehand.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appname.onehand.core.data.SettingsRepository
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.HandleConfig
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.HandleIds
import com.appname.onehand.core.model.HandleTemplate
import com.appname.onehand.core.model.HandleTemplates
import com.appname.onehand.core.model.PieProfile
import com.appname.onehand.core.model.SliderTarget
import com.appname.onehand.core.model.Preset
import com.appname.onehand.core.model.PieThemeDefaults
import com.appname.onehand.core.model.PieThemeId
import com.appname.onehand.core.model.ThemeCustomization
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.UUID
import javax.inject.Inject

/**
 * Shared ViewModel of the screens that edit [AppSettings].
 *
 * There can be several handles and each has its own pie. The screens read and write the pie of the
 * selected handle through the flat fields of [settings], which is the settings *seen through* that
 * handle; [edit] writes the change back into that handle. Everything that is not part of a handle's
 * pie (themes of the app, haptics, mouse pad …) is shared and edited the same way.
 */
@HiltViewModel
class SettingsEditorViewModel @Inject constructor(
    private val repository: SettingsRepository,
) : ViewModel() {
    /** The settings seen through the selected handle. */
    val settings: StateFlow<AppSettings> = repository.settings
        .map { it.view() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.settings.value.view())

    /** Edits the pie of the selected handle (and any shared setting). */
    fun edit(transform: (AppSettings) -> AppSettings) = repository.edit { raw ->
        val s = raw.normalized()
        val id = s.selectedHandle?.id ?: return@edit s
        s.mergeView(id, transform(s.view(id)))
    }

    fun editTheme(theme: PieThemeId, transform: (ThemeCustomization) -> ThemeCustomization) = edit { s ->
        s.copy(themeCustomizations = s.themeCustomizations + (theme to transform(s.customization(theme))))
    }

    fun resetTheme(theme: PieThemeId) = edit { s -> s.copy(themeCustomizations = s.themeCustomizations - theme) }

    fun isThemeModified(s: AppSettings, theme: PieThemeId): Boolean =
        s.themeCustomizations[theme]?.let { it != PieThemeDefaults.forTheme(theme, s.sizeUnit) } ?: false

    // ------------------------------------------------------------------ handles

    fun selectHandle(id: String) = repository.edit { it.copy(selectedHandleId = id) }

    /** Changes the look or place of one handle (its pie is edited through [edit]). */
    fun editHandle(id: String, transform: (HandleConfig) -> HandleConfig) = repository.edit { raw ->
        raw.copy(handles = raw.handles.map { if (it.id == id) transform(it) else it })
    }

    /** Adds a handle: a copy of [from] (look and whole pie) when given, otherwise a blank one with an empty pie. */
    fun addHandle(from: String? = null, mirror: Boolean = false) = repository.edit { raw ->
        val s = raw.normalized()
        if (s.handles.size >= HandleIds.MAX_HANDLES) return@edit s
        val number = (1..HandleIds.MAX_HANDLES + 1).first { n -> s.handles.none { it.name == "Handle $n" } }
        val last = s.selectedHandle
        // No source: a blank handle with nothing in its pie, to be set up from scratch.
        val source = s.handles.firstOrNull { it.id == from } ?: run {
            val blank = HandleConfig(
                id = "", name = "", edge = last?.edge ?: Edge.RIGHT, positionPercent = last?.positionPercent ?: 55,
                profile = PieProfile(
                    slices = emptyList(), rings = emptyList(), ringButtons = emptyList(),
                    outerRingEnabled = false, slidersEnabled = false,
                    topSlider = SliderTarget.NONE, bottomSlider = SliderTarget.NONE,
                ),
            )
            blank
        }
        val copy = source.copy(
            id = "h_" + UUID.randomUUID().toString().take(8),
            name = "Handle $number",
            edge = if (mirror) (if (source.edge == Edge.LEFT) Edge.RIGHT else Edge.LEFT) else source.edge,
            positionPercent = if (mirror) source.positionPercent else (source.positionPercent + 18).let { if (it > 90) it - 60 else it }.coerceIn(10, 90),
        )
        s.copy(handles = s.handles + copy, selectedHandleId = copy.id)
    }

    /** Adds a ready-made handle (and the rings it needs) with one tap. */
    fun addHandleFromTemplate(template: HandleTemplate, name: String) = repository.edit { raw ->
        val s = raw.normalized()
        if (s.handles.size >= HandleIds.MAX_HANDLES) return@edit s
        val last = s.selectedHandle
        val pos = ((last?.positionPercent ?: 55) + 18).let { if (it > 90) it - 60 else it }.coerceIn(10, 90)
        val r = HandleTemplates.build(
            template, "h_" + UUID.randomUUID().toString().take(8), name, last?.edge ?: Edge.RIGHT, pos,
        ) { "ring_" + UUID.randomUUID().toString().take(8) }
        s.copy(handles = s.handles + r.handle, rings = s.rings + r.rings, selectedHandleId = r.handle.id)
    }

    /** Replaces the pie of handle [handleId] with the preset [presetId]. */
    fun applyPreset(handleId: String, presetId: String) = repository.edit { raw ->
        val s = raw.normalized()
        val preset = s.preset(presetId) ?: return@edit s
        s.copy(handles = s.handles.map { if (it.id == handleId) it.copy(profile = preset.profile) else it })
    }

    /** Saves the pie of handle [handleId] as a preset called [name]. */
    fun savePreset(handleId: String, name: String) = repository.edit { raw ->
        val s = raw.normalized()
        val h = s.handles.firstOrNull { it.id == handleId } ?: return@edit s
        val clean = name.trim().take(40).ifBlank { "Preset" }
        s.copy(presets = s.presets + Preset("u_" + UUID.randomUUID().toString().take(8), clean, h.profile))
    }

    fun deletePreset(id: String) = repository.edit { raw ->
        val s = raw.normalized()
        s.copy(
            presets = s.presets.filter { it.id != id },
            handles = s.handles.map { h -> h.copy(appProfiles = h.appProfiles.filterValues { it != id }) },
        )
    }

    /** Ties app [pkg] to preset [presetId] on handle [handleId]; a null preset removes the tie. */
    fun setAppPreset(handleId: String, pkg: String, presetId: String?) = editHandle(handleId) { h ->
        h.copy(appProfiles = if (presetId == null) h.appProfiles - pkg else h.appProfiles + (pkg to presetId))
    }

    fun deleteHandle(id: String) = repository.edit { raw ->
        val s = raw.normalized()
        if (s.handles.size <= 1) return@edit s
        val left = s.handles.filterNot { it.id == id }
        s.copy(handles = left, selectedHandleId = if (s.selectedHandleId == id) left.first().id else s.selectedHandleId)
    }
}
