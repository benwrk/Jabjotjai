package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.GapRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Samples
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules for the recording's connection, battery and gap count, kept once for the running
 * segment's model and the reader of earlier segments, so rewinding into either shows the same state.
 */
class CaptureStateTrackerTest {

    private fun event(name: String, levelPct: Int? = null) = EventRecord(0, 0, name, levelPct = levelPct)

    private val heartRate =
        HrRecord(0, 0, 60, listOf(1024), listOf(1000), rrAvailable = true, contact = true, contactSupported = true, correctedBpm = 0, ppgQuality = 0)

    @Test
    fun eachConnectionEventSetsTheConnection() {
        val tracker = CaptureStateTracker()
        for (name in listOf(RawEvents.CONNECTING, RawEvents.CONNECTED, RawEvents.DISCONNECTED)) {
            assertTrue(name, tracker.accept(event(name)))
            assertEquals(name, tracker.state.connection)
        }
    }

    @Test
    fun aBatteryEventSetsTheBatteryAndTheSameLevelAgainChangesNothing() {
        val tracker = CaptureStateTracker()
        assertTrue(tracker.accept(event(RawEvents.BATTERY, levelPct = 80)))
        assertEquals(80, tracker.state.batteryPercentage)
        assertFalse(tracker.accept(event(RawEvents.BATTERY, levelPct = 80)))
    }

    @Test
    fun theDevicesBluetoothIsOffFromAnOffUntilAnOnAndANewSegmentStartsWithItOn() {
        fun power(value: String) = EventRecord(0, 0, RawEvents.BLE_POWER, value = value)
        val tracker = CaptureStateTracker()
        assertFalse(tracker.accept(power(RawEvents.BLE_POWER_ON)))
        assertTrue(tracker.accept(power(RawEvents.BLE_POWER_OFF)))
        assertTrue(tracker.state.bluetoothOff)
        // A disconnection, as follows Bluetooth going off, leaves it off.
        tracker.accept(event(RawEvents.DISCONNECTED))
        assertTrue(tracker.state.bluetoothOff)
        assertTrue(tracker.accept(power(RawEvents.BLE_POWER_ON)))
        assertFalse(tracker.state.bluetoothOff)
        tracker.accept(power(RawEvents.BLE_POWER_OFF))
        tracker.accept(Samples.header)
        assertFalse(tracker.state.bluetoothOff)
    }

    @Test
    fun everyGapCountsOneWhateverItsStream() {
        val tracker = CaptureStateTracker()
        assertTrue(tracker.accept(GapRecord(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 1)))
        assertTrue(tracker.accept(GapRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 1)))
        assertEquals(2, tracker.state.gaps)
    }

    @Test
    fun eachSegmentStartsWithNothingOfTheOneBefore() {
        val tracker = CaptureStateTracker()
        tracker.accept(event(RawEvents.CONNECTED))
        tracker.accept(event(RawEvents.BATTERY, levelPct = 80))
        tracker.accept(GapRecord(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 1))
        assertTrue(tracker.accept(Samples.header))
        assertEquals(CaptureStateAt.INITIAL, tracker.state)
        // A segment's own header, its first line, changes nothing.
        assertFalse(tracker.accept(Samples.header))
    }

    @Test
    fun otherRecordsAndOtherEventsChangeNothing() {
        val tracker = CaptureStateTracker()
        assertFalse(tracker.accept(heartRate))
        assertFalse(tracker.accept(event(RawEvents.STREAM_STARTED)))
        assertEquals(CaptureStateAt.INITIAL, tracker.state)
    }

    @Test
    fun aReaderStartingPartWayGoesOnFromTheStateItIsGiven() {
        val tracker = CaptureStateTracker()
        tracker.startFrom(CaptureStateAt(RawEvents.CONNECTED, batteryPercentage = 50, gaps = 3, bluetoothOff = true))
        tracker.accept(GapRecord(RawStreams.ACC, RawEvents.DISCONNECTED, fromMonoNs = 1))
        assertEquals(CaptureStateAt(RawEvents.CONNECTED, batteryPercentage = 50, gaps = 4, bluetoothOff = true), tracker.state)
    }
}
