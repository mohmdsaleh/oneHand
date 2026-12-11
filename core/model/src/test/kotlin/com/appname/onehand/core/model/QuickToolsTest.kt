package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickToolsTest {
    @Test
    fun calculatorFollowsPrecedenceAndParentheses() {
        assertEquals(14.0, Calc.eval("2+3*4")!!, 1e-9)
        assertEquals(20.0, Calc.eval("(2+3)*4")!!, 1e-9)
        assertEquals(-5.0, Calc.eval("-2-3")!!, 1e-9)
        assertEquals(2.5, Calc.eval("10/4")!!, 1e-9)
        assertEquals(7.5, Calc.eval("1.5*5")!!, 1e-9)
        assertEquals(0.5, Calc.eval("50%")!!, 1e-9)
        assertEquals(6.0, Calc.eval("2\u00D73")!!, 1e-9)
        assertEquals(1.5, Calc.eval("1,5")!!, 1e-9)
    }

    @Test
    fun calculatorRejectsIncompleteOrImpossibleInput() {
        assertNull(Calc.eval(""))
        assertNull(Calc.eval("2+"))
        assertNull(Calc.eval("(2+3"))
        assertNull(Calc.eval("5/0"))
        assertNull(Calc.eval("abc"))
        assertNull(Calc.eval("2 3"))
    }

    @Test
    fun calculatorFormatsWholeNumbersWithoutDecimals() {
        assertEquals("12", Calc.format(12.0))
        assertEquals("0.3333333333", Calc.format(1.0 / 3))
        assertEquals("-2.5", Calc.format(-2.5))
    }

    @Test
    fun recentListMovesRepeatsToTheFrontAndCapsLength() {
        val l = RecentList.add(RecentList.add(listOf("a"), "b"), "a")
        assertEquals(listOf("a", "b"), l)
        assertEquals(listOf("a"), RecentList.add(listOf("a"), "  "))
        assertEquals(3, RecentList.add(listOf("1", "2", "3"), "4", max = 3).size)
        assertEquals("4", RecentList.add(listOf("1", "2", "3"), "4", max = 3).first())
    }

    @Test
    fun timerFormatsMinutesAndHours() {
        assertEquals("4:05", TimerFormat.remaining(245_000))
        assertEquals("1:02:03", TimerFormat.remaining(3_723_000))
        assertEquals("0:01", TimerFormat.remaining(1))
        assertEquals("0:00", TimerFormat.remaining(-5))
    }
}
