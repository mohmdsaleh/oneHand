package com.appname.onehand.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HandlesTest {
    @Test
    fun theDefaultPieFieldsAreTheDefaultProfile() {
        assertEquals(PieProfile(), AppSettings().profile())
    }

    @Test
    fun aFreshInstallGetsARightAndALeftHandle() {
        val s = AppSettings().normalized()
        assertEquals(listOf(HandleIds.RIGHT, HandleIds.LEFT), s.handles.map { it.id })
        assertEquals(listOf(Edge.RIGHT, Edge.LEFT), s.handles.map { it.edge })
        assertTrue(s.handles.all { it.enabled })
        assertEquals(HandleIds.RIGHT, s.selectedHandle?.id)
    }

    @Test
    fun oldSettingsMigrateIntoHandlesAndKeepTheirPie() {
        val myPie = Defaults.slices.take(3)
        val old = AppSettings(
            slices = myPie, leftEdge = false, rightEdge = true, handleSameBothSides = false,
            leftHandle = HandleSideConfig(lengthDp = 80, thicknessDp = 4, positionPercent = 30),
            rightHandle = HandleSideConfig(lengthDp = 200, thicknessDp = 9, positionPercent = 70),
            handleShape = HandleShape.GLOW, handleOpacity = 33,
        )
        val s = old.normalized()
        val right = s.handles.first { it.edge == Edge.RIGHT }
        val left = s.handles.first { it.edge == Edge.LEFT }
        assertTrue(right.enabled)
        assertFalse(left.enabled)
        assertEquals(200, right.lengthDp)
        assertEquals(70, right.positionPercent)
        assertEquals(80, left.lengthDp)
        assertEquals(HandleShape.GLOW, right.shape)
        assertEquals(33, left.opacity)
        assertEquals(myPie, right.profile.slices)
        assertEquals(myPie, left.profile.slices)
    }

    @Test
    fun handlesHaveIndependentPies() {
        val s = AppSettings().normalized()
        val rightView = s.view(HandleIds.RIGHT)
        val edited = rightView.copy(
            slices = rightView.slices.take(2), pieTheme = PieThemeId.LIST, topSlider = SliderTarget.NONE, pieSizeDp = 200,
        )
        val merged = s.mergeView(HandleIds.RIGHT, edited)
        // The edited handle changed, the other one did not.
        assertEquals(2, merged.view(HandleIds.RIGHT).slices.size)
        assertEquals(PieThemeId.LIST, merged.view(HandleIds.RIGHT).pieTheme)
        assertEquals(SliderTarget.NONE, merged.view(HandleIds.RIGHT).topSlider)
        assertEquals(7, merged.view(HandleIds.LEFT).slices.size)
        assertEquals(PieThemeId.EXPRESSIVE, merged.view(HandleIds.LEFT).pieTheme)
        assertEquals(SliderTarget.BRIGHTNESS, merged.view(HandleIds.LEFT).topSlider)
        assertEquals(170, merged.view(HandleIds.LEFT).pieSizeDp)
    }

    @Test
    fun globalSettingsEditedThroughAViewApplyEverywhere() {
        val s = AppSettings().normalized()
        val edited = s.view(HandleIds.LEFT).copy(haptics = false, themeMode = ThemeMode.DARK)
        val merged = s.mergeView(HandleIds.LEFT, edited)
        assertFalse(merged.haptics)
        assertEquals(ThemeMode.DARK, merged.view(HandleIds.RIGHT).themeMode)
    }

    @Test
    fun theSelectionAlwaysPointsAtAHandleThatExists() {
        val s = AppSettings().normalized()
        val gone = s.copy(selectedHandleId = "nope").normalized()
        assertEquals(HandleIds.RIGHT, gone.selectedHandleId)
        val afterDelete = s.copy(handles = s.handles.drop(1), selectedHandleId = HandleIds.RIGHT.let { "x" }).normalized()
        assertEquals(HandleIds.LEFT, afterDelete.selectedHandleId)
        // Viewing an unknown id falls back to the first handle.
        assertEquals(s.handles[0].profile, s.view("nope").profile())
    }

    @Test
    fun anExtraHandleCopiesAPieAndThenDiffersFromIt() {
        val s = AppSettings().normalized()
        val copy = s.handles[0].copy(id = "h_extra", name = "Top", positionPercent = 20)
        val three = s.copy(handles = s.handles + copy)
        assertEquals(three.handles[0].profile, three.handles[2].profile)
        val edited = three.view("h_extra").let { it.copy(ringButtons = it.ringButtons.drop(3)) }
        val merged = three.mergeView("h_extra", edited)
        assertNotEquals(merged.handles[0].profile, merged.handles[2].profile)
        assertEquals(6, merged.handles[0].profile.ringButtons.size)
        assertEquals(3, merged.handles[2].profile.ringButtons.size)
    }

    @Test
    fun handlesSurviveJson() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; coerceInputValues = true }
        val s = AppSettings().normalized().let { it.copy(handles = it.handles + it.handles[0].copy(id = "h3", name = "Third", edge = Edge.LEFT)) }
        val back = json.decodeFromString(AppSettings.serializer(), json.encodeToString(AppSettings.serializer(), s))
        assertEquals(s, back)
    }

    @Test
    fun anOldFileWithoutHandlesStillLoads() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; coerceInputValues = true }
        val old = json.decodeFromString(AppSettings.serializer(), """{"pieTheme":"GLASS","rightEdge":false,"pauseInGames":false}""")
        assertTrue(old.handles.isEmpty())
        val s = old.normalized()
        assertEquals(PieThemeId.GLASS, s.handles[0].profile.pieTheme)
        assertFalse(s.handles.first { it.edge == Edge.RIGHT }.enabled)
        assertFalse(s.pauseInGames)
    }

    @Test
    fun damagedValuesAreClampedAndDuplicatesDropped() {
        val bad = HandleConfig(id = "x", name = "n".repeat(100), lengthDp = -5, thicknessDp = 9999, positionPercent = 400, opacity = -3)
        val s = AppSettings(
            handles = listOf(bad, bad.copy(name = "dup")), selectedHandleId = "gone",
            holdDelayMs = 99999, soundVolume = 500, slices = Defaults.slices + Defaults.slices,
        ).normalized()
        assertEquals(1, s.handles.size)
        val h = s.handles.single()
        assertEquals(40, h.name.length)
        assertEquals(5, h.lengthDp)
        assertEquals(500, h.thicknessDp)
        assertEquals(100, h.positionPercent)
        assertEquals(0, h.opacity)
        assertEquals("x", s.selectedHandleId)
        assertEquals(AppSettings.HOLD_MAX, s.holdDelayMs)
        assertEquals(100, s.soundVolume)
        assertTrue(s.slices.size <= AppSettings.MAX_SLICES)
    }

    @Test
    fun normalizingTwiceChangesNothing() {
        val once = AppSettings().normalized()
        assertEquals(once, once.normalized())
    }

    @Test
    fun anAppCanSelectAnotherPieForAHandle() {
        val s0 = AppSettings().normalized()
        val right = s0.handles.first()
        val s = s0.copy(handles = s0.handles.map { if (it.id == right.id) it.copy(appProfiles = mapOf("com.game" to BuiltinPresets.gaming.id, "com.x" to "missing")) else it })
        assertEquals(BuiltinPresets.gaming.profile.slices, s.viewFor(right.id, "com.game").slices)
        assertEquals(right.profile.slices, s.viewFor(right.id, "com.other").slices)
        assertEquals(right.profile.slices, s.viewFor(right.id, "com.x").slices)
        assertEquals(right.profile.slices, s.viewFor(right.id, null).slices)
        assertEquals(null, s.appPresetId(HandleIds.LEFT, "com.game"))
    }

    @Test
    fun userPresetsAreFoundAfterTheBuiltInOnes() {
        val mine = Preset("mine", "Mine", PieProfile(slices = emptyList()))
        val s = AppSettings(presets = listOf(mine, mine.copy(name = "dup"))).normalized()
        assertEquals(1, s.presets.size)
        assertEquals("Mine", s.preset("mine")?.name)
        assertTrue(s.preset(BuiltinPresets.camera.id) != null)
        assertTrue(BuiltinPresets.all.all { it.profile.slices.size in 1..AppSettings.MAX_SLICES })
        assertEquals(BuiltinPresets.all.size, BuiltinPresets.all.map { it.id }.toSet().size)
    }

    @Test
    fun keepOpenBelongsToEachHandleAndOldGlobalSwitchIsCopiedOnce() {
        val old = AppSettings(stickyMode = true, closePieAfterAction = true).normalized()
        assertTrue(old.handles.all { it.profile.stickyMode && it.profile.closePieAfterAction })
        assertEquals(AppSettings.SCHEMA, old.schemaVersion)

        val edited = old.view(HandleIds.LEFT).copy(stickyMode = false)
        val merged = old.mergeView(HandleIds.LEFT, edited).normalized()
        assertFalse(merged.view(HandleIds.LEFT).stickyMode)
        assertTrue(merged.view(HandleIds.RIGHT).stickyMode)
        // Normalizing again must not copy the flat value back over the handle that was turned off.
        assertFalse(merged.normalized().view(HandleIds.LEFT).stickyMode)
    }
}
