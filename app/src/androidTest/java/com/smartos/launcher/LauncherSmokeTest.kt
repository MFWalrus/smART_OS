package com.smartos.launcher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun terminalReportsRealBattery() {
        compose.onNodeWithText("Enter command…").performTextInput("battery")
        compose.onNodeWithText("RUN").performClick()
        compose.waitUntil(timeoutMillis = 5000) { compose.onNodeWithText("Battery:", substring = true).isDisplayed() }
        compose.onNodeWithText("Battery:", substring = true).assertIsDisplayed()
    }
    @Test fun aliasPersistsThroughActivityRecreation() {
        compose.onNodeWithText("Enter command…").performTextInput("alias btest=battery")
        compose.onNodeWithText("RUN").performClick()
        compose.onNodeWithText("Enter command…").performTextInput("btes")
        compose.waitUntil(timeoutMillis = 5000) { compose.onNodeWithText("TAB btest", substring = true).isDisplayed() }
        compose.onNodeWithText("btes").performTextClearance()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Enter command…").performTextInput("btest")
        compose.onNodeWithText("RUN").performClick()
        compose.waitUntil(timeoutMillis = 5000) { compose.onNodeWithText("Battery:", substring = true).isDisplayed() }
        compose.onNodeWithText("Enter command…").performTextInput("unalias btest")
        compose.onNodeWithText("RUN").performClick()
    }
    @Test fun applicationLibrarySurvivesActivityRecreation() {
        compose.onNodeWithText("APPS", substring = false).performClick()
        compose.onNodeWithText("Search applications").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Search applications").assertIsDisplayed()
    }
    @Test fun applicationLibraryOpens() {
        compose.onNodeWithText("APPS", substring = false).performClick()
        compose.onNodeWithText("Search applications").assertIsDisplayed()
    }
}
