package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLaunchTest {
    private val app = AppTarget("com.example.a", "com.example.a.Main", "A")

    @Test
    fun windowsStayOnTheScreen() {
        for (size in WindowSize.entries) for (place in WindowPlace.entries) {
            val (l, t, r, b) = AppWindowSpec(app, size, place).bounds(1080, 2400)
            assertTrue(l >= 0 && t >= 0 && r <= 1080 && b <= 2400 && r > l && b > t)
        }
    }

    @Test
    fun specsSurviveSaving() {
        val window = AppWindowSpec(app, WindowSize.SMALL, WindowPlace.TOP)
        assertEquals(window, AppWindowSpec.fromJson(window.toJson()))
        val pair = AppPairSpec(app, AppTarget("com.example.b"))
        assertEquals(pair, AppPairSpec.fromJson(pair.toJson()))
        assertNull(AppPairSpec.fromJson("nonsense"))
    }
}
