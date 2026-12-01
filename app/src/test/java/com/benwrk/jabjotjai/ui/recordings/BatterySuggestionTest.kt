package com.benwrk.jabjotjai.ui.recordings

import android.app.ApplicationExitInfo
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.Segment
import com.benwrk.jabjotjai.recordings.SegmentEnding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class BatterySuggestionTest {

    private fun segment(id: String, lastWallMs: Long, ending: SegmentEnding): Segment = Segment(
        file = File("$id.jsonl"),
        header = Samples.header.copy(segment = id, start = Stamp(lastWallMs - 60_000, 0)),
        bytes = 0,
        last = Stamp(lastWallMs, 0),
        ending = ending,
    )

    /** Ended without its `end` record, noted at [notedWallMs], with the exit [reasonCode], or no record of the exit. */
    private fun noted(id: String, notedWallMs: Long, reasonCode: Int?): SegmentEnding = SegmentEnding.Noted(
        EndingNote(segment = id, notedWallMs = notedWallMs, exit = reasonCode?.let { ProcessExit(reason = "", reasonCode = it, wallMs = notedWallMs) }),
    )

    private val stopped = SegmentEnding.Ended("user_stop")

    /** A recording the operating system stopped at 1000, noted at 2000, and resumed until 5000. */
    private val stoppedBySystem = Recording(
        listOf(
            segment("a", lastWallMs = 1000, ending = noted("a", notedWallMs = 2000, reasonCode = ApplicationExitInfo.REASON_LOW_MEMORY)),
            segment("b", lastWallMs = 5000, ending = stopped),
        ),
    )

    @Test
    fun nothingIsSuggestedWhileBatteryOptimisationIsOff() {
        assertNull(BatterySuggestion.of(listOf(stoppedBySystem), optimised = false, answeredWallMs = null))
        assertNull(BatterySuggestion.of(listOf(stoppedBySystem), optimised = false, answeredWallMs = 0))
    }

    @Test
    fun itIsSuggestedOnceUntilAnswered() {
        assertEquals(BatterySuggestion.FirstRun, BatterySuggestion.of(emptyList(), optimised = true, answeredWallMs = null))
        assertNull(BatterySuggestion.of(emptyList(), optimised = true, answeredWallMs = 100))
    }

    @Test
    fun aStopNotedAfterTheAnswerBringsItBackWithWhenTheAppWasStopped() {
        assertEquals(BatterySuggestion.AfterStop(1000), BatterySuggestion.of(listOf(stoppedBySystem), optimised = true, answeredWallMs = 1999))
    }

    @Test
    fun aStopNotedBeforeTheAnswerDoesNot() {
        assertNull(BatterySuggestion.of(listOf(stoppedBySystem), optimised = true, answeredWallMs = 2000))
    }

    @Test
    fun aStopWithNoRecordOfWhyCountsAndOneTheUserCausedDoesNot() {
        val unknown = Recording(listOf(segment("c", lastWallMs = 3000, ending = noted("c", notedWallMs = 4000, reasonCode = null))))
        val forceStopped = Recording(
            listOf(segment("d", lastWallMs = 3000, ending = noted("d", notedWallMs = 4000, reasonCode = ApplicationExitInfo.REASON_USER_REQUESTED))),
        )
        assertEquals(BatterySuggestion.AfterStop(3000), BatterySuggestion.of(listOf(unknown), optimised = true, answeredWallMs = 0))
        assertNull(BatterySuggestion.of(listOf(forceStopped), optimised = true, answeredWallMs = 0))
    }

    @Test
    fun aChangedPermissionIsNotBlamedOnBatteryOptimisation() {
        val revoked = Recording(
            listOf(segment("f", lastWallMs = 3000, ending = noted("f", notedWallMs = 4000, reasonCode = ApplicationExitInfo.REASON_PERMISSION_CHANGE))),
        )
        assertNull(BatterySuggestion.of(listOf(revoked), optimised = true, answeredWallMs = 0))
    }

    @Test
    fun theLatestStopIsTheOneNamed() {
        val later = Recording(
            listOf(segment("e", lastWallMs = 8000, ending = noted("e", notedWallMs = 9000, reasonCode = ApplicationExitInfo.REASON_SIGNALED))),
        )
        assertEquals(BatterySuggestion.AfterStop(8000), BatterySuggestion.of(listOf(later, stoppedBySystem), optimised = true, answeredWallMs = 0))
        assertEquals(BatterySuggestion.AfterStop(8000), BatterySuggestion.of(listOf(stoppedBySystem, later), optimised = true, answeredWallMs = 0))
    }
}
