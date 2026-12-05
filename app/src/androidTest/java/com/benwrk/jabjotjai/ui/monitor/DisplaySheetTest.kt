package com.benwrk.jabjotjai.ui.monitor

import android.os.Build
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
     * Under "Keep beeping in the background", from Android 17, the hint says that a resumed recording's
     * beep waits for the app to be opened (decision `0067`); before it, it does not.
     */
    @Test
    fun theBeepsHintSaysFromAndroid17ThatAResumedRecordingsBeepWaitsForTheApp() {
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
        val waits = "After a recording resumes by itself, its beep stays silent until the app has been opened."
        rule.onAllNodesWithText(waits, substring = true, useUnmergedTree = true)
            .assertCountEquals(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) 1 else 0)
        // The setting itself is there, whichever hint it has.
        rule.onAllNodesWithText("Keep beeping in the background", useUnmergedTree = true).assertCountEquals(1)
    }
}
