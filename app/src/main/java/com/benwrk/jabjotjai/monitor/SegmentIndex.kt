package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader

/**
 * Maps one segment's raw file as its lines are read in order from its first: where in the file each
 * second starts, how the connection, battery and gap count change, by the rules
 * [CaptureStateTracker] keeps ([timeline]), and when the segment's last line was received
 * ([endNs]). The capture service's reader maps the running segment with one, and [readEarlierTrends]
 * and [readRecordingTrends] map every other, so rewinding into any segment finds the same places
 * and the same state.
 *
 * A line's time is its record's ([timeMonoNs]) if it was decoded, and otherwise the `mono_ns` its
 * text holds ([RawReader.Line.monoNs]). The two agree on every line [com.benwrk.jabjotjai.raw.RawCodec]
 * writes (`RecordTypeTest`), so a reader that passes over waveform frames undecoded maps a file as
 * one that decodes every line does. A gap's line has no `mono_ns` and is placed at the gap's end, so
 * it is a place to start reading from like any other, and a reader starting there reads it again
 * rather than missing it.
 *
 * @param shiftNs added to every time, placing an earlier segment on the clock it is read on (see
 *   [clockShiftNs])
 * @param stepNs how far apart places are kept (see [CaptureTimeline])
 */
class SegmentIndex(private val shiftNs: Long = 0L, stepNs: Long = CaptureTimeline.STEP_NS) {

    /** The map, which a past reader may look things up in while lines are still being added. */
    val timeline = CaptureTimeline(stepNs)

    private val captureState = CaptureStateTracker()

    /** The latest time of any line so far, moved by the shift; null until a line with a time. */
    var endNs: Long? = null
        private set

    /** Notes [line], [decoded] being what it decodes to, or null for a line passed over undecoded. */
    fun accept(line: RawReader.Line, decoded: RawLine?) {
        val record = (decoded as? RawLine.Record)?.record
        val time = (record?.timeMonoNs() ?: line.monoNs ?: return) + shiftNs
        timeline.addLine(line.offset, time)
        if (endNs.let { it == null || time > it }) endNs = time
        if (record != null && captureState.accept(record)) timeline.addState(time, captureState.state)
    }
}
