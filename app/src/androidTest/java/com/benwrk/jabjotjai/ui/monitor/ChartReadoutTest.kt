package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.ChartTrace
import com.benwrk.jabjotjai.monitor.FrameTiming
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.SensorGap
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.monitor.TraceDisplay
import com.benwrk.jabjotjai.monitor.TraceSignal
import com.benwrk.jabjotjai.monitor.TraceSnapshot
import com.benwrk.jabjotjai.monitor.TrendFilter
import com.benwrk.jabjotjai.monitor.TrendSnapshot
import com.benwrk.jabjotjai.monitor.TrendSpan
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * A waveform graph's reading under a held finger, read as a test and a screen reader read it: as the
 * graph's content description (decision `0021`). Each ECG sample here has its own index as its
 * value, so the value read tells exactly which sample was picked.
 */
@RunWith(AndroidJUnit4::class)
class ChartReadoutTest {

    @get:Rule
    val compose = createComposeRule()

    private val s = 1_000_000_000L

    // One sample every 10 ms from 0 to 8 s on the sensor's clock, worth its own index.
    private fun ecg(skip: LongRange = LongRange.EMPTY): TraceSnapshot {
        val times = (0..800).map { it * 10_000_000L }.filterNot { it in skip }
        return TraceSnapshot(times.toLongArray(), times.map { (it / 10_000_000L).toInt() }.toIntArray())
    }

    private val header = HeaderRecord(
        schema = "2.0",
        segment = "test",
        app = "test",
        sdk = "test",
        device = Device(make = "test", model = "test", android = "17", api = 37),
        start = Stamp(wallMs = 0, monoNs = 0),
        sensor = Sensor(id = "0FA4E001", name = "Polar H10 0FA4E001"),
        sensorEpoch = "2000-01-01",
    )

    // The newest sample, at 8 s, arrived when the device's clock read 100 s; a second later the
    // cursor, which runs a second behind, has reached it.
    private val timing = FrameTiming(lastSampleTNs = 8 * s, receivedMonoNs = 100 * s)
    private val now = mutableLongStateOf(101 * s)
    private val heldX = mutableStateOf<Float?>(null)

    private fun showGraph(trace: TraceSnapshot, gaps: List<SensorGap> = emptyList(), interruptions: List<TimelineGap> = emptyList()): Float {
        val snapshot = mutableStateOf(MonitorSnapshot.EMPTY.copy(header = header, ecg = trace, ecgTiming = timing, ecgGaps = gaps))
        val widthPx = with(compose.density) { GRAPH_WIDTH.toPx() }
        compose.setContent {
            WaveReadout(
                snapshot = snapshot,
                nowMonoNs = now,
                heldX = heldX,
                channels = listOf(WaveChannel(name = null) { it.ecg }),
                timing = { it.ecgTiming },
                gaps = { it.ecgGaps },
                interruptions = { interruptions },
                unit = "µV",
                // 100 mm across, so at 25 mm/s the graph shows 4 s, from 4 s to the cursor at 8 s.
                pxPerMm = widthPx / 100f,
                mmPerSecond = { 25f },
                row = 0,
                rows = 1,
                display = TraceDisplay.SWEEP,
                color = Color.Green,
                description = "ECG chart",
                modifier = Modifier.width(GRAPH_WIDTH).height(100.dp),
            )
        }
        return widthPx
    }

    @Test
    fun theSampleUnderTheFingerIsReadAndFollowsIt() {
        val width = showGraph(ecg())
        // Halfway across a sweep whose cursor is at its left edge is 2 s before it: 6 s, sample 600.
        heldX.value = width / 2
        compose.onNode(hasContentDescription("600 µV", substring = true)).assertExists()
        // A quarter of the way across is 3 s before it: 5 s, sample 500.
        heldX.value = width / 4
        compose.onNode(hasContentDescription("500 µV", substring = true)).assertExists()
        compose.onAllNodes(hasContentDescription("600 µV", substring = true)).assertCountEquals(0)
    }

    @Test
    fun withNoFingerHeldTheGraphReadsNothing() {
        showGraph(ecg())
        compose.onAllNodes(hasContentDescription("µV", substring = true)).assertCountEquals(0)
    }

    @Test
    fun insideARecordedGapTheGraphSaysGapRatherThanTheNearestSample() {
        // No samples from 5.5 s to 6.5 s, recorded as a gap; the finger is at 6 s, 0.5 s from
        // either side, beyond a fingertip's reach.
        val width = showGraph(ecg(skip = 5_510_000_000L..6_490_000_000L), listOf(SensorGap(fromTNs = 5_500_000_000L, toTNs = 6_500_000_000L)))
        heldX.value = width / 2
        compose.onNode(hasContentDescription("gap", substring = true)).assertExists()
        compose.onAllNodes(hasContentDescription("µV", substring = true)).assertCountEquals(0)
    }

