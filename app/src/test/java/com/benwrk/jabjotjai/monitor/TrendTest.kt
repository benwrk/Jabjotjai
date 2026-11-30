package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

class TrendTest {

    @Test
    fun anEarlierSnapshotKeepsWhatItHadWhileTheSeriesGrows() {
        val series = TrendSeries()
        repeat(3) { series.append(it.toLong(), it) }
        val before = series.snapshot()
        // Well past the first arrays, so they are replaced while the snapshot still holds them.
        repeat(1_000) { series.append(it + 3L, it + 3) }
        assertEquals(3, before.size)
        assertEquals(listOf(0, 1, 2), before.values.take(before.size))
        assertEquals(1_003, series.snapshot().size)
        assertEquals(1_002, series.snapshot().values[1_002])
    }

    @Test
    fun aBreakIsWrittenOnceAndNeverBeforeAnyValue() {
        val series = TrendSeries()
        series.breakAt(1)
        assertEquals(0, series.snapshot().size)
        series.append(2, 60)
        series.breakAt(3)
        series.breakAt(4)
        val snapshot = series.snapshot()
        assertEquals(listOf(60, TrendSnapshot.BREAK), snapshot.values.take(snapshot.size))
    }

    @Test
    fun rrIntervalsEndOneAfterAnotherUpToTheFramesArrival() {
        assertEquals(listOf(7_000_000_000L, 7_800_000_000L, 8_500_000_000L), rrEndTimes(8_500_000_000L, listOf(900, 800, 700)).toList())
        assertEquals(emptyList<Long>(), rrEndTimes(1, emptyList()).toList())
    }

    @Test
    fun theScaleCoversWhatIsShownRoundedOutToTheStep() {
        val series = TrendSeries()
        listOf(1L to 63, 2L to 71, 3L to 300, 4L to 58).forEach { (t, v) -> series.append(t, v) }
        series.breakAt(5)
        // Only the values at 1 and 2: the 300 at 3 and the 58 at 4 come after the window.
        assertEquals(60 to 80, trendRange(listOf(series.snapshot()), fromNs = 0, toNs = 2, step = 10, minRange = 20))
        assertEquals(null, trendRange(listOf(series.snapshot()), fromNs = 10, toNs = 20, step = 10, minRange = 20))
    }

    @Test
    fun aSteadyValueStillGetsTheLeastRangeAroundIt() {
        val series = TrendSeries()
        series.append(1, 72)
        series.append(2, 72)
        assertEquals(50 to 90, trendRange(listOf(series.snapshot()), fromNs = 0, toNs = 2, step = 10, minRange = 40))
    }

    /** RR intervals of 750 to 849 ms, one a time step, as a quiet night gives, with contact. */
    private fun steadyRr(series: TrendSeries, count: Int = 200) = repeat(count) { series.append(it + 1L, 750 + it % 100) }

    @Test
    fun aRobustScaleIsNotSetByAFewOutliers() {
        // As seen on 2026-11-28: two intervals over ten seconds among ordinary ones.
        val series = TrendSeries()
        steadyRr(series)
        series.append(201, 12_142)
        series.append(202, 10_374)
        val all = trendRange(listOf(series.snapshot()), 0, 1_000, step = 100, minRange = 400)
        val robust = trendRange(listOf(series.snapshot()), 0, 1_000, step = 100, minRange = 400, TrendFilter(robust = true))
        // Without it, the scale stretches to the outliers and flattens the rest.
        assertEquals(700 to 12_200, all)
        assertEquals(600 to 1_000, robust)
    }

    @Test
    fun valuesWithoutContactDoNotSetTheScaleWhetherOrNotTheyAreShown() {
        val series = TrendSeries()
        steadyRr(series)
        series.append(201, 12_142, contact = false)
        val shown = TrendFilter(hideNoContact = false)
        assertEquals(600 to 1_000, trendRange(listOf(series.snapshot()), 0, 1_000, step = 100, minRange = 400, shown))
        val snapshot = series.snapshot()
        assertEquals(true, shown.shows(snapshot, 200))
        assertEquals(false, TrendFilter(hideNoContact = true).shows(snapshot, 200))
    }

    @Test
    fun anIntervalAboveTheCeilingDoesNotSetTheScale() {
        // As seen on 2026-11-28, an interval of four seconds the sensor sent with skin contact.
        val series = TrendSeries()
        steadyRr(series, count = 20)
        series.append(21, 4_038)
        assertEquals(700 to 4_100, trendRange(listOf(series.snapshot()), 0, 1_000, step = 100, minRange = 400))
        // 750 to 769 ms, widened to the least range of 400 about its middle.
        assertEquals(500 to 900, trendRange(listOf(series.snapshot()), 0, 1_000, step = 100, minRange = 400, TrendFilter(ceiling = 2_000)))
    }

