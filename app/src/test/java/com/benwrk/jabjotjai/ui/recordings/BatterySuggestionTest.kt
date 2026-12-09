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
import com.benwrk.jabjotjai.recordings.SegmentStartUps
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

    /**
     * What is suggested on a device that started up at [bootWallMs], by default before any of these
     * recordings, with the counts of start-ups [startUps] kept, by default none.
     */
    private fun suggested(
        recordings: List<Recording>,
        optimised: Boolean,
        answeredWallMs: Long?,
        bootWallMs: Long = 0,
        startUps: Map<String, SegmentStartUps> = emptyMap(),
    ): BatterySuggestion? = BatterySuggestion.of(recordings, optimised, answeredWallMs, bootWallMs, startUps)

    /** A recording of one segment, [id], stopped after a last line at 3000 and noted at 4000, with the exit [reasonCode], or none. */
    private fun stoppedAt3000(id: String, reasonCode: Int? = null): List<Recording> =
        listOf(Recording(listOf(segment(id, lastWallMs = 3000, ending = noted(id, notedWallMs = 4000, reasonCode, lastWallMs = 3000)))))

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

    // A restart leaves no record of the process's exit. Its stop used to be followed by the
    // suggestion, as any other without one is: after a restart on 2026-12-01, Main blamed battery
    // optimisation. Told here by the device's uptime, as for a segment with no counts of start-ups kept.
    @Test
    fun aRestartIsNotBlamedOnBatteryOptimisation() {
        // The device has started up since the last line: the restart that stopped it, or a later one.
        assertNull(suggested(stoppedAt3000("g"), optimised = true, answeredWallMs = 0, bootWallMs = 3001))
        assertNull(suggested(stoppedAt3000("g"), optimised = true, answeredWallMs = 0, bootWallMs = 900_000_000))
        // It has not: something else stopped it.
        assertEquals(BatterySuggestion.AfterStop(3000), suggested(stoppedAt3000("g"), optimised = true, answeredWallMs = 0, bootWallMs = 3000))
        // The operating system stopped it before the restart, and its record says so.
        assertEquals(
            BatterySuggestion.AfterStop(3000),
            suggested(stoppedAt3000("g", ApplicationExitInfo.REASON_LOW_MEMORY), optimised = true, answeredWallMs = 0, bootWallMs = 3001),
        )
    }

    // A restart of only Android's system process ends every app with no record of the exit, as a restart
    // of the device does, while the device's uptime runs on (decision 0058). Told by the uptime, its stop
    // read as one of unknown cause with no start-up since, and the suggestion and the offer both put it
    // down to battery optimisation.
    @Test
    fun aRestartOfOnlyTheSystemProcessIsNotBlamedOnBatteryOptimisation() {
        val restarted = mapOf("i" to SegmentStartUps(started = 12, noted = 13))
        // The device started up long before the segment, at 0: only the count moved on.
        assertNull(suggested(stoppedAt3000("i"), optimised = true, answeredWallMs = 0, bootWallMs = 0, startUps = restarted))
        val running = RunningCapture("i", File("i.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")
        val offered = UncleanEnd(running, EndingNote(segment = "i", notedWallMs = 4000, lastLine = Stamp(3000, 0)))
        assertFalse(offered.batteryMayBeWhy(restarted.getValue("i"), bootWallMs = 0))
        // Noted in the start-up it started in: nothing restarted.
        val noRestart = mapOf("i" to SegmentStartUps(started = 13, noted = 13))
        assertEquals(BatterySuggestion.AfterStop(3000), suggested(stoppedAt3000("i"), optimised = true, answeredWallMs = 0, startUps = noRestart))
        assertTrue(offered.batteryMayBeWhy(noRestart.getValue("i"), bootWallMs = 0))
        // The operating system stopped it before the restart, and its record says so.
        assertEquals(
            BatterySuggestion.AfterStop(3000),
            suggested(stoppedAt3000("i", ApplicationExitInfo.REASON_LOW_MEMORY), optimised = true, answeredWallMs = 0, startUps = restarted),
        )
    }

    // Told by the counts, a stop noticed before the device was restarted is not the restart's, though the
    // device has started up since its last line. Told by the uptime, it was taken for the restart's.
    @Test
    fun aStopNoticedBeforeALaterRestartMayStillBeBatteryOptimisations() {
        val noticedFirst = mapOf("j" to SegmentStartUps(started = 12, noted = 12))
        assertEquals(
            BatterySuggestion.AfterStop(3000),
            suggested(stoppedAt3000("j"), optimised = true, answeredWallMs = 0, bootWallMs = 900_000_000, startUps = noticedFirst),
        )
    }

    // Without both counts for the segment, as for one started before the app kept them, or one whose stop
    // was noted by such a version, the device's uptime tells, as before.
    @Test
    fun withoutBothCountsTheDevicesUptimeTells() {
        val kept = listOf<Map<String, SegmentStartUps>>(
            emptyMap(),
            mapOf("k" to SegmentStartUps(started = 12)),
            mapOf("another" to SegmentStartUps(started = 12, noted = 13)),
        )
        for (startUps in kept) {
            assertNull("$startUps", suggested(stoppedAt3000("k"), optimised = true, answeredWallMs = 0, bootWallMs = 3001, startUps = startUps))
            assertEquals(
                "$startUps",
                BatterySuggestion.AfterStop(3000),
                suggested(stoppedAt3000("k"), optimised = true, answeredWallMs = 0, bootWallMs = 3000, startUps = startUps),
            )
        }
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
            assertFalse(reason, ended.batteryMayBeWhy(startUps = null, bootWallMs = 0))
            assertFalse(reason, ended.batteryMayBeWhy(SegmentStartUps(started = 12, noted = 12), bootWallMs = 0))
        }
        // Without its `end` record and with no record of its exit, since the device last started up.
        val unknown = UncleanEnd(running, EndingNote(segment = "h", notedWallMs = 8_000, lastLine = Stamp(7_000, 8)))
        assertTrue(unknown.batteryMayBeWhy(startUps = null, bootWallMs = 0))
        assertFalse(unknown.batteryMayBeWhy(startUps = null, bootWallMs = 7_001))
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
