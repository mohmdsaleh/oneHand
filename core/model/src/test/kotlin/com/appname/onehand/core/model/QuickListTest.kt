package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickListTest {
    @Test fun turnsRefsIntoListRowsWithoutExtras() {
        val refs = (1..15).map { ActionRef.action("a$it") }
        val q = AppSettings().asQuickList(refs)
        assertEquals(AppSettings.QUICK_LIST_MAX, q.slices.size)
        assertEquals(PieThemeId.LIST, q.pieTheme)
        assertTrue(q.ringButtons.isEmpty())
        assertEquals(SliderTarget.NONE, q.topSlider)
    }
}
