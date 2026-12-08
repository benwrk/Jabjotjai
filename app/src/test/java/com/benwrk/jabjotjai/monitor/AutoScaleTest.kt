package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoScaleTest {

    private val second = 1_000_000_000L

    /**
     * An ECG-like trace: [seconds] seconds at 100 Hz of [baseline], with one peak of [peak] and one
     * trough of [trough] in each second, ending at sensor time [seconds] s.
     */
    @Suppress("SameParameterValue") // The length named at each call, though every test uses 8 s.
    private fun beats(seconds: Int, baseline: Int = 0, peak: Int, trough: Int): TraceSnapshot {
        val n = seconds * 100
        val t = LongArray(n) { (it + 1) * (second / 100) }
        val v = IntArray(n) {
            when (it % 100) {
                30 -> peak
                33 -> trough
                else -> baseline
            }
        }
        return TraceSnapshot(t, v)
    }

    @Test
    fun theRangeSetsAsideTheTwoMostExtremeSecondsAtEachEnd() {
        val trace = beats(8, peak = 2_000, trough = -1_000)
        // Two artifact seconds above and two below must not widen the range; a third would.
        trace.values[530] = 7_500
        trace.values[630] = 6_000
        trace.values[233] = -4_000
        trace.values[133] = -3_000
        assertEquals(-1_000..2_000, AutoScale.robustRange(listOf(trace)))
        trace.values[730] = 5_000
        assertEquals(-1_000..5_000, AutoScale.robustRange(listOf(trace)))
    }

    @Test
    fun theRangeOfSeveralTracesIsTheirUnion() {
        val x = beats(8, baseline = -200, peak = -100, trough = -300)
        val z = beats(8, baseline = 1_000, peak = 1_100, trough = 900)
        assertEquals(-300..1_100, AutoScale.robustRange(listOf(x, z)))
    }

    @Test
    fun noSamplesMeansNoRange() {
        assertNull(AutoScale.robustRange(listOf(TraceSnapshot.EMPTY)))
    }

    @Test
    fun stepsDownAtOnceWhenTheTraceWouldNotFit() {
        // R +2.3 mV, S -1.2 mV: 3.5 mV. In a 25 mm band, 80 % is 20 mm, so 5 mm/mV (17.5 mm) is
        // the largest step that fits; 10 mm/mV would need 35 mm.
        val auto = AutoScale(ScaleLadder.ECG)
        val scale = auto.update(listOf(beats(8, peak = 2_300, trough = -1_200)), bandMm = 25f)
        assertEquals(5f, ScaleLadder.ECG.mmPerUnit(scale.index), 0f)
    }

    @Test
    fun recentresAnAsymmetricTraceSoItFits() {
        // Centred on 0 at 5 mm/mV, +2.3 mV would reach 11.5 mm above the middle of a 25 mm band,
        // past its 10 mm of usable half height; centred on its own middle it spans ±8.75 mm.
        val auto = AutoScale(ScaleLadder.ECG)
        val scale = auto.update(listOf(beats(8, peak = 2_300, trough = -1_200)), bandMm = 25f)
        assertEquals(550, scale.centre)
    }

    /**
     * [seconds] s at 100 Hz, as received by [byNs]: a baseline of 0 with one peak and one trough each
     * second, of ±1.75 mV in the seconds [loud] picks and ±0.4 mV in the others. In a 25 mm band the
     * larger fits 5 mm/mV (index 1) and the smaller 20 mm/mV (index 3). Only the samples taken by
     * [byNs] are in it, as a model holds what had been received by then, at live or read up to the
     * playhead, so past [seconds] it stops, as at a gap.
     */
    private fun loudThenQuiet(byNs: Long, seconds: Int = 60, loud: (Int) -> Boolean): TraceSnapshot {
        val n = (minOf(byNs, seconds * second) / (second / 100)).toInt()
        val t = LongArray(n) { (it + 1) * (second / 100) }
        val v = IntArray(n) {
            val amplitude = if (loud(it / 100)) 1_750 else 400
            when (it % 100) {
                30 -> amplitude
                33 -> -amplitude
                else -> 0
            }
        }
        return TraceSnapshot(t, v)
    }

    /** Loud until 13 s, then quiet, and nothing after [endS] s. */
    private fun quietingBeforeAGap(byNs: Long, endS: Int = 20): TraceSnapshot = loudThenQuiet(byNs, endS) { it < 13 }

    private fun indexAt(trace: TraceSnapshot, auto: AutoScale = AutoScale(ScaleLadder.ECG)): Int = auto.update(listOf(trace), 25f).index

    @Test
    fun stepsUpOnlyOnceTheLargerStepHasFittedTheTraceForTheWholeHoldTime() {
        // Quiet from 13 s, the last 8 whole seconds hold no more than the two loud ones set aside from
        // the second starting at 18 s, and have fitted for 8 s from the one starting at 26 s.
        assertEquals(1, indexAt(loudThenQuiet(25_990_000_000L) { it < 13 }))
        assertEquals(3, indexAt(loudThenQuiet(26 * second) { it < 13 }))
    }

    /**
     * Binned back from the newest sample, two peaks 0.1 s apart shared a bin wherever the newest fell
     * but in the last tenth of a second, so the step went up and came down again with nearly every frame.
     */
    @Test
    fun theStepDoesNotFollowWhereInItsSecondTheNewestSampleFalls() {
        // Peaks of 1.75 mV at 10.95, 11.05 and 12.5 s, in three of the sensor clock's seconds: until
        // 26 s some 8 of the last 8 s hold all three, one more than is set aside, at every sample.
        fun withPeaks(byNs: Long): TraceSnapshot {
            val trace = loudThenQuiet(byNs) { false }
            for (i in listOf(1_094, 1_104, 1_249)) if (i < trace.size) trace.values[i] = 1_750
            return trace
        }
        assertEquals(listOf(1), (1_300 until 2_599).map { indexAt(withPeaks((it + 1) * (second / 100))) }.distinct())
        assertEquals(3, indexAt(withPeaks(26 * second)))
    }

    @Test
    fun aMomentWhenTheLargerStepNoLongerFitsRestartsTheHold() {
        // Three loud seconds again from 18 s, more than are set aside, put off the step up from 26 s
        // until 8 s after the last 8 s no longer hold all three, from 34 s.
        val burst = { s: Int -> s < 13 || s in 18..20 }
        assertEquals(1, indexAt(loudThenQuiet(26_500_000_000L, loud = burst)))
        assertEquals(1, indexAt(loudThenQuiet(33_990_000_000L, loud = burst)))
        assertEquals(3, indexAt(loudThenQuiet(34 * second, loud = burst)))
    }

    @Test
    fun untilATraceHasRunForTheHoldTimeItIsDrawnNoLargerThanTheStandardStep() {
        // As a fixed scale starts: with seconds yet to judge a step up by, as at the start of a trace or
        // after a gap of over 8 s, nothing says a larger step would have fitted all along.
        assertEquals(ScaleLadder.ECG.standardIndex, indexAt(loudThenQuiet(5 * second) { false }))
        assertEquals(3, indexAt(loudThenQuiet(9 * second) { false }))
        // A smaller step is taken at once all the same.
        assertEquals(1, indexAt(loudThenQuiet(5 * second) { true }))
        // After a gap from 20 to 40 s, as from the start.
        val quiet = loudThenQuiet(45 * second) { false }
        val kept = quiet.tNs.indices.filter { quiet.tNs[it] !in 20 * second..40 * second }
        val afterAGap = TraceSnapshot(LongArray(kept.size) { quiet.tNs[kept[it]] }, IntArray(kept.size) { quiet.values[kept[it]] })
        assertEquals(ScaleLadder.ECG.standardIndex, indexAt(afterAGap))
        assertEquals(3, indexAt(loudThenQuiet(45 * second) { false }))
    }

    /**
     * The test phone showed a gap at live redrawn at twice the gain 7 s into it, and the same gap
     * replayed at one gain throughout. The gain at a moment must follow from what had been received
     * by then, whether the screen watched it come in, played it back faster, or jumped to it with
     * the scale it had elsewhere.
     */
    @Test
    fun aMomentIsDrawnAtTheSameGainLiveAndReplayed() {
        val tick = 250_000_000L
        val moments = (0..120).map { it * tick } // to 10 s into the gap, which starts at 20 s
        // At live, worked out every quarter second.
        val live = AutoScale(ScaleLadder.ECG, initial = BandScale(index = 1, centre = 0))
        val atLive = moments.associateWith { moment -> indexAt(quietingBeforeAGap(moment), live) }
        // Replayed at 8×, worked out every 2 s played.
        val replayed = AutoScale(ScaleLadder.ECG, initial = BandScale(index = 1, centre = 0))
        for (moment in moments.filter { it % (8 * tick) == 0L }) {
            assertEquals("replayed at 8×, ${moment / 1e9} s", atLive.getValue(moment), indexAt(quietingBeforeAGap(moment), replayed))
        }
        // Jumped to 5 s into the gap with the scale live had come to later, and played on there.
        val jumped = AutoScale(ScaleLadder.ECG, initial = BandScale(index = 3, centre = 0))
        for (moment in moments.filter { it >= 25 * second }) {
            assertEquals("jumped to, ${moment / 1e9} s", atLive.getValue(moment), indexAt(quietingBeforeAGap(moment), jumped))
        }
    }

    /** No sample comes in a gap, so nothing in one can change the gain the trace before it is drawn at. */
    @Test
    fun aGapLeavesTheGainAsItWas() {
        val live = AutoScale(ScaleLadder.ECG, initial = BandScale(index = 1, centre = 0))
        val inGap = (80..240).map { it * 250_000_000L }.map { now -> indexAt(quietingBeforeAGap(now), live) }
        assertEquals(listOf(1), inGap.distinct())
    }

    @Test
    fun aSmallDriftDoesNotMoveTheBand() {
        val auto = AutoScale(ScaleLadder.ECG, initial = BandScale(index = 1, centre = 550))
        // Middle 600, 50 µV from the centre: 0.25 mm at 5 mm/mV, under 10 % of the band.
        val scale = auto.update(listOf(beats(8, peak = 2_350, trough = -1_150)), bandMm = 25f)
        assertEquals(BandScale(index = 1, centre = 550), scale)
    }

    @Test
    fun aFlatTraceIsNotMagnifiedPastTheLaddersMinimumSpan() {
        // A span of zero counts as 0.5 mV: 20 mm at 40 mm/mV, within 80 % of a 26 mm band but not
        // of a 24 mm one.
        val auto = AutoScale(ScaleLadder.ECG, initial = BandScale(index = 4, centre = 0))
        // Long enough for a step above the standard one (see the hold time above).
        val flat = TraceSnapshot(LongArray(1_700) { it * (second / 100) }, IntArray(1_700))
        assertEquals(4, auto.update(listOf(flat), bandMm = 26f).index)
        assertEquals(3, auto.update(listOf(flat), bandMm = 24f).index)
    }

    @Test
    fun whenNothingFitsItUsesTheSmallestStep() {
        val auto = AutoScale(ScaleLadder.ACC)
        val violent = listOf(beats(8, peak = 8_000, trough = -8_000))
        assertEquals(0, auto.update(violent, bandMm = 10f).index)
    }

    @Test
    fun withoutSamplesOrABandTheScaleStaysAsItWas() {
        val initial = BandScale(index = 3, centre = 120)
        val auto = AutoScale(ScaleLadder.ECG, initial)
        assertEquals(initial, auto.update(listOf(TraceSnapshot.EMPTY), bandMm = 25f))
        assertEquals(initial, auto.update(listOf(beats(8, peak = 5_000, trough = -5_000)), bandMm = 0f))
    }
}
