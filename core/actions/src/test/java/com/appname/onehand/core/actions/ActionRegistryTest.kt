package com.appname.onehand.core.actions

import com.appname.onehand.core.model.ActionIds
import com.appname.onehand.core.model.ActionKind
import com.appname.onehand.core.model.Defaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionRegistryTest {
    private val registry = ActionRegistry()

    @Test
    fun idsAreUnique() {
        val ids = registry.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun everyDeclaredIdIsRegistered() {
        val declared = ActionIds::class.java.declaredFields
            .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == String::class.java }
            .map { it.get(null) as String }
        val missing = declared.filter { registry[it] == null }
        assertTrue("Missing: $missing", missing.isEmpty())
    }

    @Test
    fun defaultsResolve() {
        Defaults.slices.forEach { assertNotNull(registry[it.tap.id]) }
        Defaults.ringButtons.forEach { assertNotNull(registry[it.id]) }
        Defaults.rings.flatMap { it.items }.filter { it.kind == ActionKind.ACTION }.forEach { assertNotNull(registry[it.id]) }
    }

    @Test
    fun suggestedAreRegistered() {
        registry.suggestedIds.forEach { assertNotNull(registry[it]) }
    }

    @Test
    fun shizukuActionsDeclareRequirement() {
        listOf(ActionIds.MENU_KEY, ActionIds.FORWARD, ActionIds.CLEAR_RECENTS, ActionIds.WIFI, ActionIds.RESTART)
            .forEach { assertTrue(it, registry[it]!!.requirements.contains(Requirement.SHIZUKU)) }
        assertTrue(registry[ActionIds.CLEAR_NOTIFICATIONS]!!.requirements.contains(Requirement.NOTIFICATION_ACCESS))
        assertTrue(registry[ActionIds.DND]!!.requirements.contains(Requirement.DND_ACCESS))
        assertTrue(registry[ActionIds.NIGHT_LIGHT]!!.requirements.contains(Requirement.ADVANCED))
    }

    @Test
    fun everyCategoryHasActions() {
        listOf(ActionCategory.NAVIGATION, ActionCategory.DEVICE, ActionCategory.MEDIA, ActionCategory.TEXT, ActionCategory.OPEN)
            .forEach { assertTrue(registry.byCategory(it).isNotEmpty()) }
    }
}
