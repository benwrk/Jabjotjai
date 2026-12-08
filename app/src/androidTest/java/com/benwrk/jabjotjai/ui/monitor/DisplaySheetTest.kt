package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The cog menu's sheet, as it shows its settings. */
@RunWith(AndroidJUnit4::class)
class DisplaySheetTest {

    @get:Rule
    val rule = createComposeRule()

    /**
     * Under "Keep beeping in the background" the hint says what the setting does and nothing of whether a
     * resumed recording's beep waits for the app to be opened, on every version (decision `0074`). From
     * Android 17 it used to say so (decision `0067`), which was untrue on the test phone.
     */
    @Test
    fun theBeepsHintSaysNothingOfAResumedRecordingsBeepWaitingForTheApp() {
        rule.setContent {
            JabjotjaiTheme {
                DisplaySheet(
                    settings = DisplaySettings(beep = true),
                    stepInUse = { null },
                    rangeInUse = { null },
                    onChange = {},
                    onOpenLicences = {},
                    onDismiss = {},
                )
            }
        }
        val hint = "Go on beeping when the app is not on screen, with the screen off too, until the recording stops. Uses more battery."
        rule.onAllNodesWithText(hint, useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithText("until the app has been opened", substring = true, useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithText("Keep beeping in the background", useUnmergedTree = true).assertCountEquals(1)
    }
}
