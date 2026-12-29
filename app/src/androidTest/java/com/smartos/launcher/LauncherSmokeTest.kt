package com.smartos.launcher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun awaitTerminalReady() { compose.waitUntil(timeoutMillis = 10000) { runCatching { !compose.onNodeWithTag("terminal-run").fetchSemanticsNode().config.contains(SemanticsProperties.Disabled) }.getOrDefault(false) } }
    @Test fun terminalReportsRealBattery() {
        awaitTerminalReady()
        compose.onNodeWithText("Enter command…").performTextInput("battery")
        compose.onNodeWithTag("terminal-run").performClick()
        compose.onNodeWithText("Battery:", substring = true).performScrollTo().assertIsDisplayed()
    }
    @Test fun aliasPersistsThroughActivityRecreation() {
        awaitTerminalReady()
        compose.onNodeWithText("Enter command…").performTextInput("alias btest=battery")
        compose.onNodeWithTag("terminal-run").performClick()
        compose.onNodeWithText("Enter command…").performTextInput("btes")
        compose.waitUntil(timeoutMillis = 5000) { compose.onNodeWithText("TAB btest", substring = true).isDisplayed() }
        compose.onNodeWithText("btes").performTextClearance()
        compose.activityRule.scenario.recreate()
        awaitTerminalReady()
        compose.onNodeWithText("Enter command…").performTextInput("btest")
        compose.onNodeWithTag("terminal-run").performClick()
        try { compose.onNodeWithText("Battery:", substring = true).performScrollTo().assertIsDisplayed() }
        catch (failure: AssertionError) { compose.onRoot(useUnmergedTree = true).printToLog("SMART_TEST"); throw failure }
        compose.onNodeWithText("Enter command…").performTextInput("unalias btest")
        compose.onNodeWithTag("terminal-run").performClick()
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
