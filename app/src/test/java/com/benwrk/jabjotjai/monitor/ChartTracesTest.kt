package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.monitor.TraceSignal.ACC_X
import com.benwrk.jabjotjai.monitor.TraceSignal.ECG
import com.benwrk.jabjotjai.monitor.TraceSignal.HR
import com.benwrk.jabjotjai.monitor.TraceSignal.RR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
            ChartTrace(ECG, rows = 3, height = 2, TraceDisplay.SCROLL, SweepSpeed.MM_12_5, scale = TraceScale.Step(4)),
            ChartTrace(ACC_X, height = 4, speed = SweepSpeed.MM_6_25),
            ChartTrace(HR, rows = 2, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_60),
        )
        val text = encodeChartTraces(traces)
        // Every setting is written, the defaults too, so changing a default later changes no kept trace.
        assertEquals(
            """[{"signal":"ECG","rows":3,"height":2,"display":"SCROLL","speed":"MM_12_5","span":"MIN_15","scale":{"type":"step","index":4}},""" +
                """{"signal":"ACC_X","rows":1,"height":4,"display":"SWEEP","speed":"MM_6_25","span":"MIN_15","scale":{"type":"auto"}},""" +
                """{"signal":"HR","rows":2,"height":1,"display":"SCROLL","speed":"MM_25","span":"MIN_60","scale":{"type":"auto"}}]""",
            text,
        )
        assertEquals(traces, decodeChartTraces(text))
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
        assertNull(decodeChartTraces("""[{"signal":"PPG"}]"""))
        assertNull(decodeChartTraces("""[{"rows":1}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ECG","rows":0}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ECG","rows":6}]"""))
        assertNull(decodeChartTraces("""[{"signal":"ECG","height":5}]"""))
        // A step beyond its signal's ladder, and a step on heart rate, which has none.
        assertNull(decodeChartTraces("""[{"signal":"ECG","scale":{"type":"step","index":5}}]"""))
        assertNull(decodeChartTraces("""[{"signal":"HR","scale":{"type":"step","index":0}}]"""))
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
    fun theModelKeepsAsManySweepsAsTheWaveformTraceOfTheMostRows() {
        val traces = listOf(ChartTrace(ECG, rows = 2), ChartTrace(ACC_X, rows = 3), ChartTrace(HR, rows = 5))
        // Heart-rate and RR traces draw on the recording's whole history, so they need no sweeps kept.
        assertEquals(3, mostWaveformRows(traces))
        assertEquals(1, mostWaveformRows(listOf(ChartTrace(HR, rows = 4))))
    }

    @Test
    fun showingAnotherSignalScalesItAutomaticallySinceAStepOfOneLadderIsNotAnothers() {
        val ecg = ChartTrace(ECG, rows = 2, height = 3, speed = SweepSpeed.MM_50, scale = TraceScale.Step(4))
        assertEquals(ChartTrace(ACC_X, rows = 2, height = 3, speed = SweepSpeed.MM_50, scale = TraceScale.Auto), ecg.showing(ACC_X))
        assertEquals(ecg, ecg.showing(ECG))
    }
}
