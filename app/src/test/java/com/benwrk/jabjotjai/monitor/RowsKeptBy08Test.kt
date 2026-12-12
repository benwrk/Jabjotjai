package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.monitor.SweepSpeed.MM_12_5
import com.benwrk.jabjotjai.monitor.SweepSpeed.MM_25
import com.benwrk.jabjotjai.monitor.SweepSpeed.MM_6_25
import com.benwrk.jabjotjai.monitor.TraceSignal.ACC
import com.benwrk.jabjotjai.monitor.TraceSignal.ACC_X
import com.benwrk.jabjotjai.monitor.TraceSignal.ECG
import com.benwrk.jabjotjai.monitor.TraceSignal.HR
import com.benwrk.jabjotjai.monitor.TraceSignal.RR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The chart rows 0.8 and earlier kept, made into traces that draw what they drew (`docs/spec.md`
 * `chart-defaults`). Each case is one that 0.8's own tests of its rows pinned, read now as traces.
 */
class RowsKeptBy08Test {

    private fun traces(text: String, legacySpeed: SweepSpeed = MM_25, ecg: TraceScale = TraceScale.Auto, acc: TraceScale = TraceScale.Auto) =
        RowsKeptBy08.traces(text, legacySpeed, ecg, acc)

    @Test
    fun theRowsShownWhenNoneWereKeptAreTheTracesAFreshInstallShows() {
        assertEquals(DEFAULT_CHART_TRACES, traces(RowsKeptBy08.DEFAULT))
    }

    @Test
    fun aCascadeIsOneTraceOfAsManyRowsAtTheSpeedOfItsFirst() {
        assertEquals(
            listOf(ChartTrace(ECG, rows = 3, speed = MM_12_5), ChartTrace(ACC)),
            traces("ECG@MM_12_5,>ECG@MM_25,>ECG@MM_25,ACC@MM_25"),
        )
    }

    @Test
    fun aJoinedGraphIsOneRowAsTallAsTheRowsItJoined() {
        assertEquals(listOf(ChartTrace(ECG, height = 2), ChartTrace(ACC)), traces("ECG@MM_25,+ECG@MM_25,ACC@MM_25"))
    }

    @Test
    fun aSeparateRowOfTheSameSignalIsATraceOfItsOwnAtItsOwnSpeed() {
        assertEquals(listOf(ChartTrace(ECG), ChartTrace(ECG, speed = MM_6_25)), traces("ECG@MM_25,ECG@MM_6_25"))
    }

    @Test
    fun aRelationToARowOfAnotherSignalIsIgnored() {
        assertEquals(
            listOf(ChartTrace(ECG), ChartTrace(ACC_X, speed = MM_6_25), ChartTrace(ECG, speed = MM_12_5)),
            traces("ECG@MM_25,+ACC_X@MM_6_25,>ECG@MM_12_5"),
        )
    }

    @Test
    fun aRowKeptWithoutItsSpeedIsReadAt08sDefault() {
        // As 0.5 and 0.6 kept a cascaded or joined row: its speed counts only below a row of another signal.
        assertEquals(listOf(ChartTrace(ECG, rows = 2, speed = MM_12_5)), traces("ECG@MM_12_5,>ECG"))
        assertEquals(listOf(ChartTrace(ACC, speed = MM_12_5), ChartTrace(ECG, speed = MM_25)), traces("ACC@MM_12_5,>ECG"))
    }

    @Test
    fun rowsKeptBy04CascadeAsTheyDidThenAtThatVersionsOneSpeed() {
        assertEquals(
            listOf(ChartTrace(ECG, rows = 2, speed = MM_12_5), ChartTrace(ACC, speed = MM_12_5)),
            traces("ECG,ECG,ACC", legacySpeed = MM_12_5),
        )
        assertEquals(
            listOf(ChartTrace(ECG, height = 2, speed = MM_12_5), ChartTrace(ACC, speed = MM_12_5)),
            traces("ECG,+ECG,ACC", legacySpeed = MM_12_5),
        )
    }

    @Test
    fun heartRateAndRrRowsKeepTheirSpanAndWhetherTheyScroll() {
        assertEquals(
            listOf(
                ChartTrace(HR, rows = 2, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_60),
                ChartTrace(RR, span = TrendSpan.MIN_5),
            ),
            traces("HR@MIN_60~SCROLL,>HR@MIN_1~SWEEP,RR@MIN_5~SWEEP"),
        )
    }

    @Test
    fun eachWaveformTraceTakesTheOneScaleItsSignalHad() {
        val ecg = TraceScale.Step(3)
        val acc = TraceScale.Step(5)
        assertEquals(
            listOf(
                ChartTrace(ECG, rows = 2, scale = ecg),
                ChartTrace(ACC, scale = acc),
                ChartTrace(ACC_X, scale = acc),
                ChartTrace(ECG, speed = MM_6_25, scale = ecg),
                ChartTrace(HR),
            ),
            traces("ECG@MM_25,>ECG@MM_25,ACC@MM_25,ACC_X@MM_25,ECG@MM_6_25,HR@MIN_15~SWEEP", ecg = ecg, acc = acc),
        )
    }

    // What a trace cannot draw as 0.8 did: its rows are all one height, it is folded across at most
    // five, and a row is at most four times another's height.
    @Test
    fun aCascadeHoldingAJoinedGraphGetsTheAverageHeightOfItsGraphsRounded() {
        // Graphs of two rows and one: 1.5, rounded up to 2.
        assertEquals(listOf(ChartTrace(ECG, rows = 2, height = 2)), traces("ECG@MM_25,+ECG@MM_25,>ECG@MM_25"))
        // Two, one and one: 1.33, rounded down to 1.
        assertEquals(listOf(ChartTrace(ECG, rows = 3, height = 1)), traces("ECG@MM_25,+ECG@MM_25,>ECG@MM_25,>ECG@MM_25"))
    }

    @Test
    fun aGraphJoinedFromMoreThanFourRowsOrACascadeOfMoreThanFiveIsCutToThat() {
        assertEquals(listOf(ChartTrace(ECG, height = 4), ChartTrace(HR)), traces("ECG@MM_25,+ECG,+ECG,+ECG,+ECG,HR@MIN_15~SWEEP"))
        assertEquals(listOf(ChartTrace(ECG, rows = 5)), traces("ECG@MM_25,>ECG,>ECG,>ECG,>ECG,>ECG"))
    }

    @Test
    fun textThatIsNotRows08WouldReadIsNothing() {
        assertNull(traces(""))
        assertNull(traces("ECG,PPG"))
        // 0.8 read at most six rows.
        assertNull(traces(List(7) { "ECG@MM_25" }.joinToString(",")))
    }
}
