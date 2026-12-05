package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

class SweepTest {

    private val window = 1_000L
    private val noErase = 0L

    @Test
    fun aContinuousTraceIsOneRun() {
        val t = longArrayOf(100, 110, 120, 130)
        assertEquals(listOf(0..3), Sweep.runs(t, cursorNs = 130, windowNs = window, eraseNs = noErase, maxJoinNs = 50))
    }

    @Test
    fun samplesAfterTheCursorAreNotDrawnYet() {
        val t = longArrayOf(100, 110, 120, 130)
        assertEquals(listOf(0..1), Sweep.runs(t, cursorNs = 115, windowNs = window, eraseNs = noErase, maxJoinNs = 50))
    }

    @Test
    fun samplesOlderThanOneWindowAndTheEraseGapAreNotDrawn() {
        val t = longArrayOf(100, 200, 300, 1_150, 1_160)
        // The window ends at 1160 and starts 1000 earlier, plus a 100 erase gap: only 300 and later remain.
        assertEquals(listOf(2..2, 3..4), Sweep.runs(t, cursorNs = 1_160, windowNs = window, eraseNs = 100, maxJoinNs = 2_000))
    }

    @Test
    fun theLineBreaksWhereTheSweepWrapsToTheLeftEdge() {
        val t = longArrayOf(980, 990, 1_000, 1_010)
        assertEquals(listOf(0..1, 2..3), Sweep.runs(t, cursorNs = 1_010, windowNs = window, eraseNs = noErase, maxJoinNs = 50))
    }

    @Test
    fun aGapInTheDataIsDrawnAsABreakNotJoinedAcross() {
        val t = longArrayOf(100, 110, 400, 410)
        assertEquals(listOf(0..1, 2..3), Sweep.runs(t, cursorNs = 410, windowNs = window, eraseNs = noErase, maxJoinNs = 50))
    }

    /** It once stopped at the newest sample, which left the last sweep standing through a whole gap. */
    @Test
    fun theCursorRunsBehindTheNewestSampleAndGoesOnPastItWhileNothingArrives() {
        val timing = FrameTiming(lastSampleTNs = 10_000, receivedMonoNs = 500)
        assertEquals(9_000, Sweep.cursorNs(timing, nowMonoNs = 500, latencyNs = 1_000))
        assertEquals(9_400, Sweep.cursorNs(timing, nowMonoNs = 900, latencyNs = 1_000))
        assertEquals(13_500, Sweep.cursorNs(timing, nowMonoNs = 5_000, latencyNs = 1_000))
    }

    @Test
    fun aGapIsDrawnBlankForAsLongAsItLastsWhetherSweepingOrScrolling() {
        // A sample every 0.1 s up to 10 s, the last arriving at once, and then nothing.
        val samples = LongArray(100) { (it + 1) * s / 10 }
        val timing = FrameTiming(lastSampleTNs = 10 * s, receivedMonoNs = 100 * s)
        for (display in TraceDisplay.entries) {
            fun drawnAfter(seconds: Long): Double {
                val cursor = Sweep.cursorNs(timing, nowMonoNs = (100 + seconds) * s)
                return TraceStrip(cursor, rowNs = 4 * s, rows = 1, display).runs(samples).sumOf { it.count() }.toDouble()
            }
            assertEquals("$display: the gap is a quarter of the row", 30.0, drawnAfter(2), 1.0)
            assertEquals("$display: and then three quarters", 10.0, drawnAfter(4), 1.0)
            assertEquals("$display: and then all of it", 0.0, drawnAfter(6), 0.0)
        }
    }

    @Test
    fun xIsTheSensorTimeModuloTheWindow() {
        assertEquals(0.25f, Sweep.xFraction(1_250, window), 0f)
        assertEquals(0f, Sweep.xFraction(2_000, window), 0f)
    }

    @Test
    fun aSweepAcross150MillimetresLastsSixSecondsAt25AndThreeAt50() {
        assertEquals(6_000_000_000L, Sweep.windowNs(150f, mmPerSecond = 25f))
        assertEquals(3_000_000_000L, Sweep.windowNs(150f, mmPerSecond = 50f))
    }

