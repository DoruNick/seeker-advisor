package com.seeker_advisor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun openEveryModuleAndReturn() {
        listOf("Crypto Radar","Token Guard","Recovery","Market Pulse").forEachIndexed { index,name ->
            ui.onNodeWithTag("module-${index+1}").performScrollTo().performClick()
            ui.onNodeWithTag("heading").assertTextEquals(name).assertIsDisplayed()
            ui.onNodeWithTag("tab-${index+1}").assertIsSelected()
            ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
            ui.onNodeWithText("Explore").assertExists()
        }
    }

    @Test fun preserveSearchAcrossTabs() {
        ui.onNodeWithTag("tab-1").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("S")
        ui.onNodeWithTag("tab-2").performClick()
        ui.onNodeWithTag("tab-1").performClick()
        ui.onNode(hasSetTextAction()).assertTextContains("S")
    }

    @Test fun userGuideOpensInSettings() {
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("ⓘ  User Guide +").performScrollTo().performClick()
        ui.onAllNodesWithText("ⓘ  Wallet and networks").onLast().performScrollTo().performClick()
        ui.onNodeWithText("SOL has no SPL mint",substring=true).performScrollTo().assertIsDisplayed()
    }

    @Test fun settingsAndBack() {
        ui.onNodeWithTag("home-logo").assertIsDisplayed()
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Wallet & Settings").assertIsDisplayed()
        ui.onNodeWithTag("about-logo").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Developed by Deceneus").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Clear local data").performScrollTo().performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithTag("tab-0").assertIsSelected()
    }
}
