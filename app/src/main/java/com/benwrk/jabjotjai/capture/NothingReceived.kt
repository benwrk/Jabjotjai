package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.raw.RawEvents

/**
 * Notices a running recording that records nothing of the heart, as when the strap was never put on or
 * has slipped off in the night: one that receives nothing from its sensor (decisions `0052` and `0071`),
 * or whose sensor reports no skin contact, which an H10 off the skin does while it goes on sending
 * (decision `0072`). Said once either has gone on for [SAY_AFTER_NS], and taken back once neither has.
 * Decided apart from Android so it can be tested; the capture service looks every second or so, and
 * never stops the recording for it.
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

        /**
         * What was said may no longer hold: something has been received again, with skin contact, or the
         * file can no longer be read to tell.
         */
        data object TakeBack : Step
    }

    private var said = false

    /**
     * What to do at [nowMonoNs], or null for nothing, going by the running segment's raw file as [live] has
     * read it. Of the two, the one that began first is said: a stretch without contact begins no later
     * than the last frame, so where both have lasted [SAY_AFTER_NS] it is no contact. What was said is
     * kept until neither holds, as it still holds, with the same thing to do, when nothing is received
     * after a stretch without contact.
     */
    fun look(live: LiveReading, nowMonoNs: Long): Step? {
        // A file that cannot be read says neither that nothing was received nor how the sensor sat.
        fun lasting(sinceNs: Long?): Long? = sinceNs?.takeIf { live.readError == null && nowMonoNs - it >= SAY_AFTER_NS }
        val noContactSince = lasting(live.snapshot.noContactSinceMonoNs)
        val nothingSince = lasting(nothingSinceNs(live.snapshot))
        val step = when {
            said -> Step.TakeBack.takeIf { noContactSince == null && nothingSince == null }

            noContactSince != null -> Step.SayNoContact(noContactSince)

            nothingSince != null -> Step.SayNothingReceived(
                nothingSince,
                connected = live.snapshot.connection == RawEvents.CONNECTED,
                bluetoothOff = live.snapshot.bluetoothOff,
            )

            else -> null
        }
        said = noContactSince != null || nothingSince != null
        return step
    }

    /** When the last frame was received, or before any the segment started; null before its header is read. */
    private fun nothingSinceNs(snapshot: MonitorSnapshot): Long? = snapshot.lastFrameMonoNs ?: snapshot.header?.start?.monoNs

    companion object {
        /**
         * A minute, the owner's choice (decision `0071`), for no skin contact too (decision `0072`). In the
         * recordings kept until then, all but two of 13 heart-rate dropouts ended sooner, so a dropout the
         * sensor comes back from is seldom said.
         */
        const val SAY_AFTER_NS = 60_000_000_000L
    }
}
