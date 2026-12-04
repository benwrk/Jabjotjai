package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.raw.RawEvents

/**
 * Notices a running recording that receives nothing from its sensor, as when the strap was never put on
 * or has slipped off in the night (decision `0052`): said once nothing has come for [SAY_AFTER_NS], and
 * taken back once something does. Decided apart from Android so it can be tested; the capture service
 * looks every second or so, and never stops the recording for it.
 */
internal class NothingReceived {

    sealed interface Step {
        /** Say that nothing has been recorded since [sinceMonoNs], the sensor being [connected] or not. */
        data class Say(val sinceMonoNs: Long, val connected: Boolean) : Step

        /** Something has been received again: what was said no longer holds. */
        data object TakeBack : Step
    }

    /** Since when nothing had been received as it was last said; null while it is not said. */
    private var saidSinceNs: Long? = null

    /** What to do at [nowMonoNs], or null for nothing, going by the running segment's raw file as [live] has read it. */
    fun look(live: LiveReading, nowMonoNs: Long): Step? {
        // A file that cannot be read does not say that nothing was received.
        if (live.readError != null) return null
        val since = nothingSinceNs(live.snapshot) ?: return null
        if (saidSinceNs != null) {
            if (since == saidSinceNs) return null
            saidSinceNs = null
            return Step.TakeBack
        }
        if (nowMonoNs - since < SAY_AFTER_NS) return null
        saidSinceNs = since
        return Step.Say(since, connected = live.snapshot.connection == RawEvents.CONNECTED)
    }

    /** When the last frame was received, or before any the segment started; null before its header is read. */
    private fun nothingSinceNs(snapshot: MonitorSnapshot): Long? = snapshot.lastFrameMonoNs ?: snapshot.header?.start?.monoNs

    companion object {
        /** The owner's choice: long enough to put the strap on after starting, short enough to lose little of a night. */
        const val SAY_AFTER_NS = 5 * 60_000_000_000L
    }
}
