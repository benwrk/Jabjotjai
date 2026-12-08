package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RECORDED_STREAMS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * When a recording that receives nothing, whose sensor reports no skin contact, or some of whose streams
 * send nothing, is said aloud (decisions `0052`, `0071`, `0072` and `0078`).
 */
class NothingReceivedTest {

    private val minute = 60_000_000_000L
    private val startNs = 100 * minute

    // Written out rather than read from NothingReceived.SAY_AFTER_NS, so that a change to it fails here. It
    // was 5 minutes, and these tests with it, until decision `0071`.
    private val sayAfterNs = minute

    private val watch = NothingReceived()

    /**
     * The segment started at [startNs], as read with the last frame of every stream at [lastFrameNs], or
     * none, but for those [frames] gives otherwise, and its sensor reporting no skin contact since
     * [noContactSinceNs], or reporting it.
     */
    private fun live(
        lastFrameNs: Long?,
        connection: String? = RawEvents.CONNECTING,
        readError: String? = null,
        noContactSinceNs: Long? = null,
        frames: Map<String, Long> = emptyMap(),
    ): LiveReading {
        val every = lastFrameNs?.let { at -> RECORDED_STREAMS.associateWith { at } }.orEmpty() + frames
        return LiveReading(
            MonitorSnapshot.EMPTY.copy(
                header = Samples.header.copy(start = Stamp(wallMs = 0, monoNs = startNs)),
                lastFrameMonoNs = every.values.maxOrNull(),
                streamFramesMonoNs = every,
                connection = connection,
                noContactSinceMonoNs = noContactSinceNs,
            ),
            readError,
        )
    }

