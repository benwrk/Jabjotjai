package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.raw.EcgRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The last seconds of ECG behind Main's live strip (`docs/spec.md` `running-card`): drawn only from samples
 * that arrived, broken where samples are missing, and empty, never flat, once frames stop.
 */
class EcgTailTest {

    private val second = 1_000_000_000L
    private val step = second / 130

    /** A frame of [count] samples from [firstNs] on the sensor's clock, arriving at [arrivedNs] on the device's. */
    private fun frame(firstNs: Long, count: Int, arrivedNs: Long, uV: Int = 100) =
        EcgRecord(wallMs = 0, monoNs = arrivedNs, tNs = List(count) { firstNs + it * step }, uV = List(count) { uV })

    @Test
    fun nothingArrivedIsNothingToDraw() {
        assertNull(EcgTail().runsAt(10 * second))
    }

    @Test
    fun theStripEndsADelayBehindTheNewestSampleAtItsArrival() {
        val tail = EcgTail()
        tail.add(frame(firstNs = 0, count = 130 * 6, arrivedNs = 100 * second))
        val newest = (130 * 6 - 1) * step
        val runs = requireNotNull(tail.runsAt(100 * second))
        assertEquals(newest - EcgTail.DELAY_NS - EcgTail.SPAN_NS, runs.frame.startNs)
        assertTrue(runs.runs.single().last().first <= newest - EcgTail.DELAY_NS)
    }

    @Test
    fun theStripMovesOnWithTheTimeSinceTheNewestFrameArrivedButNeverPastIt() {
        val tail = EcgTail()
        tail.add(frame(firstNs = 0, count = 130 * 6, arrivedNs = 100 * second))
        val newest = (130 * 6 - 1) * step
        val halfASecondOn = requireNotNull(tail.runsAt(100 * second + second / 2))
        assertEquals(newest - EcgTail.DELAY_NS / 2 - EcgTail.SPAN_NS, halfASecondOn.frame.startNs)
        // Two seconds on, past the delay, it waits at the newest sample rather than drawing ahead.
        val twoSecondsOn = requireNotNull(tail.runsAt(100 * second + 2 * second))
        assertEquals(newest - EcgTail.SPAN_NS, twoSecondsOn.frame.startNs)
    }

    @Test
    fun missingSamplesBreakTheTraceRatherThanJoinIt() {
        val tail = EcgTail()
        tail.add(frame(firstNs = 0, count = 130 * 3, arrivedNs = 100 * second))
        // A second of samples lost, then three more seconds.
        tail.add(frame(firstNs = 4 * second, count = 130 * 3, arrivedNs = 101 * second))
        val runs = requireNotNull(tail.runsAt(101 * second))
        assertEquals(2, runs.runs.size)
    }

    /**
     * A frame lost while the sensor stayed connected: the SDK spreads the frame after it back over the
     * hole, so its samples step by two periods, 15 ms, well under the step that breaks the trace. Found as
     * the monitor finds it ([com.benwrk.jabjotjai.raw.FrameHoles]), the trace breaks at the hole, and the
     * frame after it is drawn as its samples were taken, a period apart, up to its own timestamp, not slowed
     * across the hole.
     */
    @Test
    fun aFrameSpreadOverAHoleBreaksTheTraceAndIsDrawnAsTaken() {
        val tail = EcgTail()
        val samples = 73
        tail.add(frame(firstNs = 0, count = samples, arrivedNs = 100 * second))
        val beforeHole = (samples - 1) * step
        // One frame of 73 samples lost; the next stamped back over both, two periods apart.
        val spread = List(samples) { beforeHole + (it + 1) * 2 * step }
        tail.add(EcgRecord(wallMs = 0, monoNs = 101 * second, tNs = spread, uV = List(samples) { 100 }))
        // Then two seconds as they came, so the strip, a second behind the newest, shows the hole.
        val after = spread.last()
        tail.add(EcgRecord(wallMs = 0, monoNs = 103 * second, tNs = List(260) { after + (it + 1) * step }, uV = List(260) { 100 }))
        val runs = requireNotNull(tail.runsAt(103 * second)).runs
        assertEquals("runs ${runs.map { it.first().first to it.last().first }}", 2, runs.size)
        val (before, from) = runs
        assertEquals(beforeHole, before.last().first)
        // The frame after the hole, retimed: a period apart, ending at its own timestamp.
        val retimed = from.take(samples)
        assertEquals(after, retimed.last().first)
        assertTrue(
            "steps ${retimed.zipWithNext { a, b -> b.first - a.first }.distinct()}",
            retimed.zipWithNext().all { (a, b) -> abs(b.first - a.first - step) <= 1 },
        )
    }

