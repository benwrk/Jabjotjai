package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveReadoutTest {

    private val s = 1_000_000_000L
    private val ms = 1_000_000L

    @Test
    fun aSweepReadsThisSweepLeftOfItsCursorAndTheOneBeforeRightOfIt() {
        // Rows 6 s wide, one row, cursor 9 s in: halfway across.
        assertEquals(7_500 * ms, TraceStrip(9 * s, 6 * s, 1, TraceDisplay.SWEEP).timeAt(0, 0.25f))
        assertEquals(4_500 * ms, TraceStrip(9 * s, 6 * s, 1, TraceDisplay.SWEEP).timeAt(0, 0.75f))
    }

    @Test
    fun aCascadesRowsAreDifferentMomentsAtTheSamePlaceAcross() {
        // Two rows of 6 s, cursor 15 s in: a quarter of the way along the 12 s strip, halfway across
        // the top row. Halfway across the bottom row is a row's width of time earlier.
        assertEquals(15 * s, TraceStrip(15 * s, 6 * s, 2, TraceDisplay.SWEEP).timeAt(0, 0.5f))
        assertEquals(9 * s, TraceStrip(15 * s, 6 * s, 2, TraceDisplay.SWEEP).timeAt(1, 0.5f))
        assertEquals(13_500 * ms, TraceStrip(15 * s, 6 * s, 2, TraceDisplay.SWEEP).timeAt(0, 0.25f))
    }

    @Test
    fun aTimeReadOffAWaveformIsWhereTheSweepDrawsIt() {
        val rowNs = 6 * s
        val cursor = 1_000 * s + 123_456_789L
        for (t in listOf(cursor - 100 * ms, cursor - 5 * s, cursor - 11 * s)) {
            val along = Sweep.cascadeAcross(t, rowNs, 2)
            val row = along.toInt()
            // Within 50 microseconds: a position across the row is a float.
            assertEquals(t.toDouble(), TraceStrip(cursor, rowNs, 2, TraceDisplay.SWEEP).timeAt(row, along - row).toDouble(), 50_000.0)
        }
    }

    private fun trace(vararg samples: Pair<Long, Int>) =
        TraceSnapshot(samples.map { it.first }.toLongArray(), samples.map { it.second }.toIntArray())

    @Test
    fun theNearestSampleWithinReachIsReadOnEitherSide() {
        val ecg = trace(100 * ms to -40, 108 * ms to 15, 116 * ms to 900)
        assertEquals(WavePoint(108 * ms, 15), nearestSample(ecg, 110 * ms, 0, s, withinNs = 5 * ms))
        assertEquals(WavePoint(116 * ms, 900), nearestSample(ecg, 113 * ms, 0, s, withinNs = 5 * ms))
        // Exactly on a sample.
        assertEquals(WavePoint(100 * ms, -40), nearestSample(ecg, 100 * ms, 0, s, withinNs = 5 * ms))
    }

    @Test
    fun nothingIsReadBeyondReachSoNotAcrossAGap() {
        // A second without samples between the two halves.
        val ecg = trace(100 * ms to 1, 108 * ms to 2, 1_108 * ms to 3, 1_116 * ms to 4)
        assertNull(nearestSample(ecg, 600 * ms, 0, 2 * s, withinNs = 76 * ms))
        assertNull(nearestSample(trace(), 600 * ms, 0, 2 * s, withinNs = 76 * ms))
    }

    @Test
    fun onlyTheShownStretchIsRead() {
        val ecg = trace(100 * ms to 1, 108 * ms to 2, 116 * ms to 3, 124 * ms to 4)
        // 100 and 124 are outside (from, to]: the nearest shown sample within reach is read instead.
        assertEquals(WavePoint(108 * ms, 2), nearestSample(ecg, 101 * ms, fromNs = 100 * ms, toNs = 116 * ms, withinNs = 10 * ms))
        assertEquals(WavePoint(116 * ms, 3), nearestSample(ecg, 123 * ms, fromNs = 100 * ms, toNs = 116 * ms, withinNs = 10 * ms))
        // Nothing shown at all.
        assertNull(nearestSample(ecg, 110 * ms, fromNs = 200 * ms, toNs = 300 * ms, withinNs = s))
    }

    @Test
    fun aGapCoversOnlyTheTimeBetweenItsTwoSamples() {
        val gaps = listOf(SensorGap(fromTNs = 2 * s, toTNs = 5 * s))
        assertTrue(inGap(gaps, 3 * s))
        // Its ends are samples, which are not in the gap.
        assertFalse(inGap(gaps, 2 * s))
        assertFalse(inGap(gaps, 5 * s))
        assertFalse(inGap(gaps, 6 * s))
        assertFalse(inGap(emptyList(), 3 * s))
    }

    @Test
    fun aSamplesWallClockTimeIsWhereTheSweepPlacesItOnTheDevicesClocks() {
        // The sensor's clock runs 4 s behind the device's monotonic one, by the soonest frame.
        val timing = FrameTiming(lastSampleTNs = 1 * s, receivedMonoNs = 5 * s)
        val start = Stamp(wallMs = 1_795_000_000_000, monoNs = 2 * s)
        // 1.5 s on the sensor is 5.5 s on the device, 3.5 s after the header.
        assertEquals(1_795_000_003_500, sensorWallMs(1_500 * ms, timing, start))
        // Below a millisecond is dropped, not rounded up.
        assertEquals(1_795_000_003_500, sensorWallMs(1_500 * ms + 999_999, timing, start))
    }
}
