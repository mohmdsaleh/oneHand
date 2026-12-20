package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationModelTest {
    @Test
    fun ruleWindowsMayCrossMidnight() {
        val r = NotificationRule("1", fromHour = 22, toHour = 7)
        assertTrue(r.activeAt(23)); assertTrue(r.activeAt(3)); assertFalse(r.activeAt(12))
        assertTrue(NotificationRule("2").activeAt(12))
        val info = NotifInfo("k", "a", "A", "t", "x")
        assertFalse(NotificationRules.matches(r, info, hour = 12))
        assertTrue(NotificationRules.matches(r, info, hour = 1))
    }

    @Test
    fun extraKeyRowTypesTheGivenCharacters() {
        val row = KeyboardLayout.extraRow("{} ()😀")
        assertEquals(listOf("{", "}", "(", ")", "😀"), row.map { it.text })
    }

    @Test
    fun quickRepliesFilterPerApp() {
        val all = listOf("OK", "whatsapp|On my way", "telegram|Later")
        assertEquals(listOf("On my way", "OK"), QuickReplies.forApp(all, "com.whatsapp", "WhatsApp"))
        assertEquals(listOf("OK"), QuickReplies.forApp(all, "com.other", "Other"))
    }

    @Test
    fun autoRulesAreNotHidden() {
        val r = listOf(NotificationRule("1", "a", listOf("code"), RuleAction.AUTO_COPY_CODE))
        val info = NotifInfo("k", "a", "A", "t", "your code 1234")
        assertEquals(setOf(RuleAction.AUTO_COPY_CODE), NotificationRules.autoActions(r, info))
        assertEquals(1, NotificationRules.apply(listOf(info), r).size)
    }

    private fun n(key: String, pkg: String = "a", time: Long = 0, ongoing: Boolean = false, text: String = "hi", big: String = "", lines: List<String> = emptyList(),
                  msgs: List<NotifMessage> = emptyList(), group: Boolean = false) =
        NotifInfo(key, pkg, pkg.uppercase(), "t", text, bigText = big, lines = lines, messages = msgs, isConversation = msgs.isNotEmpty(), isGroupChat = group, timeMs = time, ongoing = ongoing)

    @Test
    fun appsAreOrderedByTheirNewestNotificationAndOngoingOnesSinkToTheBottom() {
        val groups = NotificationGrouping.byApp(
            listOf(n("1", "a", 10), n("2", "b", 30), n("3", "a", 20), n("4", "music", 99, ongoing = true)),
        )
        assertEquals(listOf("b", "a", "music"), groups.map { it.pkg })
        assertEquals(listOf("3", "1"), groups[1].items.map { it.key })
    }

    @Test
    fun hidingOngoingRemovesThemAndTheirApp() {
        val groups = NotificationGrouping.byApp(listOf(n("1", "a", 1), n("2", "vpn", 2, ongoing = true)), hideOngoing = true)
        assertEquals(listOf("a"), groups.map { it.pkg })
    }

    @Test
    fun conversationsShowTheLastMessageAndNameTheSenderInGroups() {
        val msgs = listOf(NotifMessage("Sara", "first", 1), NotifMessage("Omar", "see you", 2))
        assertEquals("see you", NotificationText.collapsed(n("1", msgs = msgs)))
        assertEquals("Omar: see you", NotificationText.collapsed(n("1", msgs = msgs, group = true)))
        assertTrue(NotificationText.canExpand(n("1", msgs = msgs)))
    }

    @Test
    fun expandedTextPrefersBigTextThenInboxLines() {
        assertEquals("the whole story", NotificationText.expanded(n("1", text = "the", big = "the whole story")))
        assertEquals("a\nb", NotificationText.expanded(n("1", text = "2 new", lines = listOf("a", "b"))))
        assertEquals("plain", NotificationText.expanded(n("1", text = "plain")))
        assertTrue(NotificationText.canExpand(n("1", text = "short", big = "short but with a lot more detail")))
        assertFalse(NotificationText.canExpand(n("1", text = "plain")))
    }

    @Test
    fun conversationIsCappedKeepingTheNewestMessages() {
        val msgs = (1..20).map { NotifMessage("x", "m$it", it.toLong()) }
        val shown = NotificationText.conversation(n("1", msgs = msgs), max = 5)
        assertEquals(listOf("m16", "m17", "m18", "m19", "m20"), shown.map { it.text })
    }

    @Test
    fun prefsAreClampedAndShareTextHasTitleAndBody() {
        val p = NotificationPrefs(fontScalePercent = 500, collapsedLines = 0, remindPresets = listOf(0, 9999, 9999)).sanitized()
        assertEquals(150, p.fontScalePercent)
        assertEquals(1, p.collapsedLines)
        assertEquals(listOf(1, 1440), p.remindPresets)
        assertTrue(AppSettings(notificationPrefs = NotificationPrefs(collapsedLines = 99)).normalized().notificationPrefs.collapsedLines == 6)
        val n = NotifInfo(key = "k", pkg = "p", appName = "A", title = "Hi", text = "there", bigText = "there you", subText = "", lines = emptyList(), messages = emptyList(), isConversation = false, isGroupChat = false, timeMs = 0, ongoing = false, clearable = true)
        assertEquals("Hi\nthere you", NotificationShare.plainText(n))
    }

    private fun info(pkg: String, text: String, title: String = "", conv: Boolean = false) =
        NotifInfo(key = pkg + text, pkg = pkg, appName = pkg, title = title, text = text, isConversation = conv)

    @Test
    fun extractsCodesLinksAndPhonesInEnglishAndArabic() {
        val en = NotificationExtract.extract("Your verification code is 482913. Do not share. https://bank.example/x?a=1, call +966 50 123 4567")
        assertEquals(listOf("482913"), en.codes)
        assertEquals(listOf("https://bank.example/x?a=1"), en.links)
        assertEquals(1, en.phones.size)
        val ar = NotificationExtract.extract("رمز التحقق الخاص بك هو ٣٧٤٥٦٢ لا تشاركه مع أحد")
        assertEquals(listOf("374562"), ar.codes)
        // No code word, no code: a plain number stays a number.
        assertTrue(NotificationExtract.extract("Your order 12345 shipped").codes.isEmpty())
        // Money is not a code.
        assertTrue(NotificationExtract.extract("Verification: paid SAR 1500.00 at shop").codes.isEmpty())
        assertEquals(listOf("https://a.com/b"), NotificationExtract.extract("افتح الرابط https://a.com/b،").links)
    }

    @Test
    fun searchRulesAndFilters() {
        val bank = info("bank", "تم خصم SAR 50 من حسابك")
        val chat = info("chat", "hello", "Ali", conv = true)
        assertTrue(NotificationSearch.matches(bank, "sar"))
        assertTrue(NotificationSearch.matches(bank, "خصم حسابك"))
        assertTrue(!NotificationSearch.matches(chat, "sar"))
        assertTrue(NotificationSearch.matches(chat, "", conversationsOnly = true))
        assertTrue(!NotificationSearch.matches(bank, "", conversationsOnly = true))
        assertTrue(!NotificationSearch.matches(bank, "", pkgs = setOf("chat")))
        val rules = listOf(
            NotificationRule("1", "bank", listOf("sar"), RuleAction.PIN),
            NotificationRule("2", "", listOf("otp"), RuleAction.HIDE),
        )
        val list = listOf(chat, info("x", "your OTP is 1"), bank)
        assertEquals(listOf("bank", "chat"), NotificationRules.apply(list, rules).map { it.pkg })
        assertTrue(NotificationSearch.normalize("\u0661\u0662") == "12")
    }

    @Test
    fun bulkTextJoinsEveryNotification() {
        val t = NotificationShare.bulkText(listOf(info("a", "one", "T1"), info("b", "two")))
        assertEquals("[a] T1\none\n\n[b] two", t)
    }

    @Test
    fun aChatShowsHowManyMessagesItHolds() {
        val msgs = (1..5).map { NotifMessage("Sam", "m$it", it.toLong()) }
        val chat = NotifInfo("k", "p", "SMS", "Sam", "m5", messages = msgs, isConversation = true)
        assertEquals(5, NotificationText.messageCount(chat))
        assertEquals(7, NotificationText.messageCount(chat.copy(number = 7)))
        assertEquals(3, NotificationText.messageCount(NotifInfo("k", "p", "SMS", "Sam", "x", isConversation = true, sameSender = 3)))
        assertEquals(1, NotificationText.messageCount(NotifInfo("k", "p", "Mail", "Hi", "x", number = 9)))
    }

    @Test
    fun eachSwipeDirectionCanDoItsOwnThing() {
        val p = NotificationPrefs(swipeRight = NotifSwipeAction.COPY, swipeLongRight = NotifSwipeAction.NONE, swipeLeft = NotifSwipeAction.REMOVE, swipeLongLeft = NotifSwipeAction.SNOOZE)
        assertEquals(NotifSwipeAction.COPY, NotifSwipe.pick(p, true, 0.5f))
        assertEquals(NotifSwipeAction.COPY, NotifSwipe.pick(p, true, 0.9f)) // no long action: same as short
        assertEquals(NotifSwipeAction.REMOVE, NotifSwipe.pick(p, false, 0.5f))
        assertEquals(NotifSwipeAction.SNOOZE, NotifSwipe.pick(p, false, 0.9f))
        assertEquals(NotifSwipeAction.REMOVE, NotifSwipe.effective(NotifSwipeAction.READ, false, true))
        assertEquals(NotifSwipeAction.REMOVE, NotifSwipe.effective(NotifSwipeAction.REMOVE, true, false))
        assertEquals(NotifSwipeAction.NONE, NotifSwipe.effective(NotifSwipeAction.SNOOZE, true, false))
        assertEquals(NotifSwipeAction.READ, NotifSwipe.effective(NotifSwipeAction.READ, true, true))
    }
}
