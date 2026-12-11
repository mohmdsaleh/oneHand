package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SnippetsTest {
    private val ty = Snippet("a", "/ty", SnippetMode.DIRECT, listOf("Thank you"))
    private val ar = Snippet("b", "ي1", SnippetMode.CHOOSE, listOf("مرحباً", "أهلاً"))

    @Test fun triggerAtStartMatches() {
        val m = SnippetMatcher.find("/ty", 3, listOf(ty))
        assertNotNull(m); assertEquals(0, m!!.start); assertEquals(3, m.end)
    }

    @Test fun triggerAfterSpaceMatchesAndKeepsRest() {
        val text = "hello /ty world"
        val m = SnippetMatcher.find(text, 9, listOf(ty))!!
        val (out, caret) = SnippetMatcher.apply(text, m, "Thank you")
        assertEquals("hello Thank you world", out)
        assertEquals(15, caret)
    }

    @Test fun triggerInsideAWordDoesNotMatch() {
        assertNull(SnippetMatcher.find("abc/ty", 6, listOf(ty)))
    }

    @Test fun caretMustBeRightAfterTrigger() {
        assertNull(SnippetMatcher.find("/ty and more", 12, listOf(ty)))
    }

    @Test fun arabicTriggerAndCaseInsensitiveLatin() {
        assertNotNull(SnippetMatcher.find("قل ي1", 5, listOf(ar)))
        assertNotNull(SnippetMatcher.find("/TY", 3, listOf(ty)))
    }

    @Test fun longestTriggerWins() {
        val a = Snippet("1", "/t", SnippetMode.DIRECT, listOf("x"))
        val m = SnippetMatcher.find("/ty", 3, listOf(a, ty))!!
        assertEquals("/ty", m.snippet.trigger)
    }

    @Test fun unusableSnippetsAreIgnoredAndSanitized() {
        assertNull(SnippetMatcher.find("/e", 2, listOf(Snippet("e", "/e", SnippetMode.DIRECT, emptyList()))))
        val clean = SnippetMatcher.sanitize(listOf(ty, ty.copy(id = "z", trigger = "/TY"), Snippet("", " ", SnippetMode.DIRECT, listOf("x"))))
        assertEquals(1, clean.size)
    }

    @Test fun panelAndTextActionsRoundTrip() {
        val spec = PanelSpec("T", listOf(PanelButton("A", ActionRef.text("hi", null)), PanelButton("B", ActionRef.None)), 9)
        val back = PanelSpec.fromJson(spec.toJson())!!
        assertEquals(4, back.columns)
        assertEquals(1, back.runnable().size)
        assertEquals(ActionKind.TEXT, ActionRef.text("hi", null).kind)
    }
}
