package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.missingAt
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.recordings.MISSING_AFTER_NS

/**
 * Notices a running recording that records nothing of the heart, or not all it should: as when the strap
 * was never put on or has slipped off in the night, one that receives nothing from its sensor (decisions
 * `0052` and `0071`); one whose sensor reports no skin contact, which an H10 off the skin does while it
 * goes on sending (decision `0072`); and one of whose streams, ECG, motion or heart rate, some have sent
 * nothing while the others go on (decision `0078`). Said once one has gone on for [SAY_AFTER_NS], and
 * taken back once none has. Decided apart from Android so it can be tested; the capture service looks
 * every second or so, and never stops the recording for it.
 */
internal class NothingReceived {

    sealed interface Step {
        /**
         * Say that nothing has been recorded since [sinceMonoNs], the sensor being [connected] or not,
         * and the device's Bluetooth [bluetoothOff] or not, which is then what to mend.
         */
        data class SayNothingReceived(val sinceMonoNs: Long, val connected: Boolean, val bluetoothOff: Boolean = false) : Step

        /** Say that the sensor has reported no skin contact since [sinceMonoNs], so what it sends is not the heart's. */
        data class SayNoContact(val sinceMonoNs: Long) : Step

        /** Say that [streams] have sent nothing since [sinceMonoNs], while the others go on. */
        data class SayStreamsMissing(val streams: Set<String>, val sinceMonoNs: Long) : Step

        /**
         * What was said may no longer hold: every stream has been received again, with skin contact, or
         * the file can no longer be read to tell.
         */
        data object TakeBack : Step
    }

    private var said = false

    /**
     * What to do at [nowMonoNs], or null for nothing, going by the running segment's raw file as [live] has
     * read it. Of the causes that have lasted [SAY_AFTER_NS], the one that began first is said: a stretch
     * without contact begins no later than the last frame, so where it and nothing received have both
     * lasted that long it is no contact, and so it is where they began together. What was said is kept
     * until none holds, as it still holds, with the same thing to do, when another follows it, such as
     * nothing received after a stretch without contact.
     */
    fun look(live: LiveReading, nowMonoNs: Long): Step? {
        // A file that cannot be read says neither that nothing was received nor how the sensor sat.
        val readable = live.readError == null
        val snapshot = live.snapshot
        val noContactSince = snapshot.noContactSinceMonoNs?.takeIf { readable && nowMonoNs - it >= SAY_AFTER_NS }
        val missing = snapshot.missingAt(nowMonoNs)?.takeIf { readable }
        // In the order to say them where they began at the same moment.
        val causes = listOfNotNull(
            noContactSince?.let { it to Step.SayNoContact(it) },
            missing?.let { streams ->
                streams.sinceMonoNs to if (streams.all) {
                    Step.SayNothingReceived(streams.sinceMonoNs, connected = snapshot.connection == RawEvents.CONNECTED, bluetoothOff = snapshot.bluetoothOff)
                } else {
                    Step.SayStreamsMissing(streams.streams, streams.sinceMonoNs)
                }
            },
        )
        val step = if (said) Step.TakeBack.takeIf { causes.isEmpty() } else causes.minByOrNull { it.first }?.second
        said = causes.isNotEmpty()
        return step
    }

    companion object {
        /**
         * A minute (decision `0071`), for no skin contact (decision `0072`) and each stream (decision `0078`)
         * too, as for every other count of a stream missing. In the recordings kept when it was set, all but
         * two of 13 heart-rate dropouts ended sooner, so a dropout the sensor comes back from is seldom said.
         */
        const val SAY_AFTER_NS = MISSING_AFTER_NS
    }
}
