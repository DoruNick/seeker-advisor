package com.seeker_advisor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun openEveryModuleAndReturn() {
        for (name in listOf("Crypto Radar", "Token Guard", "Recovery", "Market Pulse")) {
            ui.onNodeWithText(name).performScrollTo().performClick()
            ui.onNodeWithText(name).assertIsDisplayed()
            ui.onNodeWithText("In development.", substring = true).assertExists()
            ui.onNodeWithText("Back to home").performClick()
            ui.onNodeWithText("Explore").assertExists()
        }
    }
}
