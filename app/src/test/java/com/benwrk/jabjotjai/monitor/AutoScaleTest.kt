package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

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

    /**
     * A sample later than its trace's last, as a frame whose own times do not ascend would leave, is passed
     * over: the scale bins by seconds before the last sample, and one after it was a bin before the first,
     * which threw ArrayIndexOutOfBoundsException on the monitor's thread and ended the app with the recording.
     */
    @Test
    fun aSampleLaterThanItsTracesLastIsPassedOver() {
        val trace = beats(8, peak = 2_000, trough = -1_000)
        trace.tNs[300] = 20 * second
        trace.values[300] = 9_000
        assertEquals(-1_000..2_000, AutoScale.robustRange(listOf(trace)))
        assertEquals(-1_000..2_000, AutoScale.recentRanges(listOf(trace)).first())
        // Through the scale itself, as the monitor reaches it.
        AutoScale(ScaleLadder.ECG).update(listOf(trace), 25f)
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
     * larger fits 5 mm/mV and the smaller 20 mm/mV. Only the samples taken by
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

    /**
     * The step at [byNs] of a trace that [trace] gives as received by any moment, at live: the live rule
     * worked out every quarter second from its start, in a band 25 mm tall, with nothing to replace the
     * view. Its steps up to then go to [steps], if given.
     */
    private fun liveAt(byNs: Long, steps: MutableList<Int>? = null, trace: (Long) -> TraceSnapshot): Int {
        val live = AutoScale(ScaleLadder.ECG)
        val moments = (1..byNs / quarter).map { it * quarter } + byNs
        return moments.distinct().map { live.update(listOf(trace(it)), 25f).index.also { step -> steps?.add(step) } }.last()
    }

    private val quarter = 250_000_000L

    @Test
    fun stepsUpOnlyOnceTheLargerStepHasFittedTheTraceForTheWholeHoldTime() {
        // Quiet from 13 s, the last 8 whole seconds hold no more than the two loud ones set aside from
        // the second starting at 18 s, and have fitted for 8 s from the one starting at 26 s.
        assertEquals(step(5f), liveAt(25_990_000_000L) { loudThenQuiet(it) { s -> s < 13 } })
        assertEquals(step(20f), liveAt(26 * second) { loudThenQuiet(it) { s -> s < 13 } })
    }

    /**
     * Binned back from the newest sample, two peaks 0.1 s apart shared a bin wherever the newest fell
     * but in the last tenth of a second, so the step went up and came down again with nearly every frame.
     */
    @Test
    fun theStepDoesNotFollowWhereInItsSecondTheNewestSampleFalls() {
        // Peaks of 1.75 mV at 10.95, 11.05 and 12.5 s, in three of the sensor clock's seconds: until
        // 26 s some 8 of the last 8 s hold all three, one more than is set aside, at every sample. From
        // -0.4 to 1.75 mV, 2.15 mV, fits 7.1 mm/mV in 80 % of 25 mm, and 10 mm/mV would need 21.5 mm.
        fun withPeaks(byNs: Long): TraceSnapshot {
            val trace = loudThenQuiet(byNs) { false }
            for (i in listOf(1_094, 1_104, 1_249)) if (i < trace.size) trace.values[i] = 1_750
            return trace
        }
        // At live to 13 s, then worked out again at every sample to 26 s.
        val live = AutoScale(ScaleLadder.ECG)
        for (moment in 1..52) live.update(listOf(withPeaks(moment * quarter)), 25f)
        assertEquals(listOf(step(7.1f)), (1_300 until 2_599).map { indexAt(withPeaks((it + 1) * (second / 100)), live) }.distinct())
        assertEquals(step(20f), indexAt(withPeaks(26 * second), live))
    }

    @Test
    fun aMomentWhenTheLargerStepNoLongerFitsRestartsTheHold() {
        // Three loud seconds again from 18 s, more than are set aside, put off the step up from 26 s
        // until 8 s after the last 8 s no longer hold all three, from 34 s.
        val burst = { s: Int -> s < 13 || s in 18..20 }
        assertEquals(step(5f), liveAt(26_500_000_000L) { loudThenQuiet(it, loud = burst) })
        assertEquals(step(5f), liveAt(33_990_000_000L) { loudThenQuiet(it, loud = burst) })
        assertEquals(step(20f), liveAt(34 * second) { loudThenQuiet(it, loud = burst) })
    }

    @Test
    fun untilATraceHasRunForTheHoldTimeItIsDrawnNoLargerThanTheStandardStep() {
        // As a fixed scale starts: with seconds yet to judge a step up by, nothing says a larger step
        // would have fitted all along.
        assertEquals(ScaleLadder.ECG.standardIndex, liveAt(5 * second) { loudThenQuiet(it) { false } })
        assertEquals(step(20f), liveAt(9 * second) { loudThenQuiet(it) { false } })
        // A smaller step is taken at once all the same.
        assertEquals(step(5f), liveAt(5 * second) { loudThenQuiet(it) { true } })
    }

    /**
     * After a gap of more than 8 s, decision `0107` held a trace to the standard step, as at its start.
     * Following the live rule from the step it has (decision `0118`), it keeps its step across the gap,
     * as a recording resumed after an interruption does, while a step up still waits until every window
     * holds samples again, and a step down comes at once.
     */
    @Test
    fun afterAGapTheGainCarriesOnFromTheOneItHad() {
        fun quietWithAGap(byNs: Long, loudAfter: Boolean = false): TraceSnapshot {
            val trace = loudThenQuiet(byNs) { loudAfter && it >= 40 }
            val kept = trace.tNs.indices.filter { trace.tNs[it] !in 20 * second..40 * second }
            return TraceSnapshot(LongArray(kept.size) { trace.tNs[kept[it]] }, IntArray(kept.size) { trace.values[kept[it]] })
        }
        assertEquals(step(20f), liveAt(20 * second) { quietWithAGap(it) })
        assertEquals("5 s after a gap of 20 s", step(20f), liveAt(45 * second) { quietWithAGap(it) })
        assertEquals("louder after it", step(5f), liveAt(45 * second) { quietWithAGap(it, loudAfter = true) })
    }

    /**
     * The test phone showed a gap at live redrawn at twice the gain 7 s into it, and the same gap
     * replayed at one gain throughout. Played on, the gain follows from what had been received by each
     * moment, whether the screen watched it come in or played it back faster.
     */
    @Test
    fun playedOnAMomentIsDrawnAtTheSameGainLiveAndReplayed() {
        val moments = (0..120).map { it * quarter } // to 10 s into the gap, which starts at 20 s
        // At live, worked out every quarter second.
        val live = AutoScale(ScaleLadder.ECG, initial = BandScale(index = step(5f), centre = 0))
        val atLive = moments.associateWith { moment -> indexAt(quietingBeforeAGap(moment), live) }
        // Replayed at 8×, worked out every 2 s played.
        val replayed = AutoScale(ScaleLadder.ECG, initial = BandScale(index = step(5f), centre = 0))
        for (moment in moments.filter { it % (8 * quarter) == 0L }) {
            assertEquals("replayed at 8×, ${moment / 1e9} s", atLive.getValue(moment), indexAt(quietingBeforeAGap(moment), replayed))
        }
    }

    /**
     * At live, nothing replacing the view, the live rule from the step it has gives the step decision
     * `0107` worked out from the samples alone at every moment: the smallest any of the last 8 s as they
     * stood at each of the last 8 seconds needs, or the standard step where one holds no samples.
     */
    @Test
    fun atLiveTheStepIsTheOneTheSamplesAloneGive() {
        fun fromSamplesAlone(trace: TraceSnapshot): Int = AutoScale.recentRanges(listOf(trace)).minOf { window ->
            window?.let { ScaleLadder.ECG.largestFitting(maxOf(it.last - it.first, ScaleLadder.ECG.minSpanSamples), 25f * AutoScale.FILL) }
                ?: ScaleLadder.ECG.standardIndex
        }
        // Loud, quiet, bursts of two, three and five loud seconds, a minute of it.
        val loud = { s: Int -> s < 10 || s in 25..26 || s in 33..35 || s in 47..51 }
        val live = AutoScale(ScaleLadder.ECG)
        val steps = (1..240).map { live.update(listOf(loudThenQuiet(it * quarter, loud = loud)), 25f).index }
        assertEquals((1..240).map { fromSamplesAlone(loudThenQuiet(it * quarter, loud = loud)) }, steps)
        assertEquals("it moves", true, steps.distinct().size > 1)
    }

    /**
     * The live rule judges the last 8 s, setting aside the two most extreme seconds, while a sweep can
     * show more, so a tall stretch at its left edge was clipped wherever the playhead landed. Once the
     * view is replaced all at once, the gain fits everything the row shows (decision `0118`).
     */
    @Test
    fun aViewReplacedFitsEverythingTheRowShowsWhereTheLiveRuleWouldClipIt() {
        // Two loud seconds at 2 and 3 s, quiet otherwise, to 20 s; the row shows the last 20 s.
        val trace = loudThenQuiet(20 * second) { it in 2..3 }
        val shownNs = 1..20 * second
        val fitted = AutoScale(ScaleLadder.ECG).show(listOf(trace), 25f, shownNs, view = 1, scrubbing = false)
        // R +1.75 mV and S -1.75 mV take 17.5 mm at 5 mm/mV, within 80 % of 25 mm; 7.1 would need 24.9.
        assertEquals(step(5f), fitted.index)
        assertEquals(0, fitted.centre)
        // The live rule at that moment, from the samples alone, would draw those seconds at 20 mm/mV,
        // 70 mm tall in a row of 25.
        assertEquals(step(20f), liveAt(20 * second) { loudThenQuiet(it) { s -> s in 2..3 } })
    }

    /**
     * From the step the screen was fitted at, the live rule carries on: down at once when the newest
     * seconds no longer fit it, and up only once a larger step has fitted for 8 s from the fit, though
     * every window allowed it as soon as the loud seconds were 16 s back.
     */
    @Test
    fun playingOnFromAFitTheGainFollowsTheLiveRuleFromIt() {
        val loud = { s: Int -> s in 2..3 }
        val auto = AutoScale(ScaleLadder.ECG)
        auto.show(listOf(loudThenQuiet(20 * second, loud = loud)), 25f, 1..20 * second, view = 1, scrubbing = false)
        // The fit was at the sensor clock's second 20; a step up waits until second 28.
        for (moment in 81..111) {
            assertEquals(
                "${moment / 4.0} s",
                step(5f),
                auto.show(listOf(loudThenQuiet(moment * quarter, loud = loud)), 25f, null, view = 1, scrubbing = false).index,
            )
        }
        assertEquals(step(20f), auto.show(listOf(loudThenQuiet(28 * second, loud = loud)), 25f, null, view = 1, scrubbing = false).index)

        // Fitted again on quiet seconds, louder ones from 30 s bring it down as soon as they are more
        // than the two the live rule sets aside, in the second from 32 s.
        val louder = { s: Int -> s >= 30 }
        val again = AutoScale(ScaleLadder.ECG)
        assertEquals(step(20f), again.show(listOf(loudThenQuiet(29 * second, loud = louder)), 25f, 10 * second..29 * second, view = 1, scrubbing = false).index)
        assertEquals(step(20f), again.show(listOf(loudThenQuiet(31_990_000_000L, loud = louder)), 25f, null, view = 1, scrubbing = false).index)
        assertEquals(step(5f), again.show(listOf(loudThenQuiet(32_500_000_000L, loud = louder)), 25f, null, view = 1, scrubbing = false).index)
    }

    /**
     * Back at live from the past, the screen shows the live sweep at once, and the gain fits it: not
     * the gain the past was drawn at, nor the step the live rule would come to from the samples alone.
     */
    @Test
    fun goingBackToLiveFitsWhatTheScreenShows() {
        // The past was loud: drawn at 5 mm/mV.
        val auto = AutoScale(ScaleLadder.ECG)
        assertEquals(step(5f), auto.show(listOf(loudThenQuiet(30 * second) { true }), 25f, 20 * second..30 * second, view = 1, scrubbing = false).index)
        // Live is quiet but for 2 s at ±0.9 mV 18 s back, still on the 20 s the row shows.
        val atLive = loudThenQuiet(100 * second, seconds = 100) { false }
        for (i in 8_200 until 8_400) {
            if (i % 100 == 30) {
                atLive.values[i] = 900
            } else if (i % 100 == 33) {
                atLive.values[i] = -900
            }
        }
        val fitted = auto.show(listOf(atLive), 25f, 80 * second..100 * second, view = 2, scrubbing = false)
        // 1.8 mV fits 10 mm/mV in 80 % of 25 mm, 18 mm; 14 would need 25.2.
        assertEquals(step(10f), fitted.index)
        assertEquals("the live rule from the samples alone", step(20f), AutoScale(ScaleLadder.ECG).update(listOf(atLive), 25f).index)
    }

    /** While the timeline is dragged, the moment under the finger changes and the gain stays as it is. */
    @Test
    fun whileTheTimelineIsDraggedTheGainStaysAsItIs() {
        val auto = AutoScale(ScaleLadder.ECG)
        assertEquals(step(20f), auto.show(listOf(loudThenQuiet(40 * second) { false }), 25f, 20 * second..40 * second, view = 1, scrubbing = false).index)
        for (moment in listOf(30, 20, 12, 50)) {
            val underTheFinger = loudThenQuiet(moment * second) { true }
            assertEquals(
                "at $moment s",
                step(20f),
                auto.show(listOf(underTheFinger), 25f, (moment - 20) * second..moment * second, view = 1, scrubbing = true).index,
            )
        }
        // Let go at 50 s, the view is replaced, and the gain fits it.
        assertEquals(step(5f), auto.show(listOf(loudThenQuiet(50 * second) { true }), 25f, 30 * second..50 * second, view = 2, scrubbing = false).index)
    }

    @Test
    fun aFitWithNothingOnTheScreenChangesNothingAndAShortTraceIsNotMagnified() {
        val auto = AutoScale(ScaleLadder.ECG, initial = BandScale(index = step(14f), centre = 120))
        assertNull(auto.fit(listOf(loudThenQuiet(20 * second) { false }), 25f, 30 * second..40 * second))
        assertEquals(BandScale(index = step(14f), centre = 120), auto.scale)
        // Opened 3 s into a recording: what it shows fits 20 mm/mV, but no larger than the standard
        // step is taken until the trace has 8 s behind it, as the live rule takes none.
        assertEquals(ScaleLadder.ECG.standardIndex, auto.fit(listOf(loudThenQuiet(3 * second) { false }), 25f, 0..3 * second)?.index)
    }

    /** No sample comes in a gap, so nothing in one can change the gain the trace before it is drawn at. */
    @Test
    fun aGapLeavesTheGainAsItWas() {
        val live = AutoScale(ScaleLadder.ECG, initial = BandScale(index = step(5f), centre = 0))
        val inGap = (80..240).map { it * 250_000_000L }.map { now -> indexAt(quietingBeforeAGap(now), live) }
        assertEquals(listOf(step(5f)), inGap.distinct())
    }

    @Test
    fun aSmallDriftDoesNotMoveTheBand() {
        val auto = AutoScale(ScaleLadder.ECG, initial = BandScale(index = step(5f), centre = 550))
        // Middle 600, 50 µV from the centre: 0.25 mm at 5 mm/mV, under 10 % of the band.
        val scale = auto.update(listOf(beats(8, peak = 2_350, trough = -1_150)), bandMm = 25f)
        assertEquals(BandScale(index = step(5f), centre = 550), scale)
    }

    @Test
    fun aFlatTraceIsNotMagnifiedPastTheLaddersMinimumSpan() {
        // A span of zero counts as 0.5 mV: 20 mm at 40 mm/mV, within 80 % of a 26 mm band but not
        // of a 24 mm one, where the next step down, 28 mm/mV, takes 14 mm (20 mm/mV, before the steps
        // between the doublings, decision 0117).
        val auto = AutoScale(ScaleLadder.ECG, initial = BandScale(index = step(40f), centre = 0))
        // Long enough for a step above the standard one (see the hold time above).
        val flat = TraceSnapshot(LongArray(1_700) { it * (second / 100) }, IntArray(1_700))
        assertEquals(step(40f), auto.update(listOf(flat), bandMm = 26f).index)
        assertEquals(step(28f), auto.update(listOf(flat), bandMm = 24f).index)
    }

    /**
     * With steps about √2 apart rather than 2, a trace's size lies near the edge between two of them
     * more often (decision `0117`). Beats whose size wanders either side of the edge between 7.1 and
     * 10 mm/mV, a new size each second, keep to one step for minutes at a time rather than going up and
     * down with them: the larger step is taken only once it has fitted for 8 s, while about half the
     * seconds need the smaller.
     */
    @Test
    fun beatsWanderingAcrossTheEdgeBetweenTwoStepsDoNotMoveTheGainUpAndDown() {
        // R and S waves of ±0.9 to ±1.1 mV, at 100 Hz for 10 minutes. In 80 % of 25 mm, 10 mm/mV fits up
        // to ±1 mV and 7.1 mm/mV up to ±1.4 mV.
        val seconds = 600
        var seed = 2_026L
        val amplitudes = IntArray(seconds) {
            seed = seed * 6_364_136_223_846_793_005L + 1_442_695_040_888_963_407L
            900 + Math.floorMod(seed ushr 33, 201L).toInt()
        }
        val n = seconds * 100
        val t = LongArray(n) { (it + 1) * (second / 100) }
        val v = IntArray(n) {
            when (it % 100) {
                30 -> amplitudes[it / 100]
                33 -> -amplitudes[it / 100]
                else -> 0
            }
        }
        // At live, worked out every quarter second from what had arrived by then, after the first 16 s.
        val live = AutoScale(ScaleLadder.ECG)
        val steps = (16 * 4 until seconds * 4).map { quarter ->
            val received = quarter * 25
            val from = maxOf(0, received - 2_000)
            live.update(listOf(TraceSnapshot(t.copyOfRange(from, received), v.copyOfRange(from, received))), bandMm = 25f).index
        }
        val changes = steps.zipWithNext().count { (a, b) -> a != b }
        assertTrue("steps ${steps.toSet()}", setOf(step(7.1f), step(10f)).containsAll(steps.toSet()))
        // 6 in 9.7 minutes; without the hold, taking the step the last 8 s need at each moment, 92.
        val minutes = steps.size / 240
        assertTrue("$changes changes in $minutes minutes", changes <= minutes)
    }

    /**
     * An accelerometer axis carries gravity: one along it reads about +1 g at rest. At a
     * fixed 5 mm/g with its band's middle at zero, that is 5 mm above the middle of a row 8 mm tall,
     * off its top. Following the trace, the band moves to it as an automatic gain's does, and keeps the
     * step it was given (decision `0117`).
     */
    @Test
    fun aFixedGainWhoseBandFollowsTheTraceKeepsAnAxisCarryingGravityOnItsRow() {
        val fiveMmPerG = (0 until ScaleLadder.ACC.size).single { ScaleLadder.ACC.mmPerUnit(it) == 5f }
        val lying = beats(8, baseline = 1_000, peak = 1_150, trough = 900)
        val band = AutoScale(ScaleLadder.ACC, initial = BandScale(fiveMmPerG, centre = 0))
        val scale = band.follow(listOf(lying), bandMm = 8f)
        assertEquals(fiveMmPerG, scale.index)
        assertEquals(1_025, scale.centre)
        // Every value of it is on the row: within 4 mm of its middle.
        for (value in lying.values) assertTrue("$value mg", abs(value - scale.centre) * ScaleLadder.ACC.mmPerSample(scale.index) <= 4f)

        // It moves only once the trace has drifted past a tenth of the row, as an automatic gain's band does.
        assertEquals(1_025, band.follow(listOf(beats(8, baseline = 1_100, peak = 1_250, trough = 1_000)), bandMm = 8f).centre)
        assertEquals(1_225, band.follow(listOf(beats(8, baseline = 1_200, peak = 1_350, trough = 1_100)), bandMm = 8f).centre)
        // A trace too big for the step it was given is not drawn smaller.
        assertEquals(fiveMmPerG, band.follow(listOf(beats(8, peak = 8_000, trough = -8_000)), bandMm = 8f).index)
    }

    /** The step of the ECG ladder at [mmPerMv]. */
    private fun step(mmPerMv: Float): Int = (0 until ScaleLadder.ECG.size).single { ScaleLadder.ECG.mmPerUnit(it) == mmPerMv }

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
