package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.recordings.SegmentStartUps
import com.benwrk.jabjotjai.recordings.StartUpCounts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** The counts of start-ups kept for each segment, for the battery suggestion and the offer (decision `0120`). */
class StartUpCountsTest {

    private val context = FakeContext()

    @After
    fun letGo() = CaptureRecovery.release()

    private fun running(segment: String, startUp: Int) =
        RunningCapture(segment, File("$segment.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55", pid = 42, startUp = startUp)

    /**
     * Kept apart from what the app remembers of the segment, which the boot receiver writes over once it
     * has acted on a start-up and a resume replaces, so that the stop a resume continued can still be told
     * a restart's long after.
     */
    @Test
    fun aSegmentsCountsOutliveItsResumeWhereWhatIsRememberedOfItDoesNot() {
        val stopped = "20261209T010000Z-aaaa"
        StartUpCounts.started(context, stopped, 12)
        RunningCaptureStore.save(context, running(stopped, 12))
        // A restart: its stop noted in the next start-up, which the boot receiver then acts on, and resumes.
        StartUpCounts.noted(context, stopped, 13)
        CaptureRecovery.actedOn(context, 13)
        assertEquals("what is remembered no longer shows the start-up it started in", 13, RunningCaptureStore.load(context)?.startUp)
        val resumed = "20261209T010500Z-bbbb"
        RunningCaptureStore.starting(context, running(resumed, 13), continues = stopped)
        StartUpCounts.started(context, resumed, 13)
        // Its first minute, by which the segment it continues is no longer kept beside it.
        RunningCaptureStore.stillCapturing(context, 61_000)
        val remembered = RunningCaptureStore.load(context)
        assertEquals(resumed, remembered?.segment)
        assertNull(remembered?.previous)

        assertEquals(mapOf(stopped to SegmentStartUps(12, noted = 13), resumed to SegmentStartUps(13)), StartUpCounts.all(context))
        assertEquals(true, StartUpCounts.all(context).getValue(stopped).startedUpSince)
        // Noted once: a later look at the same stop does not move it on.
        StartUpCounts.noted(context, stopped, 14)
        assertEquals(SegmentStartUps(12, noted = 13), StartUpCounts.all(context)[stopped])
        // Nor is one made up for a segment that has no entry, as one started by an earlier version.
        StartUpCounts.noted(context, "20261208T230000Z-cccc", 13)
        assertNull(StartUpCounts.all(context)["20261208T230000Z-cccc"])
    }

    /** Once nothing will ask: its segment ended by Stop or binned, or its stop answered. */
    @Test
    fun anEntryGoesWhenItsSegmentIsForgottenOrItsNotedStopAnswered() {
        StartUpCounts.started(context, "a", 1)
        StartUpCounts.started(context, "b", 1)
        StartUpCounts.started(context, "c", 2)
        StartUpCounts.forget(context, listOf("a"))
        assertEquals(setOf("b", "c"), StartUpCounts.all(context).keys)

        // The suggestion answered: b's stop, noted, is answered with it; c, still running, is not.
        StartUpCounts.noted(context, "b", 2)
        StartUpCounts.answered(context)
        assertEquals(mapOf("c" to SegmentStartUps(2)), StartUpCounts.all(context))
    }

    /** So that entries nothing removes, as for a start that failed before its file was made, cannot pile up. */
    @Test
    fun atMostSoManyAreKeptTheOldestGoingFirst() {
        // Ids as segments are named, oldest first.
        val segments = (1..StartUpCounts.MAX_KEPT + 3).map { "20261209T${it.toString().padStart(6, '0')}Z-0000" }
        for (segment in segments) StartUpCounts.started(context, segment, 7)
        val kept = StartUpCounts.all(context)
        assertEquals(StartUpCounts.MAX_KEPT, kept.size)
        assertEquals(segments.drop(3).toSet(), kept.keys)
    }

    /** One that cannot be read is left out, as one never kept, and the uptime tells its stop. */
    @Test
    fun anEntryThatCannotBeReadIsLeftOut() {
        StartUpCounts.started(context, "a", 1)
        context.getSharedPreferences("start_ups", 0).edit().putString("b", "one").putString("c", "1,2,3").commit()
        assertEquals(mapOf("a" to SegmentStartUps(1)), StartUpCounts.all(context))
    }
}
