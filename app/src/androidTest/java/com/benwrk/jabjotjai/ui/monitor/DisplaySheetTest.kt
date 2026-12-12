package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The cog menu's sheet, as it shows its settings. */
@RunWith(AndroidJUnit4::class)
class DisplaySheetTest {

    @get:Rule
    val rule = createComposeRule()

    /** The settings the sheet changed, as its last change left what it was shown. */
    private var changed: DisplaySettings? = null

    private fun show(settings: DisplaySettings, playback: Boolean = false) {
        rule.setContent {
            JabjotjaiTheme {
                DisplaySheet(
                    settings = settings,
                    stepInUse = { null },
                    rangeInUse = { null },
                    onChange = { change -> changed = change(settings) },
                    onDismiss = {},
                    playback = playback,
                )
            }
        }
    }

    /**
     * Under "Keep beeping in the background" the hint says what the setting does and nothing of whether a
     * resumed recording's beep waits for the app to be opened, on every version (decision `0074`). From
     * Android 17 it used to say so (decision `0067`), which was untrue on the test phone.
     */
    @Test
    fun theBeepsHintSaysNothingOfAResumedRecordingsBeepWaitingForTheApp() {
        show(DisplaySettings(beep = true))
        val hint = "Go on beeping when the app is not on screen, with the screen off too, until the recording stops. Uses more battery."
        rule.onAllNodesWithText(hint, useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithText("until the app has been opened", substring = true, useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithText("Keep beeping in the background", useUnmergedTree = true).assertCountEquals(1)
    }

    /** The headings of the sheet, in the order they stand. */
    private fun headings(): List<String> =
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), useUnmergedTree = true).fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].joinToString() }

    /**
     * The monitor's settings stand in groups under headings after the traces: how the chart draws, the screen,
     * what locking also does, and what the running recording does away from the monitor. They stood on one panel
     * in no order, the camera's between the calibration pulse and the RR scale.
     */
    @Test
    fun theSettingsAreGroupedUnderHeadings() {
        show(DisplaySettings())
        assertEquals(listOf("Traces", "Chart", "Screen", "Lock", "Beep and notification"), headings())
    }

    /**
     * Playing back a finished recording, the sheet leaves out what touches only the running recording: its beep
     * in the background, which a finished recording's playback never sounds (`beepFollows`), and its
     * notification on the lock screen. Every other setting applies to playback too, the lock among them.
     */
    @Test
    fun inPlaybackWhatTouchesOnlyTheRunningRecordingIsLeftOut() {
        show(DisplaySettings(beep = true), playback = true)
        assertEquals(listOf("Traces", "Chart", "Screen", "Lock"), headings())
        rule.onNodeWithText("Keep beeping in the background").assertDoesNotExist()
        rule.onNodeWithText("Hide heart rate on the lock screen").assertDoesNotExist()
        for (kept in listOf("Calibration pulse", "Use the space around the camera", "Keep the screen on", "Dim the screen while locked")) {
            rule.onNode(hasText(kept)).assertExists()
        }
    }

    /** Restore defaults still puts every setting back, those playback leaves out too. */
    @Test
    fun restoreDefaultsPutsEverySettingBackInPlayback() {
        show(DisplaySettings(beepInBackground = true, hideHeartRateOnLockScreen = true, keepScreenOn = false), playback = true)
        rule.onNodeWithText("Restore defaults").performScrollTo().performClick()
        rule.onNodeWithText("Restore").performClick()
        rule.waitForIdle()
        assertEquals(DisplaySettings(), changed)
    }
}
