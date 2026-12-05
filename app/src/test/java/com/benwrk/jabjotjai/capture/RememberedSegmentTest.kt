package com.benwrk.jabjotjai.capture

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
    fun letGo() = CaptureRecovery.release(context, ended = false)

    private fun remember(segment: String) = RunningCapture(segment, File("$segment.jsonl"), "600D732D", "Polar H10 600D732D", "00:11:22:33:44:55", pid = 42)
        .also { RunningCaptureStore.save(context, it) }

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

        CaptureRecovery.release(context, ended = false)
        assertFalse(CaptureRecovery.forget(context) { it.segment == "stopped" })
        assertEquals(resumed, RunningCaptureStore.load(context))
    }
}
