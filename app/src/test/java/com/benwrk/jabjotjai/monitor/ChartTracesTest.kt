package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.monitor.TraceSignal.ACC_X
import com.benwrk.jabjotjai.monitor.TraceSignal.ECG
import com.benwrk.jabjotjai.monitor.TraceSignal.HR
import com.benwrk.jabjotjai.monitor.TraceSignal.RR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ChartTracesTest {

    @Test
    fun theDefaultIsTwoRowsOfEcgAboveHeartRateAndRr() {
        // As 0.7 set it (`docs/spec.md` 0.7 item 2), and 0.9 keeps it (0.9 item 2).
        assertEquals(
            listOf(
                ChartTrace(ECG, rows = 2, height = 1, TraceDisplay.SWEEP, SweepSpeed.MM_25, scale = TraceScale.Auto),
                ChartTrace(HR, rows = 1, height = 1, TraceDisplay.SWEEP, span = TrendSpan.MIN_15, scale = TraceScale.Auto),
                ChartTrace(RR, rows = 1, height = 1, TraceDisplay.SWEEP, span = TrendSpan.MIN_15, scale = TraceScale.Auto),
            ),
            DEFAULT_CHART_TRACES,
        )
    }

    @Test
    fun tracesAreKeptAsJsonAndReadBack() {
        val traces = listOf(
            ChartTrace(ECG, rows = 3, height = 2, TraceDisplay.SCROLL, SweepSpeed.MM_12_5, scale = TraceScale.Step(4), baseline = Baseline.ZERO),
            ChartTrace(ACC_X, height = 4, speed = SweepSpeed.MM_6_25),
            ChartTrace(HR, rows = 2, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_60),
        )
        val text = encodeChartTraces(traces)
        // Every setting is written, the defaults too, so changing a default later changes no kept trace.
        assertEquals(
            """[{"signal":"ECG","rows":3,"height":2,"display":"SCROLL","speed":"MM_12_5","span":"MIN_15",""" +
                """"scale":{"type":"step","index":4},"baseline":"ZERO"},""" +
                """{"signal":"ACC_X","rows":1,"height":4,"display":"SWEEP","speed":"MM_6_25","span":"MIN_15","scale":{"type":"auto"},"baseline":"FOLLOWS"},""" +
                """{"signal":"HR","rows":2,"height":1,"display":"SCROLL","speed":"MM_25","span":"MIN_60","scale":{"type":"auto"},"baseline":"FOLLOWS"}]""",
            text,
        )
        assertEquals(traces, decodeChartTraces(text))
    }

    /**
     * A trace kept before there was a choice of baseline was drawn at a fixed gain with its band's
     * middle at zero, which left an accelerometer axis, carrying gravity, far off its row. It reads as
     * following the trace, the default (decision `0117`). Kept without a baseline, its step is a place on
     * the ladder that only doubled, 20 mm/g at step 4, which is step 8 of today's (decision `0128`).
     */
    @Test
    fun aFixedGainKeptBeforeThereWasAChoiceOfBaselineFollowsTheTrace() {
        val keptBy012 = """[{"signal":"ACC_Z","rows":1,"height":1,"display":"SWEEP","speed":"MM_25","span":"MIN_15","scale":{"type":"step","index":4}}]"""
        val read = decodeChartTraces(keptBy012)
        assertEquals(listOf(ChartTrace(TraceSignal.ACC_Z, scale = TraceScale.Step(8), baseline = Baseline.FOLLOWS)), read)
        assertEquals(true, read?.single()?.bandFollowsTrace)
        // Set at zero, it does not; an automatic gain always does.
        assertEquals(false, ChartTrace(ECG, scale = TraceScale.Step(4), baseline = Baseline.ZERO).bandFollowsTrace)
        assertEquals(true, ChartTrace(ECG, baseline = Baseline.ZERO).bandFollowsTrace)
    }

    /**
     * Which ladder a fixed step is a place on is said by the trace it is kept in, which an earlier build
     * keeping traces of its own replaces whole: one kept with a baseline, as every build with steps of
     * about √2 keeps it, is on those; one kept without, as 0.12 and earlier keep it, is on the ladder that
     * only doubled, and is read at twice its place (decision `0128`).
     */
    @Test
    fun aStepIsAPlaceOnTheLadderThatOnlyDoubledWhenItsTraceWasKeptWithoutABaseline() {
        // A trace of the signal kept at the step, then more of what it was kept with.
        fun trace(signal: String, index: Int, more: String = "") = """{"signal":"$signal","scale":{"type":"step","index":$index}$more}"""
        fun scales(vararg traces: String) = decodeChartTraces(traces.joinToString(",", "[", "]"))?.map { it.scale }
        val follows = ",\"baseline\":\"FOLLOWS\""

        assertEquals(listOf(TraceScale.Step(3), TraceScale.Step(6)), scales(trace("ECG", 3, follows), trace("ECG", 3)))
        // Set at zero, the same; and an automatic gain has no place to read.
        assertEquals(listOf(TraceScale.Step(3)), scales(trace("ECG", 3, ",\"baseline\":\"ZERO\"")))
        assertEquals(listOf(TraceScale.Auto), scales("""{"signal":"ECG","scale":{"type":"auto"}}"""))
        // The first and the last step of each ladder, the ECG's and the accelerometer's, as each kind of build keeps it.
        assertEquals(listOf(TraceScale.Step(0), TraceScale.Step(0)), scales(trace("ACC", 0, follows), trace("ACC", 0)))
        assertEquals(listOf(TraceScale.Step(8), TraceScale.Step(8)), scales(trace("ECG", 8, follows), trace("ECG", 4)))
        assertEquals(listOf(TraceScale.Step(10), TraceScale.Step(10)), scales(trace("ACC_X", 10, follows), trace("ACC_X", 5)))
    }

    @Test
    fun aSettingLeftOutReadsAsItsDefaultAndOneNotKnownIsPassedOver() {
        assertEquals(
            listOf(ChartTrace(RR, rows = 2)),
            decodeChartTraces("""[{"signal":"RR","rows":2,"colour":"red"}]"""),
        )
    }

    @Test
    fun textThatIsNotAListOfTracesTheMenuCouldSetReadsAsNothing() {
        assertNull(decodeChartTraces(""))
        assertNull(decodeChartTraces("ECG@MM_25"))
        assertNull(decodeChartTraces("[]"))
        // JSON, but not a list, and a list of something other than traces.
        assertNull(decodeChartTraces("""{"signal":"ECG"}"""))
        assertNull(decodeChartTraces("[7]"))
        assertNull(decodeChartTraces("""[{"signal":"PPG"}]"""))
        assertNull(decodeChartTraces("""[{"rows":1}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ECG","rows":0}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ECG","rows":6}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ECG","height":5}]"""))
        // A step beyond its signal's ladder, today's or one that only doubled, and a step on heart rate, which has none.
        assertNull(decodeChartTraces("""[{"signal":"ECG","scale":{"type":"step","index":9},"baseline":"FOLLOWS"}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ECG","scale":{"type":"step","index":5}}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ACC_Y","scale":{"type":"step","index":11},"baseline":"FOLLOWS"}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ACC_Y","scale":{"type":"step","index":6}}]"""))
        assertNull(decodeChartTraces("""[{"signal":"HR","scale":{"type":"step","index":0},"baseline":"FOLLOWS"}]"""))
    }

    @Test
    fun theChartHoldsAtMostTenRowsInAll() {
        val ten = listOf(ChartTrace(ECG, rows = 5), ChartTrace(ECG, rows = 3), ChartTrace(HR, rows = 2))
        assertEquals(10, chartRows(ten))
        assertEquals(ten, decodeChartTraces(encodeChartTraces(ten)))
        val eleven = ten + ChartTrace(RR)
        assertNull(decodeChartTraces(encodeChartTraces(eleven)))
    }

    @Test
    fun eachRowTakesItsTracesHeightAsAShareOfTheChart() {
        // The default: four rows of one height, a quarter each.
        assertEquals(listOf(0.25f, 0.25f, 0.25f), DEFAULT_CHART_TRACES.map { it.rowShare(DEFAULT_CHART_TRACES) })
        // A trace of two rows at height 1 takes as much of the chart as a trace of one row at height 2.
        val traces = listOf(ChartTrace(ECG, rows = 2, height = 1), ChartTrace(HR, height = 2), ChartTrace(RR, height = 4))
        val shares = traces.map { it.rowShare(traces) }
        assertEquals(listOf(0.125f, 0.25f, 0.5f), shares)
        assertEquals(traces[0].rows * shares[0], traces[1].rows * shares[1])
        assertEquals(1f, traces.indices.sumOf { (traces[it].rows * shares[it]).toDouble() }.toFloat(), 1e-6f)
    }

    @Test
    fun theModelKeepsASlowSweepForEachRowOfTheWaveformTraceOfTheMostRows() {
        val sweep = MonitorModel.DEFAULT_KEEP_NS
        val traces = listOf(ChartTrace(ECG, rows = 2), ChartTrace(ACC_X, rows = 3), ChartTrace(HR, rows = 5))
        // Heart-rate and RR traces draw on the recording's whole history, so they need nothing kept.
        assertEquals(3 * sweep, ChartHistory.of(traces).keepNs)
        assertEquals(sweep, ChartHistory.of(listOf(ChartTrace(HR, rows = 4))).keepNs)
    }

    @Test
    fun aDragReadsWhatTheSlowestAndLongestTraceShows() {
        val s = 1_000_000_000L
        assertEquals(40 * s, ChartHistory.of(listOf(ChartTrace(ECG, rows = 2), ChartTrace(ACC_X, speed = SweepSpeed.MM_6_25))).shownNs)
        assertEquals(30 * s, ChartHistory.of(listOf(ChartTrace(ECG, rows = 3), ChartTrace(HR))).shownNs)
        // Never less than the vitals and a band need: the last 8 s a band follows while the timeline is
        // dragged, 9 s. The gain stays as it was while the finger is down and fits what the screen shows
        // once it is lifted, so it no longer needs the 17 s an automatic gain judges from (decision 0118).
        assertEquals(9 * s, ChartHistory.of(listOf(ChartTrace(ECG, speed = SweepSpeed.MM_50))).shownNs)
        assertEquals(9 * s, ChartHistory.of(listOf(ChartTrace(RR))).shownNs)
        assertEquals(20 * s, ChartHistory.of(listOf(ChartTrace(ECG, rows = 2))).shownNs)
        assertEquals(true, 9 * s > AutoScale.LOOKBACK_NS)
    }

    /** The live waveforms are read from that many bytes before the end of the file, so a slow sweep fills at once. */
    @Test
    fun theEndOfAFileReadBackHoldsTheWaveformKept() {
        val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())
        // Those recorded at the settings the app still asks for; the earliest hold a few seconds of ECG or none.
        val files = reference.walk().filter { it.name.endsWith(".jsonl") && it.length() > 200_000 }.toList()
        assertEquals(6, files.size)
        for (file in files) {
            val times = lineTimes(file)
            val bytesPerSecond = file.length() * 1_000_000_000L / (times.max() - times.min())
            assertEquals("${file.name} takes $bytesPerSecond bytes a second", true, bytesPerSecond < ChartHistory.MOST_BYTES_PER_SECOND)
        }
        assertEquals(40 * ChartHistory.MOST_BYTES_PER_SECOND, ChartHistory.of(listOf(ChartTrace(ECG))).keepBytes)
    }

    @Test
    fun showingAnotherSignalScalesItAutomaticallySinceAStepOfOneLadderIsNotAnothers() {
        val ecg = ChartTrace(ECG, rows = 2, height = 3, speed = SweepSpeed.MM_50, scale = TraceScale.Step(4))
        assertEquals(ChartTrace(ACC_X, rows = 2, height = 3, speed = SweepSpeed.MM_50, scale = TraceScale.Auto), ecg.showing(ACC_X))
        assertEquals(ecg, ecg.showing(ECG))
        // A range of heart rate, in bpm, is not one of RR, in ms.
        assertEquals(TraceScale.Auto, ChartTrace(HR, scale = TraceScale.Range(40, 180)).showing(RR).scale)
    }

    @Test
    fun aFixedRangeIsKeptAndReadBack() {
        val traces = listOf(ChartTrace(HR, scale = TraceScale.Range(40, 180)), ChartTrace(RR, scale = TraceScale.Range(0, 3_000)))
        val text = encodeChartTraces(traces)
        assertEquals(true, """"scale":{"type":"range","low":40,"high":180}""" in text)
        assertEquals(traces, decodeChartTraces(text))
    }

    @Test
    fun aRangeTheMenuCouldNotSetReadsAsNothing() {
        fun hr(low: Int, high: Int) = decodeChartTraces(encodeChartTraces(listOf(ChartTrace(HR, scale = TraceScale.Range(low, high)))))
        assertEquals(listOf(ChartTrace(HR, scale = TraceScale.Range(0, 300))), hr(0, 300))
        // Low not below high, off the 10 bpm steps, below 0 or above 300.
        assertNull(hr(100, 100))
        assertNull(hr(120, 100))
        assertNull(hr(45, 100))
        assertNull(hr(-10, 100))
        assertNull(hr(40, 310))
        // RR's steps are 100 ms, and a waveform has no range at all.
        assertNull(decodeChartTraces(encodeChartTraces(listOf(ChartTrace(RR, scale = TraceScale.Range(400, 1_050))))))
        assertNull(decodeChartTraces(encodeChartTraces(listOf(ChartTrace(ECG, scale = TraceScale.Range(0, 100))))))
    }

    @Test
    fun aRangeFixedFromTheOneInUseIsRoundedOutToStepsWithinTheirBounds() {
        assertEquals(TraceScale.Range(40, 100), RangeSteps.HR.fixed(47, 93))
        assertEquals(TraceScale.Range(0, 20), RangeSteps.HR.fixed(-10, 20))
        assertEquals(TraceScale.Range(290, 300), RangeSteps.HR.fixed(290, 400))
        assertEquals(TraceScale.Range(290, 300), RangeSteps.HR.fixed(300, 300))
        assertEquals(TraceScale.Range(500, 1_300), RangeSteps.RR.fixed(512, 1_250))
        for (range in listOf(RangeSteps.HR.fixed(47, 93), RangeSteps.HR.initial)) assertEquals(true, RangeSteps.HR.allows(range))
        assertEquals(true, RangeSteps.RR.allows(RangeSteps.RR.initial))
    }

    @Test
    fun aHeartRateTraceIsDrawnAcrossItsFixedRangeWhateverItsValuesAndOtherwiseAcrossThem() {
        val s = 1_000_000_000L
        val series = TrendSeries()
        for ((i, bpm) in listOf(52, 61, 70, 148).withIndex()) series.append((i + 1) * s, bpm)
        val trends = listOf(series.snapshot())
        val now = 10 * s
        assertEquals(60 to 100, ChartTrace(HR, span = TrendSpan.MIN_1, scale = TraceScale.Range(60, 100)).trendRangeAt(trends, now, TrendFilter()))
        // Automatic: the values shown, rounded out to 10 bpm.
        assertEquals(50 to 150, ChartTrace(HR, span = TrendSpan.MIN_1).trendRangeAt(trends, now, TrendFilter()))
        // Automatic with nothing to fit it to.
        assertNull(ChartTrace(HR, span = TrendSpan.MIN_1).trendRangeAt(listOf(TrendSnapshot.EMPTY), now, TrendFilter()))
    }
}
