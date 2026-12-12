package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTest {
    @Test
    fun modifierTapsArmLockAndClearWithoutSendingAnything() {
        val e = KeyboardEngine()
        assertTrue(e.tapModifier(Mod.CTRL, 1000).isEmpty())
        assertEquals(ModState.ONCE, e.state(Mod.CTRL))
        assertEquals(Mod.CTRL.meta, e.meta)
        // A quick second tap locks.
        e.tapModifier(Mod.CTRL, 1200)
        assertEquals(ModState.LOCKED, e.state(Mod.CTRL))
        e.tapModifier(Mod.CTRL, 5000)
        assertEquals(ModState.OFF, e.state(Mod.CTRL))
        assertEquals(0, e.meta)
        // A slow second tap just cancels the armed key.
        e.tapModifier(Mod.SHIFT, 1000); e.tapModifier(Mod.SHIFT, 3000)
        assertEquals(ModState.OFF, e.state(Mod.SHIFT))
    }

    @Test
    fun anArmedModifierIsPressedOnlyAroundTheKey() {
        val e = KeyboardEngine()
        e.tapModifier(Mod.CTRL, 0)
        e.tapModifier(Mod.SHIFT, 0)
        val c = Keys.letter('c')
        val down = e.keyDown(c)
        assertEquals(listOf(Keys.CTRL_LEFT, Keys.SHIFT_LEFT, c), down.map { it.keyCode })
        assertTrue(down.all { it.down })
        assertEquals(Mod.CTRL.meta or Mod.SHIFT.meta, down.last().meta)
        // Auto-repeat does not press the modifiers again.
        assertEquals(1, e.keyDown(c, 1).size)
        val up = e.keyUp(c)
        assertEquals(KeyCommand(c, false, Mod.CTRL.meta or Mod.SHIFT.meta), up.first())
        assertEquals(setOf(Keys.CTRL_LEFT, Keys.SHIFT_LEFT), up.drop(1).map { it.keyCode }.toSet())
        assertTrue(up.drop(1).none { it.down })
        assertEquals(0, e.meta)
    }

    @Test
    fun aLockedModifierStaysArmedButIsReleasedAfterEachKey() {
        val e = KeyboardEngine()
        e.tapModifier(Mod.ALT, 0); e.tapModifier(Mod.ALT, 100)
        assertEquals(ModState.LOCKED, e.state(Mod.ALT))
        assertEquals(listOf(Keys.ALT_LEFT, Keys.TAB), e.keyDown(Keys.TAB).map { it.keyCode })
        assertEquals(listOf(Keys.TAB, Keys.ALT_LEFT), e.keyUp(Keys.TAB).map { it.keyCode })
        assertEquals(ModState.LOCKED, e.state(Mod.ALT))
        // Nothing is left pressed when it closes.
        assertTrue(e.releaseAll().isEmpty())
        assertEquals(ModState.OFF, e.state(Mod.ALT))
    }

    @Test
    fun typedTextUsesUpOneShotModifiers() {
        val e = KeyboardEngine()
        e.tapModifier(Mod.SHIFT, 0)
        e.textTyped()
        assertEquals(0, e.meta)
    }

    @Test
    fun aComboPressesAndReleasesTheChord() {
        val e = KeyboardEngine()
        val out = e.combo(KeyBoardCombos.copy)
        assertEquals(
            listOf(
                KeyCommand(Keys.CTRL_LEFT, true, Mod.CTRL.meta), KeyCommand(Keys.letter('c'), true, Mod.CTRL.meta),
                KeyCommand(Keys.letter('c'), false, Mod.CTRL.meta), KeyCommand(Keys.CTRL_LEFT, false, 0),
            ),
            out,
        )
        assertEquals(0, e.meta)
    }

    @Test
    fun keyCodesMatchAndroid() {
        assertEquals(29, Keys.letter('a')); assertEquals(54, Keys.letter('z')); assertEquals(8, Keys.digit(1)); assertEquals(142, Keys.function(12))
        assertTrue(KeyboardLayout.rows.all { r -> r.sumOf { it.weight.toDouble() } in 12.0..16.0 })
    }

    @Test
    fun layoutsAreFilledAndArabicKeysKeepTheirPhysicalCode() {
        KbLayoutId.entries.forEach { id ->
            for (compact in listOf(false, true)) {
                val rows = KeyboardLayout.rowsFor(id, compact)
                assertTrue("$id compact=$compact", rows.size == 5 && rows.all { r -> r.sumOf { it.weight.toDouble() } in 8.0..16.0 })
            }
        }
        val ar = KeyboardLayout.arabicRows.flatten()
        assertEquals(Keys.letter('q'), ar.first { it.text == "ض" }.code)
        assertEquals("َ", ar.first { it.text == "ض" }.shiftedText)
        assertTrue(ar.count { it.text != null } >= 28)
        assertTrue(KeyboardLayout.numericRows.flatten().any { it.text == "%" })
    }

    @Test
    fun hardwareShortcutsNeedAModifierAndMatchExactly() {
        val ctrlSpace = KeyShortcut("1", Keys.SPACE, ctrl = true, action = ActionRef(ActionKind.ACTION, "home"))
        assertTrue(KeyShortcuts.isValid(ctrlSpace))
        assertTrue(!KeyShortcuts.isValid(KeyShortcut("2", Keys.letter('a'))))
        assertTrue(KeyShortcuts.isValid(KeyShortcut("3", Keys.function(5))))
        assertEquals(ctrlSpace, KeyShortcuts.find(listOf(ctrlSpace), Keys.SPACE, 0x1000 or 0x2000))
        assertEquals(null, KeyShortcuts.find(listOf(ctrlSpace), Keys.SPACE, 0x1000 or 0x1))
        assertEquals(null, KeyShortcuts.find(listOf(ctrlSpace), Keys.SPACE, 0))
        assertEquals("Ctrl+Space", ctrlSpace.label)
    }

    @Test
    fun inputProfilesApplyPerApp() {
        val s = AppSettings(
            mouseSpeedPercent = 100,
            inputProfiles = listOf(InputProfile("g", "Games", mouseSpeedPercent = 200, keyboardLayout = KbLayoutId.NUM)),
            inputProfileByApp = mapOf("com.game" to "g", "com.gone" to "missing"),
        ).normalized()
        assertEquals(200, s.inputFor("com.game").speedPercent)
        assertEquals(KbLayoutId.NUM, s.inputFor("com.game").layout)
        assertEquals(100, s.inputFor("com.other").speedPercent)
        assertTrue("com.gone" !in s.inputProfileByApp)
    }

    @Test
    fun windowsAreKeptOnScreenAndHandleLayoutsFallBack() {
        val r = WindowRect(5000, -50, 10, 10).clamp(1920, 1080, 200, 150)
        assertTrue(r.x <= 1920 - 64 && r.y >= 0 && r.w == 200 && r.h == 150)
        assertEquals(WindowRect(1, 2, 3, 4), WindowRect.decode(WindowRect(1, 2, 3, 4).encode()))
        val h = HandleConfig("a", "A", positionPercent = 40, layouts = mapOf(DisplayKey.of(1920, 1080) to HandleLayout(70, 300, 10)))
        assertEquals(70, h.layoutFor("1920x1080").positionPercent)
        assertEquals(40, h.layoutFor("1280x720").positionPercent)
    }

    private object KeyBoardCombos { val copy = KeyboardLayout.shortcuts.first { it.label == "Copy" } }

    @Test
    fun withoutShizukuKeysFallBackToTextAndEdits() {
        val q = KeyboardLayout.rows[1].first { it.label == "q" }
        assertEquals("q", KeyEdits.charFor(q, false)); assertEquals("Q", KeyEdits.charFor(q, true))
        val one = KeyboardLayout.rows[0].first { it.label == "1" }
        assertEquals("!", KeyEdits.charFor(one, true))
        val space = KeyboardLayout.rows[4].first { it.label == "Space" }
        assertEquals(" ", KeyEdits.charFor(space, false))
        assertEquals(null, KeyEdits.charFor(KeyboardLayout.functionRow.first { it.label == "F1" }, false))
        assertEquals("ض", KeyEdits.charFor(KeyboardLayout.arabicRows.flatten().first { it.text == "ض" }, false))
        assertEquals(TextEdit.BACKSPACE, KeyEdits.forCode(Keys.DEL)); assertEquals(TextEdit.ENTER, KeyEdits.forCode(Keys.ENTER))
        assertEquals(null, KeyEdits.forCode(Keys.letter('a')))
    }

    @Test
    fun compactLayoutsHaveAPageSwitchAndNoStrayKeys() {
        val en = KeyboardLayout.compactEn.flatten()
        assertTrue(en.any { it.special == KeySpecial.PAGE_NUM } && en.any { it.special == KeySpecial.PAGE_AR })
        assertTrue(KeyboardLayout.compactAr.flatten().any { it.special == KeySpecial.PAGE_EN })
        assertTrue(KeyboardLayout.numericRows.flatten().any { it.special == KeySpecial.PAGE_EN })
        assertTrue(KeyboardLayout.emojiRows.flatten().any { it.special == KeySpecial.PAGE_EN })
        // Every real key has a key code; only switches and gaps use -1.
        KbLayoutId.entries.forEach { id -> KeyboardLayout.rowsFor(id, true).flatten().forEach { assertTrue(it.special != null || it.code > 0) } }
    }

    @Test
    fun aQuickTapOnAModifierArmsItAtOnceAndTwoQuickTapsLockIt() {
        val e = KeyboardEngine()
        assertTrue(e.modifierDown(Mod.SHIFT, 1000).isEmpty())
        // Armed the moment the finger lands: the next key already carries it.
        assertEquals(Mod.SHIFT.meta, e.meta)
        e.modifierUp(Mod.SHIFT, 1080)
        assertEquals(ModState.ONCE, e.state(Mod.SHIFT))
        e.modifierDown(Mod.SHIFT, 1250); e.modifierUp(Mod.SHIFT, 1320)
        assertEquals(ModState.LOCKED, e.state(Mod.SHIFT))
        e.modifierDown(Mod.SHIFT, 3000); e.modifierUp(Mod.SHIFT, 3060)
        assertEquals(ModState.OFF, e.state(Mod.SHIFT))
    }

    @Test
    fun holdingAModifierKeepsItForSeveralKeysAndEndsWhenTheFingerLifts() {
        val e = KeyboardEngine()
        e.modifierDown(Mod.SHIFT, 0)
        val a = Keys.letter('a')
        // Shift goes down with the first key and stays down while the finger is on it, like a physical key.
        assertEquals(listOf(Keys.SHIFT_LEFT, a), e.keyDown(a).map { it.keyCode })
        assertEquals(listOf(a), e.keyUp(a).map { it.keyCode })
        repeat(2) {
            assertEquals(listOf(a), e.keyDown(a).map { it.keyCode })
            assertEquals(listOf(a), e.keyUp(a).map { it.keyCode })
            assertEquals(ModState.ONCE, e.state(Mod.SHIFT))
        }
        assertEquals(listOf(KeyCommand(Keys.SHIFT_LEFT, false, 0)), e.modifierUp(Mod.SHIFT, 1500))
        assertEquals(ModState.OFF, e.state(Mod.SHIFT))
        assertEquals(0, e.meta)
    }

    @Test
    fun aLongHoldPressesTheRealKeyAndReleasesItOnLift() {
        val e = KeyboardEngine()
        e.modifierDown(Mod.ALT, 0)
        val down = e.modifierHold(Mod.ALT)
        assertEquals(listOf(KeyCommand(Keys.ALT_LEFT, true, Mod.ALT.meta)), down)
        // Tab while Alt is held: Alt is not pressed again and not let go afterwards.
        assertEquals(listOf(Keys.TAB), e.keyDown(Keys.TAB).map { it.keyCode })
        assertEquals(listOf(Keys.TAB), e.keyUp(Keys.TAB).map { it.keyCode })
        assertEquals(listOf(KeyCommand(Keys.ALT_LEFT, false, 0)), e.modifierUp(Mod.ALT, 900))
        assertEquals(ModState.OFF, e.state(Mod.ALT))
    }

    @Test
    fun aHoldThatEndsBeforeTheTimerDoesNotPressAnything() {
        val e = KeyboardEngine()
        e.modifierDown(Mod.CTRL, 0)
        assertTrue(e.modifierUp(Mod.CTRL, 100).isEmpty())
        // A late hold timer for a finger that is gone does nothing.
        assertTrue(e.modifierHold(Mod.CTRL).isEmpty())
    }

    @Test
    fun capsLockLocksShiftWithoutKeyEvents() {
        val e = KeyboardEngine()
        e.toggleLock(Mod.SHIFT)
        assertEquals(ModState.LOCKED, e.state(Mod.SHIFT))
        e.toggleLock(Mod.SHIFT)
        assertEquals(ModState.OFF, e.state(Mod.SHIFT))
    }

    @Test
    fun everyLayoutHasEscAndDelete() {
        for (compact in listOf(true, false)) {
            val keys = KeyboardLayout.rowsFor(KbLayoutId.EN, compact).flatten()
            assertTrue(keys.any { it.code == Keys.ESCAPE })
            assertTrue(keys.any { it.code == Keys.FORWARD_DEL })
            assertTrue(keys.any { it.code == Keys.DEL })
        }
        val ar = KeyboardLayout.rowsFor(KbLayoutId.AR, false).flatten()
        assertTrue(ar.any { it.code == Keys.ESCAPE } && ar.any { it.code == Keys.FORWARD_DEL })
    }
}
