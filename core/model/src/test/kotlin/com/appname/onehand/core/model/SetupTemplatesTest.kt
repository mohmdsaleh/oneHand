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

    @Test
    fun theSelectionBoxCanBeMovedAndResizedFromItsHandles() {
        val box = SelBox(100f, 100f, 300f, 400f)
        assertEquals(BoxGrab.TL, SelectionBox.grab(box, 105f, 95f, 30f))
        assertEquals(BoxGrab.R, SelectionBox.grab(box, 305f, 250f, 30f))
        assertEquals(BoxGrab.MOVE, SelectionBox.grab(box, 200f, 250f, 30f))
        assertEquals(BoxGrab.NONE, SelectionBox.grab(box, 600f, 900f, 30f))
        val grown = SelectionBox.drag(box, BoxGrab.BR, 50f, 40f, 1000f, 2000f, 48f)
        assertEquals(SelBox(100f, 100f, 350f, 440f), grown)
        val tiny = SelectionBox.drag(box, BoxGrab.R, -500f, 0f, 1000f, 2000f, 48f)
        assertEquals(148f, tiny.r)
        val moved = SelectionBox.drag(box, BoxGrab.MOVE, 5000f, -5000f, 1000f, 2000f, 48f)
        assertEquals(SelBox(800f, 0f, 1000f, 300f), moved)
    }

    @Test
    fun linksMailsPhonesCodesAndNumbersAreFoundInScreenText() {
        val f = OcrFind.find("Your code is 482913. Call +966 50 123 4567 or mail me@site.com, see https://example.com/a. Total 1,250.50 SAR, qty ٣٤")
        assertEquals("https://example.com/a", f.first { it.kind == FoundKind.LINK }.value)
        assertEquals("me@site.com", f.first { it.kind == FoundKind.EMAIL }.value)
        assertEquals(true, f.any { it.kind == FoundKind.PHONE && it.value.contains("123") })
        assertEquals("482913", f.first { it.kind == FoundKind.CODE }.value)
        val numbers = f.filter { it.kind == FoundKind.NUMBER }.map { it.value }
        assertEquals(true, "1,250.50" in numbers && "34" in numbers)
        assertEquals(emptyList<Found>(), OcrFind.find("   "))
    }
}
