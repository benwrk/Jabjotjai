package com.benwrk.jabjotjai.ui.picker

import android.text.format.DateFormat
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.capture.UncleanEnd
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/**
 * The offer to resume says on which day the recording stopped as well as at what time, since it
 * can come the morning after a recording stopped in the night, and gives the time in the 12- or
 * 24-hour format the device is set to. Run on a device or an emulator; CI runs only the unit tests.
 */
@RunWith(AndroidJUnit4::class)
class ResumeOfferTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(stoppedWallMs: Long) {
        val segment = "20261127T091530Z-3f9a"
        val unclean = UncleanEnd(
            RunningCapture(segment, File(context.cacheDir, "$segment.jsonl"), "A0B1C2D3", "Polar H10 A0B1C2D3", "00:11:22:33:44:55"),
            EndingNote(segment = segment, notedWallMs = System.currentTimeMillis(), lastLine = Stamp(wallMs = stoppedWallMs, monoNs = 0)),
        )
        rule.setContent { ResumeOffer(unclean, onResume = {}, onDismiss = {}) }
    }

    /** [hour]:[minute] on the day [daysAgo] days before today, in the device's time zone. */
    private fun at(daysAgo: Long, hour: Int, minute: Int): Long =
        LocalDate.now().minusDays(daysAgo).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun time(wallMs: Long): String = DateFormat.getTimeFormat(context).format(Date(wallMs))

    @Test
    fun oneThatStoppedTodaySaysToday() {
        // A minute past midnight is today whenever the test runs.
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
        val date = DateFormat.getMediumDateFormat(context).format(Date(stopped))
        rule.onNodeWithText("stopped on $date at ${time(stopped)}:", substring = true).assertExists()
    }

    @Test
    fun oneWithNoLineToDateItSaysOnlyThatItStopped() {
        val segment = "20261127T091530Z-3f9a"
        val unclean = UncleanEnd(
            RunningCapture(segment, File(context.cacheDir, "$segment.jsonl"), "A0B1C2D3", "Polar H10 A0B1C2D3", "00:11:22:33:44:55"),
            EndingNote(segment = segment, notedWallMs = System.currentTimeMillis(), lastLine = null),
        )
        rule.setContent { ResumeOffer(unclean, onResume = {}, onDismiss = {}) }
        rule.onNodeWithText("The recording with Polar H10 A0B1C2D3 stopped: ", substring = true).assertExists()
    }
}
