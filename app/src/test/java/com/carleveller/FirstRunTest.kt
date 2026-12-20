package com.carleveller

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Drives the real activity through setup with the demo sensor. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port-xhdpi")
class FirstRunTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun tap(text: String) = rule.onNodeWithText(text).performScrollTo().performClick()

    @Test fun setupToLevelAndBack() {
        rule.onNodeWithText("Next").assertIsNotEnabled()
        tap("Demo mode (made-up readings)")
        tap("Next")
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithText("✓ 6-axis").assertExists() }.isSuccess }
        tap("Next")
        rule.onNodeWithText("How the sensor is mounted").assertIsDisplayed()
        tap("USB end faces front")
        tap("Next")
        rule.onNodeWithText("Level calibration").assertIsDisplayed()
        tap("Finish without calibrating")
        rule.onNodeWithText("DEMO, NOT REAL").assertIsDisplayed()
        rule.onNodeWithText("Advanced").performClick()
        rule.onNodeWithText("Raw sensor").assertIsDisplayed()
        rule.onNodeWithText("Back").performClick()
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("OK zone").assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("OK zone").performScrollTo().assertIsDisplayed()
    }
}
