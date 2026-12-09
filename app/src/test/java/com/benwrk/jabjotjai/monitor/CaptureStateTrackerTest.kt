package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.DropoutState
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.StreamDropout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules for the recording's connection, battery and dropouts, kept once for the running
 * segment's model and the reader of earlier segments, so rewinding into either shows the same state.
 * How dropouts are told apart is `DropoutsTest`'s; here, how they sit in the state.
 */
class CaptureStateTrackerTest {

    private fun event(name: String, levelPct: Int? = null, monoNs: Long = 0) = EventRecord(0, monoNs, name, levelPct = levelPct)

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

    /**
     * Counted when the connection is lost, not when the streams come back, which, with a `dropout`
     * record each, used to count one each: a disconnection of three streams read as three, and only
     * once it was over.
     */
    @Test
    fun aDisconnectionCountsOnceAsItHappens() {
        val tracker = CaptureStateTracker()
        tracker.accept(heartRate)
        tracker.accept(Samples.ecg.copy(monoNs = 0))
        assertTrue(tracker.accept(event(RawEvents.DISCONNECTED, monoNs = 1)))
        assertEquals(1, tracker.state.dropoutCount)
        tracker.accept(Samples.ecg.copy(monoNs = 5))
        tracker.accept(heartRate.copy(monoNs = 5))
        assertEquals(1, tracker.state.dropoutCount)
        assertEquals(emptySet<String>(), tracker.state.dropouts.out)
    }

    /**
     * A new segment starts with none of the connection or battery the one before it ended in, but its
     * dropouts count on after the earlier segment's, since the count is the whole recording's: it
     * used to start again at 0 in each segment of a resumed recording.
     */
    @Test
    fun eachSegmentStartsWithNothingOfTheOneBeforeButItsDropouts() {
        val tracker = CaptureStateTracker()
        tracker.accept(event(RawEvents.CONNECTED))
        tracker.accept(event(RawEvents.BATTERY, levelPct = 80))
        tracker.accept(heartRate)
        tracker.accept(event(RawEvents.DISCONNECTED))
        assertTrue(tracker.accept(Samples.header))
        val started = DropoutState(startNs = Samples.header.start.monoNs)
        assertEquals(CaptureStateAt.INITIAL.copy(dropouts = started, dropoutsBefore = 1), tracker.state)
        assertEquals(1, tracker.state.dropoutCount)
        // A segment's own header, its first line, changes nothing but where its streams are waited for
        // from (decision `0078`), which a reader starting part-way then has.
        assertFalse(tracker.accept(Samples.header.copy(segment = "20261127T091530Z-3f9a")))
        val first = CaptureStateTracker()
        assertTrue(first.accept(Samples.header))
        assertEquals(CaptureStateAt.INITIAL.copy(dropouts = started), first.state)
    }

    @Test
    fun otherRecordsAndOtherEventsChangeNothing() {
        val tracker = CaptureStateTracker()
        tracker.accept(heartRate)
        val before = tracker.state
        assertFalse(tracker.accept(heartRate))
        assertFalse(tracker.accept(event(RawEvents.STREAM_STARTED)))
        assertEquals(before, tracker.state)
    }

    @Test
    fun aWaveformFramePassedOverUndecodedStillCountsTowardsDropouts() {
        val tracker = CaptureStateTracker()
        assertTrue(tracker.frame(RawStreams.ECG, monoNs = 0))
        assertFalse(tracker.frame(RawStreams.ECG, monoNs = 1))
        tracker.accept(event(RawEvents.STREAM_ERROR).copy(stream = RawStreams.ECG, monoNs = 2))
        assertEquals(1, tracker.state.dropoutCount)
    }

    @Test
    fun aReaderStartingPartWayGoesOnFromTheStateItIsGiven() {
        val tracker = CaptureStateTracker()
        val partWay = DropoutState(count = 3, delivered = setOf(RawStreams.HR, RawStreams.ACC), out = setOf(RawStreams.HR))
        tracker.startFrom(CaptureStateAt(RawEvents.CONNECTED, batteryPercentage = 50, dropouts = partWay, dropoutsBefore = 2, bluetoothOff = true))
        // The dropout going on ends, and the next is a fourth.
        tracker.accept(heartRate.copy(monoNs = 2))
        assertEquals(5, tracker.state.dropoutCount)
        tracker.accept(event(RawEvents.DISCONNECTED, monoNs = 3))
        // Heart rate went out after its frame read here; motion's last frame was before where reading
        // started, so its dropout is placed from the disconnection, with no sensor time.
        val open = mapOf(
            RawStreams.HR to StreamDropout(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 2),
            RawStreams.ACC to StreamDropout(RawStreams.ACC, RawEvents.DISCONNECTED, fromMonoNs = 3),
        )
        assertEquals(
            CaptureStateAt(
                RawEvents.DISCONNECTED,
                batteryPercentage = 50,
                dropouts = partWay.copy(count = 4, out = partWay.delivered, open = open),
                dropoutsBefore = 2,
                bluetoothOff = true,
            ),
            tracker.state,
        )
    }
}
