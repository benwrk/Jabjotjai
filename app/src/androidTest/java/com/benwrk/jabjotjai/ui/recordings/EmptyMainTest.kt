package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Main with nothing to list (`docs/spec.md` `main-empty`): its card in the middle of the screen and
 * "No recordings yet" in the middle of the space under it, and, where the warnings above New recording
 * are taller than the screen, as on a first run in landscape, a page that scrolls to New recording,
 * which a plain column squeezed to nothing.
 */
@RunWith(AndroidJUnit4::class)
class EmptyMainTest {

    @get:Rule
    val rule = createComposeRule()

    /** Main's empty page in a screen [screenHeight] tall, its card warnings [warnings] tall above New recording. */
    private fun show(screenHeight: Dp, warnings: Dp) {
        rule.setContent {
            JabjotjaiTheme {
                Box(Modifier.size(width = 360.dp, height = screenHeight)) {
                    EmptyMain(
                        top = {
                            Column(Modifier.testTag(CARD)) {
                                Box(Modifier.fillMaxWidth().height(warnings))
                                Button(onClick = {}) { Text(START) }
                            }
                        },
                        saying = EMPTY,
                    )
                }
            }
        }
    }

    @Test
    fun warningsTallerThanTheScreenScrollToNewRecordingAndTheWordsUnderIt() {
        show(screenHeight = 300.dp, warnings = 400.dp)
        rule.onNodeWithText(START).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(EMPTY).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun withRoomTheCardStandsInTheMiddleAndTheWordsInTheMiddleOfTheSpaceUnderIt() {
        show(screenHeight = 800.dp, warnings = 100.dp)
        val card = rule.onNodeWithTag(CARD).getBoundsInRoot()
        val words = rule.onNodeWithText(EMPTY).getBoundsInRoot()
        assertEquals(400f, ((card.top + card.bottom) / 2).value, 1f)
        assertEquals(((card.bottom + 800.dp) / 2).value, ((words.top + words.bottom) / 2).value, 1f)
    }

    private companion object {
        const val CARD = "card"
        const val START = "New recording"
        const val EMPTY = "No recordings yet"
    }
}
