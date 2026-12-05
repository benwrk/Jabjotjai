package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When a recording that receives nothing is said aloud (decision `0052`). */
class NothingReceivedTest {

    private val minute = 60_000_000_000L
    private val startNs = 100 * minute

    private val watch = NothingReceived()

    /** The segment started at [startNs], as read with its last frame at [lastFrameNs], or none. */
    private fun live(lastFrameNs: Long?, connection: String? = RawEvents.CONNECTING, readError: String? = null) = LiveReading(
        MonitorSnapshot.EMPTY.copy(
            header = Samples.header.copy(start = Stamp(wallMs = 0, monoNs = startNs)),
            lastFrameMonoNs = lastFrameNs,
            connection = connection,
        ),
        readError,
    )

    @Test
    fun aRecordingWhoseSensorNeverSentAnythingIsSaidOnceAfterFiveMinutes() {
        assertNull(watch.look(live(null), startNs + 5 * minute - 1))
        assertEquals(NothingReceived.Step.Say(sinceMonoNs = startNs, connected = false), watch.look(live(null), startNs + 5 * minute))
        // Said once, however long it goes on.
        assertNull(watch.look(live(null), startNs + 5 * minute + 1))
        assertNull(watch.look(live(null), startNs + 500 * minute))
    }

    @Test
    fun aRecordingThatHadBeenReceivingIsSaidFiveMinutesAfterItsLastFrame() {
        val lastFrameNs = startNs + 60 * minute
        assertNull(watch.look(live(lastFrameNs, RawEvents.DISCONNECTED), lastFrameNs + 5 * minute - 1))
        assertEquals(
            NothingReceived.Step.Say(sinceMonoNs = lastFrameNs, connected = false),
            watch.look(live(lastFrameNs, RawEvents.DISCONNECTED), lastFrameNs + 5 * minute),
        )
    }

    @Test
    fun oneThatIsConnectedAndSendsNothingIsSaidToo() {
        assertEquals(
            NothingReceived.Step.Say(sinceMonoNs = startNs, connected = true),
            watch.look(live(null, RawEvents.CONNECTED), startNs + 5 * minute),
        )
    }

    @Test
    fun withTheDevicesBluetoothOffItSaysThatInPlaceOfTheSensor() {
        val off = live(null).let { it.copy(snapshot = it.snapshot.copy(bluetoothOff = true)) }
        assertEquals(NothingReceived.Step.Say(sinceMonoNs = startNs, connected = false, bluetoothOff = true), watch.look(off, startNs + 5 * minute))
    }

    @Test
    fun aFrameTakesItBackAndAnotherFiveMinutesSayItAgain() {
        watch.look(live(null), startNs + 5 * minute)
        val frameNs = startNs + 7 * minute
        assertEquals(NothingReceived.Step.TakeBack, watch.look(live(frameNs, RawEvents.CONNECTED), frameNs + 1))
        assertNull(watch.look(live(frameNs, RawEvents.CONNECTED), frameNs + 5 * minute - 1))
        assertEquals(
            NothingReceived.Step.Say(sinceMonoNs = frameNs, connected = false),
            watch.look(live(frameNs, RawEvents.DISCONNECTED), frameNs + 5 * minute),
        )
    }

    @Test
    fun aFileThatCannotBeReadOrHasNotBeenYetSaysNothing() {
        assertNull(watch.look(live(null, readError = "the file got shorter"), startNs + 60 * minute))
        assertNull(watch.look(LiveReading.EMPTY, startNs + 60 * minute))
    }

    @Test
    fun whatWasSaidIsTakenBackOnceTheFileCannotBeReadToTell() {
        watch.look(live(null), startNs + 5 * minute)
        val unread = live(null, readError = "the file got shorter")
        assertEquals(NothingReceived.Step.TakeBack, watch.look(unread, startNs + 6 * minute))
        assertNull(watch.look(unread, startNs + 60 * minute))
    }

    // A waveform frame is read up to 10 s after it was written (`RunningSegmentReader`), so a later line
    // can date the last frame a little later than it was said.
    @Test
    fun aLastFrameDatedALittleLaterIsNotSaidAgain() {
        val lastFrameNs = startNs + 60 * minute
        watch.look(live(lastFrameNs), lastFrameNs + 5 * minute)
        assertNull(watch.look(live(lastFrameNs + minute / 10), lastFrameNs + 6 * minute))
    }
}
