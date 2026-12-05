package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.GapRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RecordType

/**
 * Maps one segment's raw file as its lines are read in order from its first: where in the file each
 * second starts, how the connection, battery and gap count change, by the rules
 * [CaptureStateTracker] keeps, where its dropouts are ([timeline]), and when the segment's last line
 * was received ([endNs]). The capture service's reader maps the running segment with one, and
 * [readEarlierTrends] and [readRecordingTrends] map every other, so rewinding into any segment finds
 * the same places and the same state, and the timeline marks the same dropouts.
 *
 * A dropout is a gap record, from its stream's last frame to its first after. Until that record is
 * written, when the stream resumes, a dropout under way is read as the writer opens one
 * ([com.benwrk.jabjotjai.capture.SegmentCapture]): a disconnection loses every stream that has
 * delivered a frame, and a stream error loses its own stream, each from its last frame. An `end`
 * record's open gaps run to the end.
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

    /** The receive time of each stream's last frame, moved by the shift, as a dropout starts from it. */
    private val lastFrameNs = LinkedHashMap<String, Long>()

    /** Notes [line], [decoded] being what it decodes to, or null for a line passed over undecoded. */
    fun accept(line: RawReader.Line, decoded: RawLine?) {
        val record = (decoded as? RawLine.Record)?.record
        val time = (record?.timeMonoNs() ?: line.monoNs ?: return) + shiftNs
        timeline.addLine(line.offset, time)
        if (endNs.let { it == null || time > it }) endNs = time
        if (record != null && captureState.accept(record)) timeline.addState(time, captureState.state)
        noteDropouts(line.type, record, time)
    }

    /**
     * Notes what [record], of a line of [type] at [time], says of the segment's dropouts. A waveform
     * frame may be passed over undecoded, so a frame's stream is told from its line's type.
     */
    private fun noteDropouts(type: RecordType?, record: RawRecord?, time: Long) {
        when (record) {
            is GapRecord -> {
                timeline.addDropout(record.fromMonoNs + shiftNs, (record.toMonoNs ?: record.fromMonoNs) + shiftNs)
                timeline.closeDropout(record.stream)
            }

            is EndRecord -> {
                for (gap in record.openGaps) timeline.addDropout(gap.fromMonoNs + shiftNs, record.monoNs + shiftNs)
                timeline.closeAllDropouts()
            }

            is EventRecord -> when (record.event) {
                RawEvents.DISCONNECTED -> for ((stream, fromNs) in lastFrameNs) timeline.openDropout(stream, fromNs)
                RawEvents.STREAM_ERROR -> record.stream?.let { stream -> lastFrameNs[stream]?.let { timeline.openDropout(stream, it) } }
            }

            is HeaderRecord -> {
                lastFrameNs.clear()
                timeline.closeAllDropouts()
            }

            else -> {
                val stream = when (type) {
                    RecordType.ECG -> RawStreams.ECG
                    RecordType.ACC -> RawStreams.ACC
                    RecordType.HR -> RawStreams.HR
                    else -> return
                }
                lastFrameNs[stream] = time
                // The writer records a stream's gap just before the frame that ends it, which has
                // closed it already. Were that record missing, the dropout still ends here.
                timeline.endDropout(stream, time)
            }
        }
    }
}