    /**
     * ECG gone while heart rate and motion come: said once it has gone a minute, naming it, where only
     * nothing at all received used to be said (decision `0078`), and taken back once it comes again.
     */
    @Test
    fun aMinuteWithoutOneStreamIsSaidNamingIt() {
        val ecgLastNs = startNs + 10 * minute
        fun at(nowNs: Long, ecgNs: Long = ecgLastNs) = watch.look(live(nowNs, RawEvents.CONNECTED, frames = mapOf(RawStreams.ECG to ecgNs)), nowNs)
        assertNull(at(ecgLastNs + sayAfterNs - 1))
        assertEquals(NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG), sinceMonoNs = ecgLastNs), at(ecgLastNs + sayAfterNs))
        assertNull(at(ecgLastNs + 5 * minute))
        val backNs = ecgLastNs + 6 * minute
        assertEquals(NothingReceived.Step.TakeBack, at(backNs, ecgNs = backNs))
    }

    /**
     * ECG gone and then heart rate too: said again, heard, naming both, as more is lost (decision `0095`).
     * The notice used to keep saying that heart rate was still recorded, and nothing was heard of it.
     */
    @Test
    fun aSecondStreamGoneIsHeardNamingBoth() {
        val ecgNs = startNs + 10 * minute
        val hrNs = ecgNs + 2 * minute
        fun at(nowNs: Long, hr: Long = nowNs) =
            watch.look(live(nowNs, RawEvents.CONNECTED, frames = mapOf(RawStreams.ECG to ecgNs, RawStreams.HR to hr)), nowNs)
        assertEquals(NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG), sinceMonoNs = ecgNs), at(ecgNs + sayAfterNs))
        assertNull(at(hrNs + sayAfterNs - 1, hr = hrNs))
        assertEquals(
            NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG, RawStreams.HR), sinceMonoNs = hrNs, heard = true),
            at(hrNs + sayAfterNs, hr = hrNs),
        )
        assertNull(at(hrNs + 5 * minute, hr = hrNs))
    }

    /**
     * Two missing and then one back: said again in the words of the one still missing, silently, as less is
     * lost (decision `0095`). Its time moves back to when that one was last received.
     */
    @Test
    fun aStreamBackIsSaidAgainSilentlyNamingTheOnesStillMissing() {
        val ecgNs = startNs + 10 * minute
        val hrNs = ecgNs + 2 * minute
        val missingBoth = mapOf(RawStreams.ECG to ecgNs, RawStreams.HR to hrNs)
        val bothNs = hrNs + sayAfterNs
        assertEquals(
            NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG, RawStreams.HR), sinceMonoNs = hrNs),
            watch.look(live(bothNs, RawEvents.CONNECTED, frames = missingBoth), bothNs),
        )
        val backNs = bothNs + 3 * minute
        assertEquals(
            NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG), sinceMonoNs = ecgNs, heard = false),
            watch.look(live(backNs, RawEvents.CONNECTED, frames = mapOf(RawStreams.ECG to ecgNs)), backNs),
        )
        assertNull(watch.look(live(backNs + minute, RawEvents.CONNECTED, frames = mapOf(RawStreams.ECG to ecgNs)), backNs + minute))
    }

    /**
     * Nothing received, and then ECG back while motion and heart rate stay missing: no longer that nothing is
     * recorded, but which streams are still missing, silently. Both its lines were false once ECG was back.
     */
    @Test
    fun nothingReceivedAndThenOneStreamBackIsSaidAgainSilentlyNamingTheOthers() {
        val lastNs = startNs + 10 * minute
        assertEquals(
            NothingReceived.Step.SayNothingReceived(sinceMonoNs = lastNs, connected = true),
            watch.look(live(lastNs, RawEvents.CONNECTED), lastNs + sayAfterNs),
        )
        val ecgBackNs = lastNs + 4 * minute
        assertEquals(
            NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ACC, RawStreams.HR), sinceMonoNs = lastNs, heard = false),
            watch.look(live(lastNs, RawEvents.CONNECTED, frames = mapOf(RawStreams.ECG to ecgBackNs)), ecgBackNs),
        )
    }

    /** One stream back and another gone between two looks: heard, since one is missing that was not named. */
    @Test
    fun oneStreamBackAndAnotherGoneIsHeard() {
        val ecgNs = startNs + 10 * minute
        val accNs = ecgNs + 30_000_000_000L
        val saidNs = ecgNs + sayAfterNs
        watch.look(live(saidNs, RawEvents.CONNECTED, frames = mapOf(RawStreams.ECG to ecgNs, RawStreams.ACC to saidNs)), saidNs)
        val laterNs = accNs + 2 * minute
        assertEquals(
            NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ACC), sinceMonoNs = accNs, heard = true),
            watch.look(live(laterNs, RawEvents.CONNECTED, frames = mapOf(RawStreams.ACC to accNs)), laterNs),
        )
    }

    /**
     * No skin contact said, and then contact back with ECG missing for a minute: a stream missing that was
     * not named, so heard. The notice kept saying there was no contact.
     */
    @Test
    fun aStreamMissingOnceContactIsBackIsHeard() {
        val offNs = startNs + 60 * minute
        val ecgNs = offNs + 30_000_000_000L
        val saidNs = offNs + sayAfterNs
        assertEquals(
            NothingReceived.Step.SayNoContact(sinceMonoNs = offNs),
            watch.look(live(saidNs, RawEvents.CONNECTED, noContactSinceNs = offNs, frames = mapOf(RawStreams.ECG to ecgNs)), saidNs),
        )
        val backNs = ecgNs + 2 * minute
        assertEquals(
            NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG), sinceMonoNs = ecgNs, heard = true),
            watch.look(live(backNs, RawEvents.CONNECTED, frames = mapOf(RawStreams.ECG to ecgNs)), backNs),
        )
    }

    /** A stream that has sent nothing since the segment started is missing from the start, the others coming. */
    @Test
    fun aStreamThatNeverCameIsSaidFromTheStart() {
        val nowNs = startNs + sayAfterNs
        val noEcg = live(nowNs, RawEvents.CONNECTED).let {
            it.copy(
                snapshot = it.snapshot.copy(
                    streamFramesMonoNs =
                    it.snapshot.streamFramesMonoNs - RawStreams.ECG,
                ),
            )
        }
        assertEquals(NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG), sinceMonoNs = startNs), watch.look(noEcg, nowNs))
    }

    /** Two missing: since the later of their last frames, when neither has come since. */
    @Test
    fun twoStreamsMissingAreSaidSinceTheLaterOfTheirLastFrames() {
        val nowNs = startNs + 30 * minute
        val ecgNs = nowNs - 3 * minute
        val accNs = nowNs - 2 * minute
        val step = watch.look(live(nowNs, RawEvents.CONNECTED, frames = mapOf(RawStreams.ECG to ecgNs, RawStreams.ACC to accNs)), nowNs)
        assertEquals(NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG, RawStreams.ACC), sinceMonoNs = accNs), step)
    }

    /** Of a stream missing and no skin contact, the one that began first is said, as of every two (decision `0072`). */
    @Test
    fun ofAStreamMissingAndNoContactTheOneThatBeganFirstIsSaid() {
        val nowNs = startNs + 30 * minute
        val earlier = nowNs - 3 * minute
        val later = nowNs - 2 * minute
        assertEquals(
            NothingReceived.Step.SayStreamsMissing(setOf(RawStreams.ECG), sinceMonoNs = earlier),
            NothingReceived().look(live(nowNs, noContactSinceNs = later, frames = mapOf(RawStreams.ECG to earlier)), nowNs),
        )
        assertEquals(
            NothingReceived.Step.SayNoContact(sinceMonoNs = earlier),
            NothingReceived().look(live(nowNs, noContactSinceNs = earlier, frames = mapOf(RawStreams.ECG to later)), nowNs),
        )
    }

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
