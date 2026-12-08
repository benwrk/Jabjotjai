package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * When a recording that receives nothing, or whose sensor reports no skin contact, is said aloud
 * (decisions `0052`, `0071` and `0072`).
 */
class NothingReceivedTest {

    private val minute = 60_000_000_000L
    private val startNs = 100 * minute

    // Written out rather than read from NothingReceived.SAY_AFTER_NS, so that a change to it fails here. It
    // was 5 minutes, and these tests with it, until the owner chose a minute on 2026-12-08 (decision `0071`).
    private val sayAfterNs = minute

    private val watch = NothingReceived()

    /**
     * The segment started at [startNs], as read with its last frame at [lastFrameNs], or none, and its
     * sensor reporting no skin contact since [noContactSinceNs], or reporting it.
     */
    private fun live(lastFrameNs: Long?, connection: String? = RawEvents.CONNECTING, readError: String? = null, noContactSinceNs: Long? = null) =
        LiveReading(
            MonitorSnapshot.EMPTY.copy(
                header = Samples.header.copy(start = Stamp(wallMs = 0, monoNs = startNs)),
                lastFrameMonoNs = lastFrameNs,
                connection = connection,
                noContactSinceMonoNs = noContactSinceNs,
            ),
            readError,
        )

    /**
     * The H10 unclipped from its strap on the test phone on 2026-12-08 went on sending ECG, motion and heart
     * rate, with no skin contact in each heart-rate record, so the notice that nothing is received never
     * came (decision `0072`).
     */
    @Test
    fun aMinuteWithoutSkinContactIsSaidOnceThoughFramesKeepArriving() {
        val offNs = startNs + 60 * minute
        fun at(nowNs: Long) = watch.look(live(lastFrameNs = nowNs, RawEvents.CONNECTED, noContactSinceNs = offNs), nowNs)
        assertNull(at(offNs + sayAfterNs - 1))
        assertEquals(NothingReceived.Step.SayNoContact(sinceMonoNs = offNs), at(offNs + sayAfterNs))
        assertNull(at(offNs + sayAfterNs + 1))
        assertNull(at(offNs + 500 * minute))
    }

    @Test
    fun itIsTakenBackOnceContactReturns() {
        val offNs = startNs + 60 * minute
        watch.look(live(lastFrameNs = offNs + sayAfterNs, noContactSinceNs = offNs), offNs + sayAfterNs)
        val backNs = offNs + 3 * minute
        assertEquals(NothingReceived.Step.TakeBack, watch.look(live(lastFrameNs = backNs), backNs))
    }

    /** Both have lasted a minute: no contact began first, since contact was reported in a frame. */
    @Test
    fun withoutContactAndThenNothingReceivedItIsNoContactThatIsSaid() {
        val offNs = startNs + 60 * minute
        val lastFrameNs = offNs + 10_000_000_000L
        assertEquals(
            NothingReceived.Step.SayNoContact(sinceMonoNs = offNs),
            watch.look(live(lastFrameNs, RawEvents.DISCONNECTED, noContactSinceNs = offNs), lastFrameNs + sayAfterNs),
        )
    }

    /**
     * The strap off and then the connection lost: no skin contact still holds, with the same thing to do,
     * so it is kept, until contact is reported again.
     */
    @Test
    fun noContactSaidIsKeptThroughADropoutThatFollowsIt() {
        val offNs = startNs + 60 * minute
        watch.look(live(lastFrameNs = offNs + sayAfterNs, RawEvents.CONNECTED, noContactSinceNs = offNs), offNs + sayAfterNs)
        val lostNs = offNs + 2 * minute
        assertNull(watch.look(live(lostNs, RawEvents.DISCONNECTED, noContactSinceNs = offNs), lostNs + 10 * minute))
        val backNs = lostNs + 20 * minute
        assertEquals(NothingReceived.Step.TakeBack, watch.look(live(backNs, RawEvents.CONNECTED), backNs))
    }

    /**
     * Nothing received, and then frames again without contact: what was said no longer holds, and no
     * contact is said once it has lasted a minute.
     */
    @Test
    fun nothingReceivedAndThenFramesWithoutContactIsTakenBackAndSaidAsNoContactAMinuteLater() {
        val lastFrameNs = startNs + 60 * minute
        watch.look(live(lastFrameNs, RawEvents.DISCONNECTED), lastFrameNs + sayAfterNs)
        val backNs = lastFrameNs + 5 * minute
        assertEquals(NothingReceived.Step.TakeBack, watch.look(live(backNs, RawEvents.CONNECTED, noContactSinceNs = backNs), backNs))
        val laterNs = backNs + sayAfterNs
        val later = live(laterNs, RawEvents.CONNECTED, noContactSinceNs = backNs)
        assertEquals(NothingReceived.Step.SayNoContact(sinceMonoNs = backNs), watch.look(later, laterNs))
    }

