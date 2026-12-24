package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideTest {
    @Test
    fun stepsKeepTheirWordsWhenMoved() {
        val guide = Guide("t").add(GuideStep("a")).add(GuideStep("b")).add(GuideStep("c")).caption("c", "آخرها")
        val moved = guide.move("c", -1)
        assertEquals(listOf("a", "c", "b"), moved.steps.map { it.file })
        assertEquals("آخرها", moved.steps[1].caption)
        assertEquals(moved, Guide.decode(moved.encode()))
        assertEquals(listOf("a", "b"), moved.remove("c").steps.map { it.file })
        assertEquals(Guide(), Guide.decode("broken"))
    }
}
