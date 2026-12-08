package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.raw.RawEvents

/**
 * Notices a running recording that receives nothing from its sensor, as when the strap was never put on
 * or has slipped off in the night (decisions `0052` and `0071`): said once nothing has come for
 * [SAY_AFTER_NS], and taken back once something does. Decided apart from Android so it can be tested;
 * the capture service looks every second or so, and never stops the recording for it.
 */
internal class NothingReceived {

    sealed interface Step {
        /**
         * Say that nothing has been recorded since [sinceMonoNs], the sensor being [connected] or not,
         * and the device's Bluetooth [bluetoothOff] or not, which is then what to mend.
         */
        data class Say(val sinceMonoNs: Long, val connected: Boolean, val bluetoothOff: Boolean = false) : Step

        /** What was said may no longer hold: something has been received again, or the file can no longer be read to tell. */
        data object TakeBack : Step
    }

    private var said = false

    /** What to do at [nowMonoNs], or null for nothing, going by the running segment's raw file as [live] has read it. */
    fun look(live: LiveReading, nowMonoNs: Long): Step? {
        // A file that cannot be read does not say that nothing was received.
        val since = nothingSinceNs(live.snapshot)?.takeIf { live.readError == null && nowMonoNs - it >= SAY_AFTER_NS }
        val step = when {
            since != null && !said -> Step.Say(since, connected = live.snapshot.connection == RawEvents.CONNECTED, bluetoothOff = live.snapshot.bluetoothOff)
            since == null && said -> Step.TakeBack
            else -> null
        }
        said = since != null
        return step
    }

    /** When the last frame was received, or before any the segment started; null before its header is read. */
    private fun nothingSinceNs(snapshot: MonitorSnapshot): Long? = snapshot.lastFrameMonoNs ?: snapshot.header?.start?.monoNs

    companion object {
        /**
         * A minute, the owner's choice (decision `0071`). In the recordings kept until then, all but two of
         * 13 heart-rate dropouts ended sooner, so a dropout the sensor comes back from is seldom said.
         */
        const val SAY_AFTER_NS = 60_000_000_000L
    }
}
