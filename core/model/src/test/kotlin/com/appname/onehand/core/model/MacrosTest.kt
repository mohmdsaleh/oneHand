package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MacrosTest {
    @Test
    fun macroRoundTripsAndDropsEmptyStepsAndCapsLength() {
        val steps = List(20) { ActionRef.action(ActionIds.HOME) } + ActionRef.None
        val spec = MacroSpec(steps, delayMs = 99999)
        val back = MacroSpec.fromJson(spec.toJson())!!
        assertEquals(MacroSpec.MAX_DELAY_MS, back.delayMs)
        assertEquals(MacroSpec.MAX_STEPS, back.runnable().size)
        assertNull(MacroSpec.fromJson("nonsense"))
        assertNull(MacroSpec.fromJson(null))
    }

    @Test
    fun macroActionRefCarriesItsSpec() {
        val ref = ActionRef.macro(MacroSpec(listOf(ActionRef.action(ActionIds.BACK))), "Go")
        assertEquals(ActionKind.MACRO, ref.kind)
        assertEquals(1, MacroSpec.fromJson(ref.extra)!!.steps.size)
    }

    @Test
    fun timeRangeWrapsPastMidnight() {
        val night = Condition(ConditionType.TIME_RANGE, from = 22 * 60, to = 7 * 60)
        assertTrue(night.evaluate(ConditionEnv(minutesOfDay = 23 * 60)))
        assertTrue(night.evaluate(ConditionEnv(minutesOfDay = 3 * 60)))
        assertFalse(night.evaluate(ConditionEnv(minutesOfDay = 12 * 60)))
        assertFalse(night.evaluate(ConditionEnv(minutesOfDay = 7 * 60)))
        val day = Condition(ConditionType.TIME_RANGE, from = 8 * 60, to = 17 * 60)
        assertTrue(day.evaluate(ConditionEnv(minutesOfDay = 8 * 60)))
        assertFalse(day.evaluate(ConditionEnv(minutesOfDay = 17 * 60)))
    }

    @Test
    fun negateAndAppConditions() {
        assertTrue(Condition(ConditionType.CHARGING).evaluate(ConditionEnv(charging = true)))
        assertTrue(Condition(ConditionType.CHARGING, negate = true).evaluate(ConditionEnv(charging = false)))
        val app = Condition(ConditionType.APP_IN_FRONT, value = "com.a")
        assertTrue(app.evaluate(ConditionEnv(foregroundPackage = "com.a")))
        assertFalse(app.evaluate(ConditionEnv(foregroundPackage = "com.b")))
        assertFalse(Condition(ConditionType.APP_IN_FRONT).evaluate(ConditionEnv(foregroundPackage = null)))
    }

    @Test
    fun conditionalPicksTheRightBranch() {
        val a = ActionRef.action(ActionIds.MUTE)
        val b = ActionRef.action(ActionIds.FLASHLIGHT)
        val spec = ConditionalSpec(Condition(ConditionType.LANDSCAPE), a, b)
        assertEquals(a, spec.pick(ConditionEnv(landscape = true)))
        assertEquals(b, spec.pick(ConditionEnv(landscape = false)))
        assertEquals(spec, ConditionalSpec.fromJson(spec.toJson()))
    }

    @Test
    fun flattenFindsEveryActionInsideMacrosAndConditions() {
        val a = ActionRef.action(ActionIds.MUTE)
        val b = ActionRef.action(ActionIds.FLASHLIGHT)
        val c = ActionRef.action(ActionIds.HOME)
        val cond = ActionRef.conditional(ConditionalSpec(Condition(ConditionType.CHARGING), b, c), null)
        val macro = ActionRef.macro(MacroSpec(listOf(a, cond)), null)
        assertEquals(listOf(a, b, c), macro.flatten())
        assertEquals(listOf(a), a.flatten())
        assertEquals(emptyList<ActionRef>(), ActionRef.None.flatten())
    }
}
