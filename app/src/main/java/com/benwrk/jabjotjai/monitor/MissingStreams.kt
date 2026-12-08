package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.recordings.MISSING_AFTER_NS
import com.benwrk.jabjotjai.recordings.RECORDED_STREAMS

/**
 * The [streams] that have delivered nothing for [MISSING_AFTER_NS], in the order [RECORDED_STREAMS]
 * lists them, and since when none of them has: the latest of their last frames, or the segment's start
 * for one that has delivered none in it, so that "none since" is true of each (decision `0078`).
 */
data class MissingStreams(val streams: Set<String>, val sinceMonoNs: Long) {
    /** Every stream is missing: nothing at all has been received since [sinceMonoNs]. */
    val all: Boolean get() = streams.containsAll(RECORDED_STREAMS)
}

/**
 * The streams missing at [nowMonoNs] from the running segment as read from its first line, by its
 * frames, whatever the connection: a stream that has fallen silent is missing as much as one lost. Null
 * while none is, and before the segment's header has been read. Told by frames, so it holds for the
 * live reading only: a reader that starts part-way through a segment has not seen every stream's last
 * frame.
 */
fun MonitorSnapshot.missingAt(nowMonoNs: Long): MissingStreams? {
    val startNs = header?.start?.monoNs ?: return null
    val since = RECORDED_STREAMS.associateWith { streamFramesMonoNs[it] ?: startNs }.filterValues { nowMonoNs - it >= MISSING_AFTER_NS }
    if (since.isEmpty()) return null
    return MissingStreams(since.keys, since.values.max())
}
