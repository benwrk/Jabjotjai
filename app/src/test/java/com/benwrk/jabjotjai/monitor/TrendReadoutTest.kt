package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrendReadoutTest {

    private val s = 1_000_000_000L

    /** The time row [row] of a one-minute heart-rate trace of [rows] rows shows [fraction] of the way across it at [nowNs]. */
    private fun timeAt(display: TraceDisplay, fraction: Float, nowNs: Long, row: Int = 0, rows: Int = 1): Long =
        ChartTrace(TraceSignal.HR, rows = rows, display = display, span = TrendSpan.MIN_1).trendStrip(nowNs).timeAt(row, fraction)

    @Test
    fun aScrollingTraceShowsTheNewestTimeAtItsRightEdge() {
        assertEquals(600 * s, timeAt(TraceDisplay.SCROLL, 1f, 600 * s))
        assertEquals(570 * s, timeAt(TraceDisplay.SCROLL, 0.5f, 600 * s))
        assertEquals(540 * s, timeAt(TraceDisplay.SCROLL, 0f, 600 * s))
    }

    @Test
    fun aSweepShowsThisSweepLeftOfItsCursorAndTheOneBeforeRightOfIt() {
        // 90 s into one-minute sweeps, the cursor is halfway across.
        assertEquals(75 * s, timeAt(TraceDisplay.SWEEP, 0.25f, 90 * s))
        assertEquals(45 * s, timeAt(TraceDisplay.SWEEP, 0.75f, 90 * s))
    }

    @Test
    fun aSweepOfSeveralRowsReadsAcrossThemAsOneStrip() {
        // Two one-minute rows, 150 s in: the cursor is halfway across the top row.
        assertEquals(135 * s, timeAt(TraceDisplay.SWEEP, 0.25f, 150 * s, row = 0, rows = 2))
        assertEquals(90 * s, timeAt(TraceDisplay.SWEEP, 0.5f, 150 * s, row = 1, rows = 2))
    }

    @Test
    fun aTimeReadOffASweepIsWhereTheTraceDrawsIt() {
        val now = 1_000 * s + 123_456_789L
        for (t in listOf(now - s, now - 20 * s, now - 40 * s)) {
            val along = Sweep.cascadeAcross(t, TrendSpan.MIN_1.ns, 3)
            assertEquals(1, along.toInt())
            // Within 50 microseconds: a position across the row is a float.
            val read = timeAt(TraceDisplay.SWEEP, along - 1, now, row = 1, rows = 3)
            assertEquals(t.toDouble(), read.toDouble(), 50_000.0)
        }
    }

    private fun trend(vararg points: Pair<Long, Int>): TrendSnapshot {
        val series = TrendSeries()
        for ((t, value) in points) if (value == TrendSnapshot.BREAK) series.breakAt(t) else series.append(t, value)
        return series.snapshot()
    }

    @Test
    fun theNearestValueWithinReachIsRead() {
        val trend = trend(10 * s to 60, 11 * s to 61, 13 * s to 63)
        assertEquals(TrendPoint(11 * s, 61), nearestTrendPoint(listOf(trend), 11 * s + 400_000_000, 0, 20 * s, withinNs = s))
        assertEquals(TrendPoint(13 * s, 63), nearestTrendPoint(listOf(trend), 12 * s + 600_000_000, 0, 20 * s, withinNs = s))
        // Nothing within reach.
        assertNull(nearestTrendPoint(listOf(trend), 16 * s, 0, 20 * s, withinNs = s))
    }

    @Test
    fun aBreakAndAValueOutsideTheShownStretchAreNotRead() {
        val trend = trend(10 * s to 60, 12 * s to TrendSnapshot.BREAK, 14 * s to 64)
        assertEquals(TrendPoint(10 * s, 60), nearestTrendPoint(listOf(trend), 11_900_000_000, 0, 20 * s, withinNs = 3 * s))
        assertNull(nearestTrendPoint(listOf(trend), 10 * s, fromNs = 10 * s, toNs = 13 * s, withinNs = s))
    }

    @Test
    fun theEarlierFilesHistoryIsReadAsWellAsTheCurrentOne() {
        val earlier = trend(5 * s to 55)
        val current = trend(20 * s to 70)
        assertEquals(TrendPoint(5 * s, 55), nearestTrendPoint(listOf(earlier, current), 6 * s, 0, 30 * s, withinNs = 2 * s))
    }

    @Test
    fun aBreakLastsFromWhereItStartsUntilTheNextValue() {
        val trend = trend(10 * s to 60, 12 * s to TrendSnapshot.BREAK, 20 * s to 64)
        assertFalse(inTrendBreak(listOf(trend), 11 * s))
        assertTrue(inTrendBreak(listOf(trend), 12 * s))
        assertTrue(inTrendBreak(listOf(trend), 19 * s))
        assertFalse(inTrendBreak(listOf(trend), 20 * s))
        assertFalse(inTrendBreak(listOf(trend), 25 * s))
    }

    @Test
    fun theTimeBetweenAnEarlierFileAndTheCurrentOneIsABreak() {
        // An earlier segment ends with a break (MonitorModel.endEarlier); the current one starts later.
        val earlier = trend(5 * s to 55, 6 * s to TrendSnapshot.BREAK)
        val current = trend(20 * s to 70)
        assertTrue(inTrendBreak(listOf(earlier, current), 10 * s))
        assertFalse(inTrendBreak(listOf(earlier, current), 21 * s))
    }

    /**
     * The rows leave out values sent without skin contact by default, and a finger on such a stretch
     * read only the time, as where the sensor sent nothing. It says no contact now.
     */
    @Test
    fun aValueLeftOutForHavingNoSkinContactIsSaidToBeSoWhereNoneIsDrawn() {
        val series = TrendSeries()
        series.append(10 * s, 60)
        series.append(11 * s, 61, contact = false)
        series.append(12 * s, 62, contact = false)
        series.breakAt(13 * s)
        val trends = listOf(series.snapshot())
        val hiding = TrendFilter(hideNoContact = true)
        assertEquals(TrendReading.NoContact(12 * s), trendReadingAt(trends, 12 * s, 0, 30 * s, withinNs = 400_000_000, hiding))
        // A value drawn within reach is read before one left out.
        assertEquals(TrendReading.Value(TrendPoint(10 * s, 60)), trendReadingAt(trends, 10_300_000_000, 0, 30 * s, withinNs = 800_000_000, hiding))
        // Drawn, dimmed, when the rows are set to show such values.
        assertEquals(TrendReading.Value(TrendPoint(12 * s, 62)), trendReadingAt(trends, 12 * s, 0, 30 * s, withinNs = 400_000_000, TrendFilter()))
        assertEquals(TrendReading.Break, trendReadingAt(trends, 20 * s, 0, 30 * s, withinNs = 400_000_000, hiding))
        assertEquals(TrendReading.TimeOnly, trendReadingAt(trends, 5 * s, 0, 30 * s, withinNs = 400_000_000, hiding))
    }

    @Test
    fun aBreakNotYetEndedLastsToNowAndNoValuesWithoutABreakIsNotOne() {
        // Disconnected at 12 s, and nothing since.
        assertTrue(inTrendBreak(listOf(trend(10 * s to 60, 12 * s to TrendSnapshot.BREAK)), 30 * s))
        // Values stopped coming, but nothing broke the line: only no value.
        assertFalse(inTrendBreak(listOf(trend(10 * s to 60)), 30 * s))
        assertFalse(inTrendBreak(listOf(TrendSnapshot.EMPTY), 30 * s))
    }
}