    /**
     * Between two segments, where the app was stopped, the graph says interruption (decision `0086`). It
     * used to give only the time there, since no gap is recorded for it.
     */
    @Test
    fun insideAnInterruptionTheGraphSaysInterruption() {
        // No samples from 5.5 s to 6.5 s on the sensor's clock, which the timing places at 97.5 to 98.5 s
        // on the device's, between two segments; the finger is at 6 s.
        val width = showGraph(ecg(skip = 5_510_000_000L..6_490_000_000L), interruptions = listOf(TimelineGap(97_500_000_000L, 98_500_000_000L)))
        heldX.value = width / 2
        compose.onNode(hasContentDescription("interruption", substring = true)).assertExists()
        compose.onAllNodes(hasContentDescription("µV", substring = true)).assertCountEquals(0)
        // Beside it, where there are samples, they are read as before.
        heldX.value = width / 4
        compose.onNode(hasContentDescription("500 µV", substring = true)).assertExists()
    }

    /**
     * A heart-rate row's line breaks at the end of the segment before an interruption, where it said gap;
     * over the interruption it says interruption, as the waveform rows do (decision `0086`).
     */
    @Test
    fun aHeartRateRowSaysInterruptionOverOneAndGapOverAnyOtherBreak() {
        // 72 bpm once a second for 20 s, a break as that segment ends, then from 45 s to the minute.
        val times = (0L..19L).map { it * s } + 19_500_000_000L + (45L..59L).map { it * s }
        val values = times.map { if (it == 19_500_000_000L) TrendSnapshot.BREAK else 72 }
        val heartRate = TrendSnapshot(times.toLongArray(), values.toIntArray(), BooleanArray(times.size) { true }, times.size)
        val interruptions = mutableStateOf(listOf(TimelineGap(19_500_000_000L, 45 * s)))
        val atMinute = mutableLongStateOf(60 * s)
        compose.setContent {
            TrendReadout(
                trends = { listOf(heartRate) },
                nowMonoNs = atMinute,
                heldX = heldX,
                // A minute across, scrolling, so the row runs from 0 s at its left to 60 s at its right.
                trace = ChartTrace(TraceSignal.HR, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_1),
                row = 0,
                unit = "bpm",
                filter = TrendFilter(),
                wallMsAt = { it / 1_000_000 },
                interruptions = { interruptions.value },
                color = Color.Green,
                description = "Heart rate chart",
                modifier = Modifier.width(GRAPH_WIDTH).height(100.dp),
            )
        }
        // Halfway across, about 30 s in, whatever room the scale takes at the row's right.
        heldX.value = with(compose.density) { GRAPH_WIDTH.toPx() } / 2
        compose.onNode(hasContentDescription("interruption", substring = true)).assertExists()
        // The same break, were it a dropout, is a gap.
        interruptions.value = emptyList()
        compose.onNode(hasContentDescription("gap", substring = true)).assertExists()
        compose.onAllNodes(hasContentDescription("interruption", substring = true)).assertCountEquals(0)
    }

    /**
     * Set to a language written in other digits, the app's process formats in them wherever it is not
     * told otherwise, as the playback bar's times were on the test phone in Arabic (Egypt) on 2026-12-01.
     */
    @Test
    fun aHeartRateIsReadInTheDigitsTheRestOfTheMonitorIsWrittenIn() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            // What makes the rest mean something: here a number is otherwise written in other digits.
            assertEquals("٧٢", String.format("%d", 72))
            // 72 bpm once a second for the last minute; scrolling, so the newest is at the trace's right edge.
            val heartRate = TrendSnapshot(LongArray(60) { it * s }, IntArray(60) { 72 }, BooleanArray(60) { true }, 60)
            // Made outside the composition, so it is not made again at each recomposition.
            val atMinute = mutableLongStateOf(60 * s)
            compose.setContent {
                TrendReadout(
                    trends = { listOf(heartRate) },
                    nowMonoNs = atMinute,
                    heldX = heldX,
                    trace = ChartTrace(TraceSignal.HR, display = TraceDisplay.SCROLL),
                    row = 0,
                    unit = "bpm",
                    filter = TrendFilter(),
                    wallMsAt = { it / 1_000_000 },
                    interruptions = { emptyList() },
                    color = Color.Green,
                    description = "Heart rate chart",
                    modifier = Modifier.width(GRAPH_WIDTH).height(100.dp),
                )
            }
            heldX.value = with(compose.density) { GRAPH_WIDTH.toPx() }
            compose.onNode(hasContentDescription("72 bpm", substring = true)).assertExists()
        } finally {
            Locale.setDefault(before)
        }
    }

    private companion object {
        val GRAPH_WIDTH = 400.dp
    }
}