    @Test
    fun theSlowestSweepAcrossALargeTabletFitsInWhatTheModelKeeps() {
        assertEquals(true, Sweep.windowNs(250f, SweepSpeed.MM_6_25.mmPerSecond) <= MonitorModel.DEFAULT_KEEP_NS)
    }

    @Test
    fun aCascadeFoldsOneLongSweepIntoRowsTopToBottom() {
        val rowNs = 10L
        // Halfway across the first, second and third row of three.
        assertEquals(0.5f, Sweep.cascadeAcross(5, rowNs, rows = 3), 1e-4f)
        assertEquals(1.5f, Sweep.cascadeAcross(15, rowNs, rows = 3), 1e-4f)
        assertEquals(2.5f, Sweep.cascadeAcross(25, rowNs, rows = 3), 1e-4f)
        // After the bottom row the sweep goes back to the top.
        assertEquals(0.5f, Sweep.cascadeAcross(35, rowNs, rows = 3), 1e-4f)
        // One row is the ordinary sweep.
        assertEquals(0.5f, Sweep.cascadeAcross(15, rowNs, rows = 1), 1e-4f)
    }

    private val s = 1_000_000_000L

    @Test
    fun aScrollDrawsItsNewestMomentAtTheRightEdgeOfItsLastRowAndTheRestBehindIt() {
        // Two rows of 6 s, the newest moment at 100 s: the strip runs from 88 s, at the top left.
        val strip = TraceStrip(newestNs = 100 * s, rowNs = 6 * s, rows = 2, TraceDisplay.SCROLL)
        assertEquals(2f, strip.along(100 * s), 1e-6f)
        assertEquals(1f, strip.along(94 * s), 1e-6f)
        assertEquals(0.5f, strip.along(91 * s), 1e-6f)
        // A scroll has no blank stretch: the whole strip is shown.
        assertEquals(88 * s, strip.fromNs)
        // Three seconds later the same sample has moved half a row left, as a sweep's never does.
        assertEquals(0.5f, TraceStrip(newestNs = 103 * s, rowNs = 6 * s, rows = 2, TraceDisplay.SCROLL).along(94 * s), 1e-6f)
        assertEquals(
            TraceStrip(100 * s, 6 * s, 2, TraceDisplay.SWEEP).along(94 * s),
            TraceStrip(103 * s, 6 * s, 2, TraceDisplay.SWEEP).along(94 * s),
            0f,
        )
    }

    @Test
    fun aSweepLeavesABlankStretchAheadOfItsCursor() {
        val strip = TraceStrip(newestNs = 100 * s, rowNs = 4 * s, rows = 2, TraceDisplay.SWEEP)
        // A fortieth of a row, 0.1 s, ahead of the cursor erases the sweep before.
        assertEquals(92 * s + 100_000_000L, strip.fromNs)
    }

    @Test
    fun aTimeReadOffAScrollIsWhereItDrawsIt() {
        val strip = TraceStrip(newestNs = 1_000 * s + 123_456_789L, rowNs = 6 * s, rows = 3, TraceDisplay.SCROLL)
        assertEquals(strip.newestNs, strip.timeAt(row = 2, fraction = 1f))
        for (t in listOf(strip.newestNs - 100_000_000L, strip.newestNs - 7 * s, strip.newestNs - 17 * s)) {
            val along = strip.along(t)
            val row = along.toInt()
            // Within 50 microseconds: a position across the row is a float.
            assertEquals(t.toDouble(), strip.timeAt(row, along - row).toDouble(), 50_000.0)
        }
    }

    @Test
    fun aScrollIsNotBrokenWhereASweepWouldWrapToTheLeftEdge() {
        val t = longArrayOf(980, 990, 1_000, 1_010)
        assertEquals(listOf(0..3), TraceStrip(newestNs = 1_010, rowNs = 1_000, rows = 1, TraceDisplay.SCROLL).runs(t, maxJoinNs = 50))
        assertEquals(listOf(0..1, 2..3), TraceStrip(newestNs = 1_010, rowNs = 1_000, rows = 1, TraceDisplay.SWEEP).runs(t, maxJoinNs = 50))
    }
}
