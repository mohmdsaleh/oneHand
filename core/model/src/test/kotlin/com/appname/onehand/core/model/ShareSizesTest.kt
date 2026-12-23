package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareSizesTest {
    @Test
    fun originalComesFirstAndTheRestShrink() {
        for (original in listOf(100, 500, 900, 1600, 2400, 4096)) {
            val sizes = ShareSizes.longEdges(original)
            assertEquals(original, sizes.first())
            assertTrue(sizes.size >= 2 || original < 128)
            assertEquals(sizes.sortedDescending(), sizes)
            assertEquals(sizes.distinct(), sizes)
        }
    }
}
