package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.missingAt
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.recordings.MISSING_AFTER_NS
import com.benwrk.jabjotjai.recordings.RECORDED_STREAMS

/**
 * Notices a running recording that records nothing of the heart, or not all it should: as when the strap
 * was never put on or has slipped off in the night, one that receives nothing from its sensor (decisions
 * `0052` and `0071`); one whose sensor reports no skin contact, which an H10 off the skin does while it
 * goes on sending (decision `0072`); and one of whose streams, ECG, motion or heart rate, some have sent
 * nothing while the others go on (decision `0078`). Said once one has gone on for [SAY_AFTER_NS], said
 * again in other words whenever the streams missing change (decision `0095`), and taken back once none
 * has. Decided apart from Android so it can be tested; the capture service looks every second or so, and
 * never stops the recording for it.
 */
internal class NothingReceived {

    sealed interface Step {
        /**
         * Say something, [heard], or silently where it only says fewer streams [missing] than the notice
         * already shown (decision `0095`).
         */
        sealed interface Say : Step {
            val sinceMonoNs: Long
            val heard: Boolean

            /** The streams it says are missing: every one for nothing received, none for no skin contact. */
            val missing: Set<String>

            /** This, said [heard] or not. */
            fun heard(heard: Boolean): Say
        }

        /**
         * Say that nothing has been recorded since [sinceMonoNs], the sensor being [connected] or not,
         * and the device's Bluetooth [bluetoothOff] or not, which is then what to mend.
         */
        data class SayNothingReceived(
            override val sinceMonoNs: Long,
            val connected: Boolean,
            val bluetoothOff: Boolean = false,
            override val heard: Boolean = true,
        ) : Say {
            override val missing: Set<String> get() = RECORDED_STREAMS
            override fun heard(heard: Boolean) = copy(heard = heard)
        }

        /** Say that the sensor has reported no skin contact since [sinceMonoNs], so what it sends is not the heart's. */
        data class SayNoContact(override val sinceMonoNs: Long, override val heard: Boolean = true) : Say {
            override val missing: Set<String> get() = emptySet()
            override fun heard(heard: Boolean) = copy(heard = heard)
        }

        /** Say that [streams] have sent nothing since [sinceMonoNs], while the others go on. */
        data class SayStreamsMissing(val streams: Set<String>, override val sinceMonoNs: Long, override val heard: Boolean = true) : Say {
            override val missing: Set<String> get() = streams
            override fun heard(heard: Boolean) = copy(heard = heard)
        }

        /**
         * What was said may no longer hold: every stream has been received again, with skin contact, or
         * the file can no longer be read to tell.
         */
        data object TakeBack : Step
    }

    /** What was said last, while it holds; null while nothing is said. */
    private var said: Step.Say? = null

    /**
     * What to do at [nowMonoNs], or null for nothing, going by the running segment's raw file as [live] has
     * read it. Of the causes that have lasted [SAY_AFTER_NS], the one that began first is said: a stretch
     * without contact begins no later than the last frame, so where it and nothing received have both
     * lasted that long it is no contact, and so it is where they began together. What was said is kept
     * while the same is said of the streams, as it still holds, with the same thing to do, when another
     * follows it, such as nothing received after a stretch without contact.
     *
     * Once the streams missing change, a stream gone or one back, the notice is said again in their words
     * (decision `0095`): heard where a stream is missing that it did not name, as more is being lost, and
     * otherwise silently.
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
        val now: Step.Say? = causes.minByOrNull { it.first }?.second
        val before = said
        said = now
        return when {
            now == null -> Step.TakeBack.takeIf { before != null }
            before == null -> now
            now::class == before::class && now.missing == before.missing -> {
                // Still the same, though its time may read a little later, as a frame read late dates it.
                said = before
                null
            }
            else -> now.heard((now.missing - before.missing).isNotEmpty())
        }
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
