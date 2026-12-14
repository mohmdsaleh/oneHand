package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTemplatesTest {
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
}
