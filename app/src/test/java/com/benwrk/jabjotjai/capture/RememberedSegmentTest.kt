package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.SegmentEnding
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What the app remembers of the segment it captures, and when it forgets it. */
class RememberedSegmentTest {

    private val context = FakeContext()

    @After
    fun letGo() = CaptureRecovery.release()

    private fun remember(segment: String) = RunningCapture(segment, File("$segment.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55", pid = 42)
        .also { RunningCaptureStore.save(context, it) }

    @Test
    fun aSegmentIsRememberedWithNothingLeftOfTheOneBefore() {
        RunningCaptureStore.save(context, remember("stopped").copy(endReason = "error", capturingWallMs = 1, startUp = 2, noticedStartUp = 3, stopSaid = true))
        assertEquals(remember("captured"), RunningCaptureStore.load(context))
    }

    /**
     * The segment remembered before a starting one is kept beside it, all of it, so that a process killed
     * before the new one's file holds its first line leaves that one to offer (decision `0111`); and only
     * that one, not what was kept beside it in turn.
     */
    @Test
    fun theSegmentRememberedBeforeAStartingOneIsKeptBesideIt() {
        val stopped = remember("stopped").copy(endReason = "error", capturingWallMs = 1, startUp = 2, noticedStartUp = 3, stopSaid = true)
        RunningCaptureStore.save(context, stopped)
        val resumed = starting("resumed")
        assertEquals(resumed.copy(previous = stopped), RunningCaptureStore.load(context))
        // Saved again, as when a stop is said, it is still kept.
        CaptureRecovery.stopSaid(context, "resumed")
        assertEquals(resumed.copy(stopSaid = true, previous = stopped), RunningCaptureStore.load(context))

        val next = starting("next")
        assertEquals(next.copy(previous = resumed.copy(stopSaid = true)), RunningCaptureStore.load(context))
    }

    /** Until its first minute, by when its header is long written, or its end if that comes first. */
    @Test
    fun theSegmentKeptBesideAStartingOneGoesAtItsFirstMinuteOrItsEnd() {
        remember("stopped")
        val captured = starting("captured")
        RunningCaptureStore.stillCapturing(context, 61_000)
        assertEquals(captured.copy(capturingWallMs = 61_000), RunningCaptureStore.load(context))

        remember("stopped")
        val ended = starting("ended")
        CaptureRecovery.hold()
        CaptureRecovery.ended(context, "service_destroyed")
        assertEquals(ended.copy(endReason = "service_destroyed"), RunningCaptureStore.load(context))
    }

    /**
     * Kept beside the segment that resumes it, the segment is marked as a resume that did not happen, which
     * holds once it is remembered again, whether or not its stop had been said, until that is said; kept
     * beside a segment that does not continue it, as New recording's, it is not.
     */
    @Test
    fun theSegmentKeptBesideItsResumeIsMarkedAsOneThatDidNotHappenUntilThatIsSaid() {
        val stopped = remember("stopped").copy(stopSaid = true).also { RunningCaptureStore.save(context, it) }
        val resumed = starting("resumed", continues = "stopped")
        assertEquals(resumed.copy(previous = stopped.copy(resumeFailed = true)), RunningCaptureStore.load(context))
        // As recovery remembers it again once the resume is found never to have made its segment.
        RunningCaptureStore.save(context, stopped.copy(resumeFailed = true))
        CaptureRecovery.stopSaid(context, "stopped")
        assertEquals(stopped, RunningCaptureStore.load(context))

        val other = starting("other", continues = null)
        assertEquals(other.copy(previous = stopped), RunningCaptureStore.load(context))
    }

    /** Remembers [segment] as the capture service remembers a segment it starts, continuing [continues]. */
    private fun starting(segment: String, continues: String? = null): RunningCapture {
        val running = RunningCapture(segment, File("$segment.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55", pid = 7, startUp = 12)
        RunningCaptureStore.starting(context, running, continues)
        return running
    }

    @Test
    fun whenItWasLastCapturedIsKeptUpWithTheRest() {
        val captured = remember("captured").copy(capturingWallMs = 1_000, startUp = 12).also { RunningCaptureStore.save(context, it) }
        RunningCaptureStore.stillCapturing(context, 61_000)
        assertEquals(captured.copy(capturingWallMs = 61_000), RunningCaptureStore.load(context))
    }

    /** Its notice in the same start-up is no longer a start-up's, as when the app is opened after a force-stop. */
    @Test
    fun aStartUpActedOnIsNotNewAgain() {
        val startUp = StartUp(count = 12, deviceWallMs = 0, nowWallMs = 0)
        val stopped = remember("stopped").copy(startUp = 11, noticedStartUp = 12).also { RunningCaptureStore.save(context, it) }
        assertTrue(startUp.isNewTo(stopped))
        CaptureRecovery.actedOn(context, startUp.count)
        assertFalse(startUp.isNewTo(RunningCaptureStore.load(context)!!))
    }

    /**
     * Its stop said is kept with it, and only with it: a later segment starts unsaid, and nothing is marked
     * while this process captures one.
     */
    @Test
    fun aStopSaidIsKeptWithItsSegmentAndNoOther() {
        val stopped = remember("stopped")
        CaptureRecovery.stopSaid(context, "another")
        assertEquals(stopped, RunningCaptureStore.load(context))
        CaptureRecovery.stopSaid(context, "stopped")
        assertEquals(stopped.copy(stopSaid = true), RunningCaptureStore.load(context))

        CaptureRecovery.hold()
        val captured = remember("captured")
        assertEquals(false, RunningCaptureStore.load(context)?.stopSaid)
        CaptureRecovery.stopSaid(context, "captured")
        assertEquals(captured, RunningCaptureStore.load(context))
    }

    @Test
    fun theSegmentDeclinedIsForgotten() {
        remember("stopped")
        assertTrue(CaptureRecovery.forget(context) { it.segment == "stopped" })
        assertNull(RunningCaptureStore.load(context))
    }

    /**
     * The offer is declined and, before that is acted on, its recording is resumed: the segment
     * remembered by then is the one being captured, whose own stop must still be noticed.
     */
    @Test
    fun decliningAnOfferNeverForgetsTheSegmentItsRecordingWasResumedInto() {
        remember("stopped")
        CaptureRecovery.hold()
        val resumed = remember("resumed")
        assertFalse(CaptureRecovery.forget(context) { it.segment == "stopped" })
        // Nor one being captured, even asked for by name.
        assertFalse(CaptureRecovery.forget(context) { it.segment == "resumed" })
        assertEquals(resumed, RunningCaptureStore.load(context))

        CaptureRecovery.release()
        assertFalse(CaptureRecovery.forget(context) { it.segment == "stopped" })
        assertEquals(resumed, RunningCaptureStore.load(context))
    }

    @Test
    fun theSegmentStopEndedIsForgotten() {
        remember("captured")
        CaptureRecovery.hold()
        CaptureRecovery.stopped(context)
        assertNull(RunningCaptureStore.load(context))
    }

    /** It used to be forgotten as Stop's is, and its recording could not be resumed. */
    @Test
    fun theSegmentAnErrorEndedStaysRememberedWithWhy() {
        val captured = remember("captured")
        CaptureRecovery.hold()
        CaptureRecovery.ended(context, "error")
        assertEquals(captured.copy(endReason = "error"), RunningCaptureStore.load(context))
    }

    @Test
    fun anEndTheAppWroteItselfIsOfferedAndNeverResumesByItselfAndStopsLeavesNothingToOffer() {
        val running = remember("captured")
        for ((reason, cause) in mapOf("error" to StopCause.CAPTURING_FAILED, "service_destroyed" to StopCause.SERVICE_STOPPED)) {
            val unclean = UncleanEnd.of(running, EndRecord(wallMs = 7_000, monoNs = 8, reason = reason))
            assertEquals(cause, unclean?.cause)
            assertEquals(false, unclean?.resumesByItself)
            assertEquals(SegmentEnding.Ended(reason), unclean?.ending)
            assertEquals(Stamp(7_000, 8), unclean?.note?.lastLine)
        }
        assertNull(UncleanEnd.of(running, EndRecord(wallMs = 7_000, monoNs = 8, reason = "user_stop")))
    }

    /** A full disk can keep the `end` record out of the file, which is then noted later, with no exit or a later one's. */
    @Test
    fun whyTheAppEndedItOutweighsHowItsProcessEndedLater() {
        val ended = remember("captured").copy(endReason = "error")
        val note = EndingNote(segment = "captured", notedWallMs = 9_000, exit = ProcessExit("PACKAGE_UPDATED", 16, wallMs = 8_000))
        assertEquals(StopCause.CAPTURING_FAILED, UncleanEnd(ended, note).cause)
        assertFalse(UncleanEnd(ended, note).resumesByItself)
    }
}
