package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTemplatesTest {
    @Test
    fun listPresetsChangeOnlyTheListLook() {
        val base = ThemeCustomization(listWidthDp = 200, holePercent = 50)
        val pills = ListPresets.apply(base, ListPreset.PILLS)
        assertEquals(50, pills.holePercent)
        assertTrue(pills.cornerDp >= 40 && pills.listIconTile)
        assertTrue(ListPresets.apply(base, ListPreset.COMPACT).listHeightDp < ListPresets.apply(base, ListPreset.CARDS).listHeightDp)
    }

    @Test
    fun aGridRingDoesNotFanOutAroundThePie() {
        assertTrue(RingConfig("r", "R", emptyList()).fans)
        assertEquals(false, RingConfig("r", "R", emptyList(), look = RingLook.GRID).fans)
    }

    @Test
    fun swapTradesCapsAndFirstCtrl() {
        val swapped = KeyboardLayout.swapCapsCtrl(KeyboardLayout.rows).flatten()
        assertEquals(1, swapped.count { it.code == Keys.CAPS_LOCK })
        assertTrue(swapped.any { it.mod == Mod.CTRL })
        assertEquals(KeyboardLayout.rows.flatten().size, swapped.size)
    }

    @Test
    fun dexTurnsOnFloatingWindowsAndTheFullKeyboard() {
        val s = SetupTemplates.apply(AppSettings(), SetupTemplate.DEX)
        assertTrue(s.floatingWindows)
        assertEquals(KbMode.FULL, s.keyboardMode)
        assertTrue(s.notificationPrefs.dockSide)
    }

    @Test
    fun oneHandUsesThePhoneKeyboardAndABottomToolbar() {
        val s = SetupTemplates.apply(AppSettings(floatingWindows = true), SetupTemplate.ONE_HAND)
        assertEquals(KbMode.COMPACT, s.keyboardMode)
        assertTrue(s.notificationPrefs.toolbarBottom)
        assertEquals(false, s.floatingWindows)
    }

    @Test
    fun buttonColorsAreStableAndOwnColorWins() {
        val a = ActionRef.app("com.a", "A", "A")
        assertEquals(ActionTint.auto(a), ActionTint.auto(a))
        assertEquals(0L, ActionTint.pick(0L, a, false))
        assertEquals(0xFF112233L, ActionTint.pick(0xFF112233L, a, true))
        assertTrue(ActionTint.pick(0L, a, true) in ActionTint.palette)
    }

    @Test
    fun recognisedTextIsTidiedAndSplitIntoLines() {
        assertEquals("a\n\nb", OcrText.clean("a  \r\n\n\n\nb\n"))
        assertEquals(listOf("مرحبا", "hello"), OcrText.lines("مرحبا\n\n  hello \n"))
        assertEquals(null, OcrText.region(1000, 2000, 0.1f, 0.1f, 0.1f, 0.5f))
        val r = OcrText.region(1000, 2000, 0.5f, 0.5f, 0.1f, 0.2f)!!
        assertEquals(listOf(100, 400, 400, 600), r.toList())
    }
}
