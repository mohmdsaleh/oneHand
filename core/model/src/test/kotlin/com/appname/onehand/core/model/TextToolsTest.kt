package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TextToolsTest {
    @Test
    fun lineTools() {
        assertEquals("a\nb", TextTools.removeEmptyLines("a\n\n  \nb"))
        assertEquals("a b\nc", TextTools.tidySpaces("  a    b \n c"))
        assertEquals("a b c", TextTools.joinLines(" a\n\nb \nc"))
        assertEquals("a\nB\nc", TextTools.sortLines("c\na\nB"))
        assertEquals("a\nb", TextTools.uniqueLines("a\nb\na"))
        assertEquals(3, TextTools.words("  one  two\nثلاثة "))
    }
}
