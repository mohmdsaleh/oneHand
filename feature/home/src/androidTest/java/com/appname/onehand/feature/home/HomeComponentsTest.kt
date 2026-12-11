package com.appname.onehand.feature.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.appname.onehand.core.actions.PermissionChecker
import com.appname.onehand.core.ui.components.SegmentedPills
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeComponentsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun masterCardTogglesBetweenOnAndPaused() {
        var on by mutableStateOf(true)
        rule.setContent { MaterialTheme { MasterCard(appName = "APP_NAME", on = on, onToggle = { on = it }) } }
        rule.onNodeWithText("APP_NAME is on").assertIsDisplayed()
        rule.onNodeWithText("The handles are active").performClick()
        rule.onNodeWithText("APP_NAME is paused").assertIsDisplayed()
        rule.onNodeWithText("The handles are hidden").assertIsDisplayed()
    }

    @Test
    fun attentionCardListsMissingRequirements() {
        val items = attentionItems(PermissionChecker.State(accessibility = true, notificationAccess = true, dndAccess = true))
        assertEquals(listOf(Attention.WRITE_SETTINGS, Attention.BATTERY), items)
        val fixed = mutableListOf<Attention>()
        rule.setContent { MaterialTheme { AttentionCard(items, "APP_NAME") { fixed += it } } }
        rule.onNodeWithText("2 things need attention").performClick()
        rule.onNodeWithText("Modify system settings").assertIsDisplayed()
        rule.onNodeWithText("Brightness needs it").assertIsDisplayed()
        rule.onNodeWithText("Android may close APP_NAME to save battery").assertIsDisplayed()
    }

    @Test
    fun attentionCardHiddenWhenAllGranted() {
        val all = PermissionChecker.State(true, true, true, true, true, false, false, false)
        assertTrue(attentionItems(all).isEmpty())
    }

    @Test
    fun summaryTileClicks() {
        var clicked = false
        rule.setContent { MaterialTheme { SummaryTile(Icons.Default.Home, "Slices", "7 in the pie", { clicked = true }) } }
        rule.onNodeWithText("7 in the pie").performClick()
        assertTrue(clicked)
    }

    @Test
    fun segmentedPillsSelect() {
        var selected by mutableStateOf(2)
        rule.setContent { MaterialTheme { SegmentedPills(listOf("Light", "Dark", "System"), selected, { selected = it }) } }
        rule.onNodeWithText("Dark").performClick()
        assertEquals(1, selected)
    }
}