    @Test
    fun whenNoValueCountsTowardsTheScaleTheShownOnesSetIt() {
        // A stretch with no contact at all still draws, dimmed, on a scale of its own.
        val series = TrendSeries()
        series.append(1, 800, contact = false)
        series.append(2, 900, contact = false)
        assertEquals(600 to 1_000, trendRange(listOf(series.snapshot()), 0, 10, step = 100, minRange = 400, TrendFilter()))
        assertEquals(null, trendRange(listOf(series.snapshot()), 0, 10, step = 100, minRange = 400, TrendFilter(hideNoContact = true)))
    }

    @Test
    fun eachValueKeepsItsContactAsTheSeriesGrows() {
        val series = TrendSeries()
        repeat(1_000) { series.append(it.toLong(), 60, contact = it % 3 != 0) }
        val snapshot = series.snapshot()
        assertEquals(List(1_000) { it % 3 != 0 }, snapshot.contact.take(snapshot.size))
    }

    // The scale held while its values fit it (decision `0027`), at heart rate's steps of 10 and range of 40.

    @Test
    fun withNothingHeldTheScaleIsTheOneTheValuesNeed() {
        assertEquals(40 to 80, heldTrendScale(held = null, extent = 61 to 70, step = 10, minRange = 40))
    }

    @Test
    fun aValueMovingByOneAtTheEdgeKeepsAScaleItStillFits() {
        // Worked out afresh, 61 to 71 needs 50 to 90, a whole step up from 61 to 70's 40 to 80.
        assertEquals(50 to 90, trendScale(61, 71, step = 10, minRange = 40))
        assertEquals(40 to 80, heldTrendScale(held = 40 to 80, extent = 61 to 71, step = 10, minRange = 40))
    }

    @Test
    fun aValueBeyondTheHeldScaleMovesIt() {
        assertEquals(50 to 90, heldTrendScale(held = 40 to 80, extent = 61 to 85, step = 10, minRange = 40))
        // 38 to 60 round out to 30 to 60, widened to 40 about its middle, 45.
        assertEquals(20 to 60, heldTrendScale(held = 40 to 80, extent = 38 to 60, step = 10, minRange = 40))
    }

    @Test
    fun aScaleTwoStepsWiderThanItsValuesNeedNarrowsToThem() {
        assertEquals(40 to 80, heldTrendScale(held = 40 to 100, extent = 61 to 70, step = 10, minRange = 40))
    }

    @Test
    fun aScaleLessThanTwoStepsWiderThanItsValuesNeedIsKept() {
        assertEquals(40 to 90, heldTrendScale(held = 40 to 90, extent = 61 to 70, step = 10, minRange = 40))
    }

    @Test
    fun aHoldWithNothingToFitDrawsNothingAndKeepsItsScaleForWhenValuesReturn() {
        val hold = TrendScaleHold()
        assertEquals(40 to 80, hold.next(61 to 70, step = 10, minRange = 40))
        assertEquals(null, hold.next(null, step = 10, minRange = 40))
        assertEquals(40 to 80, hold.next(61 to 71, step = 10, minRange = 40))
    }

    /**
     * A stretch that flips today: a heart rate between 61 and 70 that touches 71 for five seconds
     * every two minutes, on a minute-long row, read once a second as the monitor reads it.
     */
    @Test
    fun aStretchThatFlipsWhenWorkedOutAfreshHoldsWithAHold() {
        val series = TrendSeries()
        val second = 1_000_000_000L
        for (s in 0 until 600) series.append(s * second, if (s % 120 < 5) 71 else 61 + s % 10)
        val trends = listOf(series.snapshot())
        val trace = ChartTrace(TraceSignal.HR, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_1)
        val filter = DisplaySettings().heartRateFilter
        val hold = TrendScaleHold()
        val afresh = mutableListOf<Pair<Int, Int>?>()
        val held = mutableListOf<Pair<Int, Int>?>()
        // From 65 s, once the first touch has left the row, so each touch after it flips the scale up
        // and back: 8 changes over four touches.
        for (s in 65 until 600) {
            afresh += trace.trendRangeAt(trends, s * second, filter)
            held += trace.trendRangeAt(trends, s * second, filter, hold)
        }
        fun changes(scales: List<Pair<Int, Int>?>) = scales.zipWithNext().count { (a, b) -> a != b }
        assertEquals(8, changes(afresh))
        assertEquals(0, changes(held))
        assertEquals(40 to 80, held.first())
    }

    @Test
    fun heartRateFitsEveryValueWhileRRStillLeavesOutItsStrays() {
        val settings = DisplaySettings(trendRobustScale = true)
        assertEquals(false, settings.heartRateFilter.robust)
        assertEquals(true, settings.rrFilter.robust)
        assertEquals(false, settings.copy(trendRobustScale = false).rrFilter.robust)
    }
}
