package com.benwrk.jabjotjai.ui.picker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.capture.UncleanEnd
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.ui.assertUnbroken
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import com.benwrk.jabjotjai.ui.theme.spacing
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * The offer to resume says on which day the recording stopped as well as at what time, since it
 * can come the morning after a recording stopped in the night, and gives the time in the 12- or
 * 24-hour format the device is set to. The day is seen from Main's today, which the test sets.
 */
@RunWith(AndroidJUnit4::class)
class ResumeOfferTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Main's today, as `rememberToday` keeps it. */
    private var today by mutableStateOf(TUESDAY)

    private fun show(stoppedWallMs: Long) {
        val segment = "20261127T091530Z-3f9a"
        val unclean = UncleanEnd(
            RunningCapture(segment, File(context.cacheDir, "$segment.jsonl"), "A0B1C2D3", "Polar H10 A0B1C2D3", "00:11:22:33:44:55"),
            EndingNote(segment = segment, notedWallMs = System.currentTimeMillis(), lastLine = Stamp(wallMs = stoppedWallMs, monoNs = 0)),
        )
        rule.setContent { ResumeOffer(unclean, today, onResume = {}, onDismiss = {}) }
    }

    /** [hour]:[minute] on the day [daysAgo] days before [TUESDAY], in the device's time zone. */
    private fun at(daysAgo: Long, hour: Int, minute: Int): Long =
        TUESDAY.minusDays(daysAgo).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** A time of day as the app writes it: one word, a 12-hour time's space a no-break one (decision 0132). */
    private fun time(wallMs: Long): String = RecordingText.time(context, wallMs)

    @Test
    fun oneThatStoppedTodaySaysToday() {
        val stopped = at(0, 0, 1)
        show(stopped)
        rule.onNodeWithText("stopped today at ${time(stopped)}:", substring = true).assertExists()
    }

    @Test
    fun oneThatStoppedLastNightSaysYesterday() {
        val stopped = at(1, 23, 50)
        show(stopped)
        rule.onNodeWithText("stopped yesterday at ${time(stopped)}:", substring = true).assertExists()
    }

    /**
     * Shown while nothing records, the offer can stay on screen into the next day, as Main's days do.
     * It once read the date as it was composed, and went on saying "today" of the night before.
     */
    @Test
    fun anOfferLeftOnScreenOvernightSaysYesterdayOnceTheDayHasChanged() {
        val stopped = at(0, 23, 50)
        show(stopped)
        rule.onNodeWithText("stopped today at ${time(stopped)}:", substring = true).assertExists()
        today = TUESDAY.plusDays(1)
        rule.onNodeWithText("stopped yesterday at ${time(stopped)}:", substring = true).assertExists()
    }

    @Test
    fun aStopOfUnknownCauseIsWordedAsItsNoticeAndItsRowWordIt() {
        // The stop shown has no record of the process's exit, so its cause is not known.
        val stopped = at(1, 23, 50)
        show(stopped)
        val noticed = RecordingText.ending(context, SegmentEnding.Noted(EndingNote(segment = "20261127T091530Z-3f9a", notedWallMs = stopped)))
        assertEquals("Stopped unexpectedly (cause unknown)", noticed)
        rule.onNodeWithText("stopped yesterday at ${time(stopped)}: cause unknown. Resume it", substring = true).assertExists()
    }

    @Test
    fun anEarlierOneGivesItsDate() {
        val stopped = at(3, 23, 50)
        show(stopped)
        val date = RecordingText.date(context, stopped)
        rule.onNodeWithText("stopped on $date at ${time(stopped)}:", substring = true).assertExists()
    }

    @Test
    fun oneWithNoLineToDateItSaysOnlyThatItStopped() {
        val segment = "20261127T091530Z-3f9a"
        val unclean = UncleanEnd(
            RunningCapture(segment, File(context.cacheDir, "$segment.jsonl"), "A0B1C2D3", "Polar H10 A0B1C2D3", "00:11:22:33:44:55"),
            EndingNote(segment = segment, notedWallMs = System.currentTimeMillis(), lastLine = null),
        )
        rule.setContent { ResumeOffer(unclean, today, onResume = {}, onDismiss = {}) }
        rule.onNodeWithText("The recording with Polar H10 A0B1C2D3 stopped: ", substring = true).assertExists()
    }

    /**
     * Resume and Dismiss stay whole where they do not fit side by side, as on Main in a window 229 dp wide or
     * at twice the text size on a phone: Dismiss goes under Resume. In a plain row it broke inside the word.
     */
    @Test
    fun itsButtonsStayWholeInANarrowWindow() {
        val segment = "20261127T091530Z-3f9a"
        val unclean = UncleanEnd(
            RunningCapture(segment, File(context.cacheDir, "$segment.jsonl"), "A0B1C2D3", "Polar H10 A0B1C2D3", "00:11:22:33:44:55"),
            EndingNote(segment = segment, notedWallMs = System.currentTimeMillis(), lastLine = Stamp(wallMs = at(1, 23, 50), monoNs = 0)),
        )
        var across by mutableStateOf(229.dp)
        var scale by mutableStateOf(1f)
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = scale)) {
                JabjotjaiTheme {
                    // As Main's list holds it, inside its margins, and as tall as it needs, as a list lets it be
                    // however short the window: held to one 305 dp tall, Resume's text had no layout to check.
                    Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).requiredWidth(across).padding(horizontal = MaterialTheme.spacing.large)) {
                        ResumeOffer(unclean, today, onResume = {}, onDismiss = {})
                    }
                }
            }
        }
        for ((width, fontScale) in listOf(229.dp to 1f, 411.dp to 2f)) {
            across = width
            scale = fontScale
            rule.assertUnbroken("$width at a text size of $fontScale", context.getString(R.string.resume_resume), context.getString(R.string.resume_dismiss))
        }
    }

    private companion object {
        /** Main's today in these tests, a fixed day, so none of them depends on when it runs. */
        val TUESDAY: LocalDate = LocalDate.of(2026, 12, 1)
    }
}
