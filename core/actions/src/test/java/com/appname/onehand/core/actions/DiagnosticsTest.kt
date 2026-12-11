package com.appname.onehand.core.actions

import com.appname.onehand.core.model.ActionIds
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.HandleGestures
import com.appname.onehand.core.model.MacroSpec
import com.appname.onehand.core.model.PieProfile
import com.appname.onehand.core.model.SliceConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {
    private val flash = ActionRef.action(ActionIds.FLASHLIGHT)
    private val home = ActionRef.action(ActionIds.HOME)

    private fun settings(profile: PieProfile, gestures: HandleGestures = HandleGestures()): AppSettings {
        val base = AppSettings().normalized()
        return base.copy(handles = base.handles.take(1).map { it.copy(profile = profile, gestures = gestures) })
    }

    private val needs: (ActionRef) -> List<Requirement> = { if (it == flash) listOf(Requirement.WRITE_SETTINGS) else emptyList() }

    @Test
    fun reportsOnlyWhatIsMissing() {
        val s = settings(PieProfile(slices = listOf(SliceConfig("a", flash), SliceConfig("b", home)), ringButtons = emptyList(), rings = emptyList()))
        val missing = Diagnostics.issues(s, PermissionChecker.State(), needs) { true }
        assertEquals(1, missing.size)
        assertEquals(listOf(Requirement.WRITE_SETTINGS), missing.single().missing)
        assertTrue(Diagnostics.issues(s, PermissionChecker.State(writeSettings = true), needs) { true }.isEmpty())
    }

    @Test
    fun looksInsideMacrosAndHandleGestures() {
        val macro = ActionRef.macro(MacroSpec(listOf(home, flash)), "m")
        val s = settings(
            PieProfile(slices = emptyList(), ringButtons = emptyList(), rings = emptyList()),
            HandleGestures(doubleTap = macro),
        )
        val issues = Diagnostics.issues(s, PermissionChecker.State(), needs) { true }
        assertEquals(1, issues.size)
        assertTrue(issues.single().where.endsWith("double tap"))
    }

    @Test
    fun unsupportedActionsAreFlaggedAndCountsAreRanked() {
        val s = settings(PieProfile(slices = listOf(SliceConfig("a", flash), SliceConfig("b", flash)), ringButtons = emptyList(), rings = emptyList()))
        val issues = Diagnostics.issues(s, PermissionChecker.State(), needs) { false }
        assertTrue(issues.all { it.unsupported })
        assertEquals(listOf(Requirement.WRITE_SETTINGS), Diagnostics.missingOverall(issues))
    }
}
