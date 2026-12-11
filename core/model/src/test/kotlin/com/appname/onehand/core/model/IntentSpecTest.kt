package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentSpecTest {
    @Test
    fun specSurvivesJsonRoundTrip() {
        val spec = IntentSpec(
            target = IntentTarget.BROADCAST,
            action = "com.onehandpro.RUN_MACRO",
            extras = listOf(IntentExtra("mode", "night", ExtraType.STRING), IntentExtra("level", "3", ExtraType.INT)),
        )
        assertEquals(spec, IntentSpec.fromJson(spec.toJson()))
    }

    @Test
    fun oldPlainUrisAreNotSpecs() {
        assertNull(IntentSpec.fromJson("https://example.com"))
        assertNull(IntentSpec.fromJson(null))
        assertNull(IntentSpec.fromJson("{ not json"))
    }

    @Test
    fun intentRefKeepsCustomIcon() {
        val ref = ActionRef.intent(IntentSpec(action = "a.b.C"), "Macro", icon = "bolt", iconText = null)
        assertEquals(ActionKind.INTENT, ref.kind)
        assertEquals("bolt", ref.icon)
        assertTrue(ref.hasCustomIcon)
        val text = ref.withIcon(null, "MD")
        assertEquals("MD", text.iconText)
        assertNotNull(IntentSpec.fromJson(text.extra))
    }

    @Test
    fun builtinRecentRingIsAlwaysReachable() {
        val s = AppSettings()
        assertEquals(RingSource.RECENT_APPS, s.ring(BuiltinRings.RECENT_ID)?.source)
        assertTrue(s.allRings.size > s.rings.size)
    }

    @Test
    fun summaryPrefersActionThenData() {
        assertEquals("x.Y · tel:1", IntentSpec(action = "x.Y", data = "tel:1").summary())
        assertEquals("https://a.b", IntentSpec(data = "https://a.b").summary())
    }
}
