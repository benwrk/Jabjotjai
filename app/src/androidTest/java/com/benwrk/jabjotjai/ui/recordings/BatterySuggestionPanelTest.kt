package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

/**
 * The battery suggestion's two buttons stay whole at a large text size on a narrow phone, where in a
 * plain row the first left Not now a column of single letters, then no width at all; and the day of
 * the stop it names follows Main's today.
 */
@RunWith(AndroidJUnit4::class)
class BatterySuggestionPanelTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun atTwiceTheTextSizeOnANarrowPhoneNotNowStaysWholeAndOnOneLine() {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                JabjotjaiTheme {
                    Box(Modifier.width(360.dp)) { BatterySuggestionPanel(BatterySuggestion.FirstRun, TUESDAY, onAnswer = {}) }
                }
            }
        }
        val notNow = rule.onNodeWithText(context.getString(R.string.battery_not_now))
        notNow.assertIsDisplayed()
        val run = rule.onNodeWithText(context.getString(R.string.battery_run_unrestricted)).getBoundsInRoot()
        val bounds = notNow.getBoundsInRoot()
        // Wider than it is tall, as one line of seven letters at any size is; a letter a line is not.
        assertTrue("Not now is ${bounds.width} by ${bounds.height}", bounds.width > bounds.height)
        assertTrue("Let it run unrestricted is ${run.width} wide", run.width > 0.dp)
    }

    /**
     * Shown while nothing records, the suggestion can stay on screen into the next day, as Main's days
     * do. It once read the date as it was composed, and went on saying "today" of the night before.
     */
    @Test
    fun aStopNamedLastEveningIsYesterdayOnceTheDayHasChanged() {
        val stoppedWallMs = TUESDAY.atTime(23, 50).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        var today by mutableStateOf(TUESDAY)
        rule.setContent { JabjotjaiTheme { BatterySuggestionPanel(BatterySuggestion.AfterStop(stoppedWallMs), today, onAnswer = {}) } }
        // As the app writes it: one word, a 12-hour time's space a no-break one (decision 0132).
        val time = RecordingText.time(context, stoppedWallMs)
        rule.onNodeWithText("stopped during a recording today at $time,", substring = true).assertExists()
        today = TUESDAY.plusDays(1)
        rule.onNodeWithText("stopped during a recording yesterday at $time,", substring = true).assertExists()
    }

    private companion object {
        /** Main's today in these tests, a fixed day, so none of them depends on when it runs. */
        val TUESDAY: LocalDate = LocalDate.of(2026, 12, 1)
    }
}
