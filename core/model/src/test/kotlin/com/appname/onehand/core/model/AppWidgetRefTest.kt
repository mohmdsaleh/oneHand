package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppWidgetRefTest {
    @Test fun roundTrip() {
        val r = AppWidgetRefs.make(42, "com.example/.Clock", "Clock")
        assertTrue(AppWidgetRefs.isWidget(r))
        assertEquals(42, AppWidgetRefs.widgetId(r.id))
        assertEquals("com.example/.Clock", AppWidgetRefs.provider(r.id))
    }

    @Test fun widgetTakesAWholeRow() {
        assertTrue(GridLayout.isFullRow(AppWidgetRefs.make(1, "a/b", "x")))
        assertFalse(GridLayout.isFullRow(ActionRef.action(ActionIds.HOME)))
    }

    @Test fun otherIdsAreNotWidgets() {
        assertNull(AppWidgetRefs.widgetId("home"))
        assertFalse(AppWidgetRefs.isWidget(ActionRef.app("pkg")))
    }
}
