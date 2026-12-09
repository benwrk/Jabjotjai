package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RecordType
import com.benwrk.jabjotjai.raw.frameStampsOf

/**
 * Maps one segment's raw file as its lines are read in order from its first: where in the file each
 * second starts, how the connection, battery and dropout count change, by the rules
 * [CaptureStateTracker] keeps, where its dropouts are ([timeline]), and when the segment's last line
 * was received ([endNs]). The capture service's reader maps the running segment with one, and
 * [readEarlierTrends] and [readRecordingTrends] map every other, so rewinding into any segment finds
 * the same places and the same state, and the timeline marks the same dropouts.
 *
 * Where the dropouts are is what [com.benwrk.jabjotjai.recordings.DropoutTracker] counts, so the
 * timeline draws the dropouts the count counts and the time they lost (decisions `0064` and `0078`):
 * each that has ended where the tracker places it, and the one going on, or a wait for a stream's
 * first frame long enough to be one, as far as the timeline is drawn. An `end` record ends the one
 * going on there.
 *
 * A line's time is its record's ([timeMonoNs]) if it was decoded, and otherwise the `mono_ns` its
 * text holds ([RawReader.Line.monoNs]). The two agree on every line [com.benwrk.jabjotjai.raw.RawCodec]
 * writes (`RecordTypeTest`), so a reader that passes over waveform frames undecoded maps a file as
 * one that decodes every line does. A dropout's line has no `mono_ns` and is placed at the dropout's
 * end, so it is a place to start reading from like any other, and a reader starting there reads it
 * again rather than missing it.
 *
 * @param shiftNs added to every time, placing an earlier segment on the clock it is read on (see
 *   [clockShiftNs])
 * @param stepNs how far apart places are kept (see [CaptureTimeline])
 */
class SegmentIndex(private val shiftNs: Long = 0L, stepNs: Long = CaptureTimeline.STEP_NS) {

    /** The map, which a past reader may look things up in while lines are still being added. */
    val timeline = CaptureTimeline(stepNs)

    private val captureState = CaptureStateTracker(onDropoutEnded = { fromNs, toNs -> timeline.addDropout(fromNs + shiftNs, toNs + shiftNs) })

    /** The state as of the last line noted: at the segment's end, its own dropouts among it. */
    val state: CaptureStateAt get() = captureState.state

    /** The latest time of any line so far, moved by the shift; null until a line with a time. */
    var endNs: Long? = null
        private set

    /**
     * Notes [line], [decoded] being what it decodes to, or null for a line passed over undecoded. A
     * waveform frame passed over still counts towards the dropouts, as the stream it is of has
     * delivered, and by the hole before it, if it follows one, told from its text's first and last
     * sensor timestamps (see [com.benwrk.jabjotjai.recordings.DropoutTracker]). So does a waveform
     * frame that does not decode, as storage could leave one damaged, by what its text tells: a reader
     * that passes frames over undecoded cannot tell it from one that decodes, so every reader takes it
     * alike ([MonitorModel.accept] too).
     */
    fun accept(line: RawReader.Line, decoded: RawLine?) {
        val record = (decoded as? RawLine.Record)?.record
        val receivedNs = record?.timeMonoNs() ?: line.monoNs ?: return
        val time = receivedNs + shiftNs
        timeline.addLine(line.offset, time)
        if (endNs.let { it == null || time > it }) endNs = time
        val changed = when {
            record != null -> captureState.accept(record)
            decoded == null -> streamOf(line.type)?.let { captureState.frame(it, receivedNs, frameStampsOf(line.text)) } ?: false
            decoded is RawLine.Malformed -> waveformOf(line.type)?.let { captureState.frame(it, receivedNs, frameStampsOf(line.text)) } ?: false
            else -> false
        }
        if (changed) timeline.addState(time, captureState.state.shiftedBy(shiftNs))
        if (record is EndRecord) {
            captureState.dropoutSinceNs?.let { timeline.addDropout(it + shiftNs, time) }
            timeline.noteGoingOn(dropoutSinceNs = null, waitingSinceNs = null)
        } else {
            timeline.noteGoingOn(captureState.dropoutSinceNs?.plus(shiftNs), captureState.state.dropouts.waitingSinceNs?.plus(shiftNs))
        }
    }

    /**
     * This state with the segment's start moved by [ns], as a reader starting from it reads the
     * segment's lines moved onto the clock it plays them on ([shiftedBy]), and waits for a first frame
     * from there; and with the run of holes counted last placed on that clock too.
     */
    private fun CaptureStateAt.shiftedBy(ns: Long): CaptureStateAt {
        if (ns == 0L) return this
        val holes = dropouts.holes?.let { it.copy(offsetNs = it.offsetNs + ns, foundNs = it.foundNs + ns) }
        return copy(dropouts = dropouts.copy(startNs = dropouts.startNs?.plus(ns), holes = holes))
    }

    private fun streamOf(type: RecordType?): String? = if (type == RecordType.HR) RawStreams.HR else waveformOf(type)
}

/** The waveform stream a line of [type] is a frame of, or null for any other. */
internal fun waveformOf(type: RecordType?): String? = when (type) {
    RecordType.ECG -> RawStreams.ECG
    RecordType.ACC -> RawStreams.ACC
    else -> null
}