    @Test
    fun readingAgainFromFurtherBackStartsTheTailAgainRatherThanDrawingBackInTime() {
        val tail = EcgTail()
        tail.add(frame(firstNs = 0, count = 130 * 3, arrivedNs = 100 * second))
        // As when the app comes back and reads from near the file's end again: a frame already held.
        tail.add(frame(firstNs = second, count = 130 * 3, arrivedNs = 101 * second))
        val runs = requireNotNull(tail.runsAt(101 * second))
        val samples = runs.runs.single()
        assertEquals(second, samples.first().first)
        assertTrue(samples.zipWithNext().all { (earlier, later) -> later.first > earlier.first })
    }

    @Test
    fun framesArrivingUnevenlyMoveTheStripEvenlyAndNeverBack() {
        val tail = EcgTail()
        val frameSamples = 73
        val frameNs = frameSamples * step
        // Alternately 40 ms late and 40 ms early: on the test phone a frame's arrival moved by up to
        // 83 ms against its samples from one frame to the next.
        val arrivals = List(40) { f -> 100 * second + (f + 1) * frameNs + if (f % 2 == 0) 40_000_000L else -40_000_000L }
        val drawEveryNs = second / 60
        var added = 0
        var previousEnd: Long? = null
        var drawnAt = 100 * second
        while (drawnAt < arrivals.last()) {
            while (added < arrivals.size && arrivals[added] <= drawnAt) {
                tail.add(frame(firstNs = added * frameNs, count = frameSamples, arrivedNs = arrivals[added]))
                added++
            }
            val end = tail.runsAt(drawnAt)?.let { it.frame.startNs + EcgTail.SPAN_NS }
            // Checked once the strip is under way, two seconds in.
            if (end != null && previousEnd != null && drawnAt > 102 * second) {
                val moved = end - previousEnd
                assertTrue("moved back by ${-moved} ns at $drawnAt", moved >= 0)
                assertTrue("moved $moved ns in $drawEveryNs ns at $drawnAt", moved <= drawEveryNs * (1 + EcgTail.MAX_STEER) + 1)
            }
            if (end != null) previousEnd = end
            drawnAt += drawEveryNs
        }
        assertTrue(previousEnd != null)
    }

    @Test
    fun theHeightNarrowsGraduallyOnceALargerBeatHasPassed() {
        val tail = EcgTail()
        // Six seconds of 100 µV with one 5,000 µV sample at 1 s, just inside the strip's start.
        val count = 130 * 6
        tail.add(EcgRecord(wallMs = 0, monoNs = 100 * second, tNs = List(count) { it * step }, uV = List(count) { if (it == 130) 5_000 else 100 }))
        assertEquals(5_000f, requireNotNull(tail.runsAt(100 * second)).frame.highUv)
        // A display frame later the large sample has left the strip, which still allows for most of it.
        val frameNs = second / 60
        val justPassed = requireNotNull(tail.runsAt(100 * second + frameNs)).frame
        assertTrue(justPassed.startNs > 130 * step)
        assertTrue("narrowed to ${justPassed.highUv} at once", justPassed.highUv > 4_000f)
        var highUv = justPassed.highUv
        var drawnAt = 100 * second + frameNs
        while (drawnAt < 100 * second + 3 * EcgTail.NARROW_NS / 2) {
            drawnAt += frameNs
            highUv = requireNotNull(tail.runsAt(drawnAt)).frame.highUv
        }
        assertTrue("still $highUv after ${3 * EcgTail.NARROW_NS / 2} ns", highUv < 1_500f)
    }

    @Test
    fun framesStoppingLeavesTheStripEmptyRatherThanFlat() {
        val tail = EcgTail()
        tail.add(frame(firstNs = 0, count = 130 * 6, arrivedNs = 100 * second))
        assertNotNull(tail.runsAt(100 * second + EcgTail.STALE_NS))
        assertNull(tail.runsAt(100 * second + EcgTail.STALE_NS + 1))
    }
}
