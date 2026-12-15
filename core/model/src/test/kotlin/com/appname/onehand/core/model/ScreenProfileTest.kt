package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenProfileTest {
    private fun h(id: String, only: List<String> = emptyList()) = HandleConfig(id = id, name = id, onlyScreens = only)

    @Test fun profileDecidesHandlesOnItsScreens() {
        val s = AppSettings(
            handles = listOf(h("a"), h("b"), h("c")),
            screenProfiles = listOf(ScreenProfile("p", "Outer", screens = listOf("1x1"), handleIds = listOf("b"))),
        )
        assertEquals(listOf("b"), s.handlesFor("1x1").map { it.id })
        assertEquals(listOf("a", "b", "c"), s.handlesFor("2x2").map { it.id })
    }

    @Test fun withoutProfileOnlyScreensApply() {
        val s = AppSettings(handles = listOf(h("a", listOf("1x1")), h("b")))
        assertEquals(listOf("a", "b"), s.handlesFor("1x1").map { it.id })
        assertEquals(listOf("b"), s.handlesFor("2x2").map { it.id })
    }

    @Test fun profileTweaksWin() {
        val s = AppSettings(
            screenTweaks = mapOf("1x1" to ScreenTweaks(pieSizePercent = 80)),
            screenProfiles = listOf(ScreenProfile("p", "x", screens = listOf("1x1"), tweaks = ScreenTweaks(pieSizePercent = 120))),
        )
        assertEquals(120, s.tweaksFor("1x1")?.pieSizePercent)
    }
}