    @Test
    fun aFileThatCannotBeReadSaysNothingOfContact() {
        val offNs = startNs + 60 * minute
        val nowNs = offNs + 10 * minute
        assertNull(watch.look(live(nowNs, readError = "the file got shorter", noContactSinceNs = offNs), nowNs))
    }

    @Test
    fun aRecordingWhoseSensorNeverSentAnythingIsSaidOnceAfterAMinute() {
        assertNull(watch.look(live(null), startNs + sayAfterNs - 1))
        assertEquals(NothingReceived.Step.SayNothingReceived(sinceMonoNs = startNs, connected = false), watch.look(live(null), startNs + sayAfterNs))
        // Said once, however long it goes on.
        assertNull(watch.look(live(null), startNs + sayAfterNs + 1))
        assertNull(watch.look(live(null), startNs + 500 * minute))
    }

    @Test
    fun aRecordingThatHadBeenReceivingIsSaidAMinuteAfterItsLastFrame() {
        val lastFrameNs = startNs + 60 * minute
        assertNull(watch.look(live(lastFrameNs, RawEvents.DISCONNECTED), lastFrameNs + sayAfterNs - 1))
        assertEquals(
            NothingReceived.Step.SayNothingReceived(sinceMonoNs = lastFrameNs, connected = false),
            watch.look(live(lastFrameNs, RawEvents.DISCONNECTED), lastFrameNs + sayAfterNs),
        )
    }

    @Test
    fun oneThatIsConnectedAndSendsNothingIsSaidToo() {
        assertEquals(
            NothingReceived.Step.SayNothingReceived(sinceMonoNs = startNs, connected = true),
            watch.look(live(null, RawEvents.CONNECTED), startNs + sayAfterNs),
        )
    }

    @Test
    fun withTheDevicesBluetoothOffItSaysThatInPlaceOfTheSensor() {
        val off = live(null).let { it.copy(snapshot = it.snapshot.copy(bluetoothOff = true)) }
        val said = NothingReceived.Step.SayNothingReceived(sinceMonoNs = startNs, connected = false, bluetoothOff = true)
        assertEquals(said, watch.look(off, startNs + sayAfterNs))
    }

    @Test
    fun aFrameTakesItBackAndAnotherMinuteSaysItAgain() {
        watch.look(live(null), startNs + sayAfterNs)
        val frameNs = startNs + 7 * minute
        assertEquals(NothingReceived.Step.TakeBack, watch.look(live(frameNs, RawEvents.CONNECTED), frameNs + 1))
        assertNull(watch.look(live(frameNs, RawEvents.CONNECTED), frameNs + sayAfterNs - 1))
        assertEquals(
            NothingReceived.Step.SayNothingReceived(sinceMonoNs = frameNs, connected = false),
            watch.look(live(frameNs, RawEvents.DISCONNECTED), frameNs + sayAfterNs),
        )
    }

    @Test
    fun aFileThatCannotBeReadOrHasNotBeenYetSaysNothing() {
        assertNull(watch.look(live(null, readError = "the file got shorter"), startNs + 60 * minute))
        assertNull(watch.look(LiveReading.EMPTY, startNs + 60 * minute))
    }

    @Test
    fun whatWasSaidIsTakenBackOnceTheFileCannotBeReadToTell() {
        watch.look(live(null), startNs + sayAfterNs)
        val unread = live(null, readError = "the file got shorter")
        assertEquals(NothingReceived.Step.TakeBack, watch.look(unread, startNs + sayAfterNs + minute))
        assertNull(watch.look(unread, startNs + 60 * minute))
    }

    // A waveform frame is read up to 10 s after it was written (`RunningSegmentReader`), so a later line
    // can date the last frame a little later than it was said.
    @Test
    fun aLastFrameDatedALittleLaterIsNotSaidAgain() {
        val lastFrameNs = startNs + 60 * minute
        watch.look(live(lastFrameNs), lastFrameNs + sayAfterNs)
        assertNull(watch.look(live(lastFrameNs + minute / 10), lastFrameNs + sayAfterNs + minute))
    }
}
