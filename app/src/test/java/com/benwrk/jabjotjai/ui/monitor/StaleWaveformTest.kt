package com.benwrk.jabjotjai.ui.monitor

import com.benwrk.jabjotjai.monitor.MonitorModel
import com.benwrk.jabjotjai.monitor.Sweep
import com.benwrk.jabjotjai.monitor.TraceDisplay
import com.benwrk.jabjotjai.monitor.TraceStrip
import com.benwrk.jabjotjai.monitor.currentHeartRate
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.ui.recordings.EcgTail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The monitor's ECG row at live, ten minutes after ECG stopped arriving while heart rate went on and
 * the sensor stayed connected, so nothing else on the screen changes. The row once held its last
 * sweep whole, as if current (decision `0053`); Main's strip of the same ECG is empty by then
 * ([EcgTail]).
 *
 * The Canvas in [SweepTrace] cannot be drawn in a JVM test, so this works out what it draws as it
 * does: [Sweep.cursorNs] from the stream's timing, and [TraceStrip.runs] of the samples kept.
 */
class StaleWaveformTest {

    private val second = 1_000_000_000L
    private val step = second / 130

    private fun MonitorModel.feed(record: RawRecord) = accept(RawLine.Record(record))

    /** The [index]th second of ECG, with one beat in it, arriving as it ends. */
    private fun frame(index: Int) = EcgRecord(
        wallMs = 0,
        monoNs = (index + 1) * second,
        tNs = List(130) { index * second + it * step },
        uV = List(130) { if (it == 60) 1_000 else 0 },
    )

    /** How many seconds of ECG a 6 s row draws at [nowNs]. */
    private fun secondsDrawn(model: MonitorModel, nowNs: Long, display: TraceDisplay): Double {
        val snapshot = model.snapshot()
        val strip = TraceStrip(Sweep.cursorNs(requireNotNull(snapshot.ecgTiming), nowNs), 6 * second, 1, display)
        val drawn = strip.runs(snapshot.ecg.tNs).sumOf { snapshot.ecg.tNs[it.last] - snapshot.ecg.tNs[it.first] }
        return drawn.toDouble() / second
    }

    @Test
    fun anEcgStreamThatStoppedTenMinutesAgoLeavesItsScrollEmpty() = emptyTenMinutesAfterEcgStopped(TraceDisplay.SCROLL)

    @Test
    fun anEcgStreamThatStoppedTenMinutesAgoLeavesItsSweepEmpty() = emptyTenMinutesAfterEcgStopped(TraceDisplay.SWEEP)

    private fun emptyTenMinutesAfterEcgStopped(display: TraceDisplay) {
        val model = MonitorModel()
        val mainsStrip = EcgTail()
        model.feed(EventRecord(wallMs = 0, monoNs = 0, event = RawEvents.CONNECTED))
        for (i in 0 until 60) {
            model.feed(frame(i))
            mainsStrip.add(frame(i))
        }
        assertNotNull("Main's strip was never drawn", mainsStrip.runsAt(60 * second))
        assertEquals("the row was never drawn", 5.9, secondsDrawn(model, 60 * second, display), 0.2)

        // ECG alone stops; heart rate keeps coming, and the sensor stays connected.
        val now = 660 * second
        model.feed(Samples.hr.copy(monoNs = now - second / 2))
        assertEquals(RawEvents.CONNECTED, model.snapshot().connection)
        assertNotNull("heart rate is still current", model.snapshot().currentHeartRate(now))
        assertNull("Main's strip is empty by now", mainsStrip.runsAt(now))
        assertEquals("seconds of ECG the row draws, ten minutes after the last of it arrived", 0.0, secondsDrawn(model, now, display), 0.0)
    }
}
