package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.monitor.TraceSignal.ACC
import com.benwrk.jabjotjai.monitor.TraceSignal.ECG
import com.benwrk.jabjotjai.monitor.TraceSignal.HR
import com.benwrk.jabjotjai.monitor.TraceSignal.RR
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which of the chart's traces show in a chart of a given height, and on how many rows (see [tracesShown]),
 * with rows of at least 48: the chart as set, two rows of ECG above heart rate and RR, takes 192 for all
 * four, 144 once RR gives way, 96 once heart rate does, and 48 for the ECG on one row.
 */
class ChartRoomTest {

    /** Each trace shown, as its place among the traces set, its signal and its rows. */
    private fun shown(height: Float, traces: List<ChartTrace> = DEFAULT_CHART_TRACES): List<Triple<Int, TraceSignal, Int>> =
        tracesShown(traces, height, leastRow = 48f).map { Triple(it.index, it.value.signal, it.value.rows) }

    private val all = listOf(Triple(0, ECG, 2), Triple(1, HR, 1), Triple(2, RR, 1))

    @Test
    fun aChartWithRoomForEveryRowShowsTheTracesAsSet() {
        assertEquals(all, shown(1_000f))
        // Each of the four rows exactly 48.
        assertEquals(all, shown(192f))
    }

    @Test
    fun theTraceAtTheBottomGivesWayFirstAndHeartRateThen() {
        assertEquals(listOf(Triple(0, ECG, 2), Triple(1, HR, 1)), shown(191f))
        assertEquals(listOf(Triple(0, ECG, 2), Triple(1, HR, 1)), shown(144f))
        assertEquals(listOf(Triple(0, ECG, 2)), shown(143f))
        assertEquals(listOf(Triple(0, ECG, 2)), shown(96f))
    }

    @Test
    fun theEcgFoldsAcrossFewerRowsOnceItIsAlone() {
        assertEquals(listOf(Triple(0, ECG, 1)), shown(95f))
        assertEquals(listOf(Triple(0, ECG, 1)), shown(48f))
    }

    /** However low the chart, the ECG shows, on one row: a monitor with no ECG would show nothing it is for. */
    @Test
    fun oneRowOfEcgStaysInAChartLowerThanARow() {
        assertEquals(listOf(Triple(0, ECG, 1)), shown(47f))
        assertEquals(listOf(Triple(0, ECG, 1)), shown(0f))
    }

    /** Heart rate and RR give way before the accelerometer, wherever they stand, and each kind from the bottom up. */
    @Test
    fun heartRateAndRrGiveWayBeforeTheAccelerometerWhereverTheyStand() {
        val traces = listOf(
            ChartTrace(HR),
            ChartTrace(ECG),
            ChartTrace(ACC),
            ChartTrace(RR),
        )
        assertEquals(listOf(Triple(0, HR, 1), Triple(1, ECG, 1), Triple(2, ACC, 1)), shown(150f, traces))
        assertEquals(listOf(Triple(1, ECG, 1), Triple(2, ACC, 1)), shown(100f, traces))
        assertEquals(listOf(Triple(1, ECG, 1)), shown(95f, traces))
    }

    @Test
    fun aSecondEcgGivesWayAfterEveryOtherTrace() {
        val traces = listOf(ChartTrace(ECG, speed = SweepSpeed.MM_50), ChartTrace(ACC), ChartTrace(ECG))
        assertEquals(listOf(Triple(0, ECG, 1), Triple(2, ECG, 1)), shown(100f, traces))
        assertEquals(listOf(Triple(0, ECG, 1)), shown(95f, traces))
    }

    /** A row's height is its share of the chart: a trace set twice as tall keeps rows twice as tall. */
    @Test
    fun theLowestRowDecidesNotTheAverage() {
        val traces = listOf(ChartTrace(ECG, height = 2), ChartTrace(HR))
        // Shares of two and one: the heart-rate row is a third of the chart.
        assertEquals(listOf(Triple(0, ECG, 1), Triple(1, HR, 1)), shown(144f, traces))
        assertEquals(listOf(Triple(0, ECG, 1)), shown(143f, traces))
    }

    /** With no ECG set, the topmost trace is the one that stays. */
    @Test
    fun withNoEcgTheTopmostTraceStays() {
        val traces = listOf(ChartTrace(RR, rows = 2), ChartTrace(HR))
        assertEquals(listOf(Triple(0, RR, 2)), shown(100f, traces))
        assertEquals(listOf(Triple(0, RR, 1)), shown(60f, traces))
    }

    /** What is shown keeps the settings' other choices: only the rows are fewer. */
    @Test
    fun aFoldedTraceKeepsItsOtherSettings() {
        val ecg = ChartTrace(ECG, rows = 3, height = 2, speed = SweepSpeed.MM_50, scale = TraceScale.Step(4))
        assertEquals(listOf(IndexedValue(0, ecg.copy(rows = 2))), tracesShown(listOf(ecg, ChartTrace(HR)), 100f, leastRow = 48f))
    }
}
