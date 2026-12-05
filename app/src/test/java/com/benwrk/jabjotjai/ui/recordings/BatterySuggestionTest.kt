package com.benwrk.jabjotjai.ui.recordings

import android.app.ApplicationExitInfo
import com.benwrk.jabjotjai.capture.CaptureService
import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.capture.UncleanEnd
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.Segment
import com.benwrk.jabjotjai.recordings.SegmentEnding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    /**
     * Ended without its `end` record after a last line at [lastWallMs], noted at [notedWallMs], with the
     * exit [reasonCode], or no record of the exit.
     */
    private fun noted(id: String, notedWallMs: Long, reasonCode: Int?, lastWallMs: Long = notedWallMs): SegmentEnding = SegmentEnding.Noted(
        EndingNote(
            segment = id,
            notedWallMs = notedWallMs,
            lastLine = Stamp(lastWallMs, 0),
            exit = reasonCode?.let { ProcessExit(reason = "", reasonCode = it, wallMs = notedWallMs) },
        ),
    )

    /** What is suggested on a device that started up at [bootWallMs], by default before any of these recordings. */
    private fun suggested(recordings: List<Recording>, optimised: Boolean, answeredWallMs: Long?, bootWallMs: Long = 0): BatterySuggestion? =
        BatterySuggestion.of(recordings, optimised, answeredWallMs, bootWallMs)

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
        assertNull(suggested(listOf(stoppedBySystem), optimised = false, answeredWallMs = null))
        assertNull(suggested(listOf(stoppedBySystem), optimised = false, answeredWallMs = 0))
    }

    @Test
    fun itIsSuggestedOnceUntilAnswered() {
        assertEquals(BatterySuggestion.FirstRun, suggested(emptyList(), optimised = true, answeredWallMs = null))
        assertNull(suggested(emptyList(), optimised = true, answeredWallMs = 100))
    }

    @Test
    fun aStopNotedAfterTheAnswerBringsItBackWithWhenTheAppWasStopped() {
        assertEquals(BatterySuggestion.AfterStop(1000), suggested(listOf(stoppedBySystem), optimised = true, answeredWallMs = 1999))
    }

    @Test
    fun aStopNotedBeforeTheAnswerDoesNot() {
        assertNull(suggested(listOf(stoppedBySystem), optimised = true, answeredWallMs = 2000))
    }

    @Test
    fun aStopWithNoRecordOfWhyCountsAndOneTheUserCausedDoesNot() {
        val unknown = Recording(listOf(segment("c", lastWallMs = 3000, ending = noted("c", notedWallMs = 4000, reasonCode = null))))
        val forceStopped = Recording(
            listOf(segment("d", lastWallMs = 3000, ending = noted("d", notedWallMs = 4000, reasonCode = ApplicationExitInfo.REASON_USER_REQUESTED))),
        )
        assertEquals(BatterySuggestion.AfterStop(3000), suggested(listOf(unknown), optimised = true, answeredWallMs = 0))
        assertNull(suggested(listOf(forceStopped), optimised = true, answeredWallMs = 0))
    }

    // A restart leaves no record of the process's exit. Until 2026-12-05 its stop was followed by the
    // suggestion, as any other without one is: after a restart on 2026-12-01, Main blamed battery
    // optimisation.
    @Test
    fun aRestartIsNotBlamedOnBatteryOptimisation() {
        fun stoppedAt3000(reasonCode: Int?) =
            listOf(Recording(listOf(segment("g", lastWallMs = 3000, ending = noted("g", notedWallMs = 4000, reasonCode, lastWallMs = 3000)))))

        // The device has started up since the last line: the restart that stopped it, or a later one.
        assertNull(suggested(stoppedAt3000(null), optimised = true, answeredWallMs = 0, bootWallMs = 3001))
        assertNull(suggested(stoppedAt3000(null), optimised = true, answeredWallMs = 0, bootWallMs = 900_000_000))
        // It has not: something else stopped it.
        assertEquals(BatterySuggestion.AfterStop(3000), suggested(stoppedAt3000(null), optimised = true, answeredWallMs = 0, bootWallMs = 3000))
        // The operating system stopped it before the restart, and its record says so.
        assertEquals(
            BatterySuggestion.AfterStop(3000),
            suggested(stoppedAt3000(ApplicationExitInfo.REASON_LOW_MEMORY), optimised = true, answeredWallMs = 0, bootWallMs = 3001),
        )
    }

    @Test
    fun aChangedPermissionIsNotBlamedOnBatteryOptimisation() {
        val revoked = Recording(
            listOf(segment("f", lastWallMs = 3000, ending = noted("f", notedWallMs = 4000, reasonCode = ApplicationExitInfo.REASON_PERMISSION_CHANGE))),
        )
        assertNull(suggested(listOf(revoked), optimised = true, answeredWallMs = 0))
    }

    // An end the app wrote itself is offered with a note made from its `end` record, which has no exit
    // in it, so read as a note alone it looked like a stop of unknown cause after the last start-up.
    @Test
    fun aRecordingTheAppEndedItselfIsNotPutDownToBatteryOptimisationInTheOffer() {
        val running = RunningCapture("h", File("h.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")
        for (reason in listOf(CaptureService.STOP_ON_ERROR, CaptureService.STOP_SERVICE_DESTROYED)) {
            val ended = requireNotNull(UncleanEnd.of(running, EndRecord(wallMs = 7_000, monoNs = 8, reason = reason)))
            assertFalse(reason, ended.batteryMayBeWhy(bootWallMs = 0))
        }
        // Without its `end` record and with no record of its exit, since the device last started up.
        val unknown = UncleanEnd(running, EndingNote(segment = "h", notedWallMs = 8_000, lastLine = Stamp(7_000, 8)))
        assertTrue(unknown.batteryMayBeWhy(bootWallMs = 0))
        assertFalse(unknown.batteryMayBeWhy(bootWallMs = 7_001))
    }

    @Test
    fun theLatestStopIsTheOneNamed() {
        val later = Recording(
            listOf(segment("e", lastWallMs = 8000, ending = noted("e", notedWallMs = 9000, reasonCode = ApplicationExitInfo.REASON_SIGNALED))),
        )
        assertEquals(BatterySuggestion.AfterStop(8000), suggested(listOf(later, stoppedBySystem), optimised = true, answeredWallMs = 0))
        assertEquals(BatterySuggestion.AfterStop(8000), suggested(listOf(stoppedBySystem, later), optimised = true, answeredWallMs = 0))
    }
}
