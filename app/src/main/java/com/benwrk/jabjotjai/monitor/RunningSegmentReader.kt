package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.timeMonoNs
import java.io.File

/**
 * The capture service's reader of the running segment: it follows [file] from its first line as it
 * grows (`AGENTS.md`, "Live is a reader tailing the raw file"), into a model that keeps no waveform,
 * and maps it with the [SegmentIndex] every other segment is mapped with. Plain Kotlin, so what the
 * service does with each line is what the tests check.
 *
 * @param onMalformed told the offset of each line that is not a record it can read, which it counts
 *   ([MonitorSnapshot.malformedLines]) and passes over
 */
class RunningSegmentReader(
    private val file: File,
    private val pollIntervalMs: Long = RawReader.DEFAULT_POLL_INTERVAL_MS,
    private val onMalformed: (Long) -> Unit = {},
) {

    private val model = MonitorModel(keepNs = 0)

    private val index = SegmentIndex()

    /** The map of the segment so far, which the past reader may look things up in while it grows. */
    val timeline: CaptureTimeline get() = index.timeline

    /** When the segment's last line read so far was received; null before the first. */
    val endNs: Long? get() = index.endNs

    /** What has been read so far. */
    fun snapshot(): MonitorSnapshot = model.snapshot()

    /**
     * Reads the segment until its `end` record, calling [onReading] with what has been read after
     * each record other than a waveform frame, since nothing that shows the readings draws frames.
     * That frames come is a reading, though ([MonitorSnapshot.lastFrameMonoNs]): so one is told of
     * too when it is the first, and when no reading has told of any for [FRAMES_TOLD_EVERY_NS], as
     * while heart rate has fallen silent.
     *
     * @throws com.benwrk.jabjotjai.raw.UnreadableRawFileException if the file does not start with a
     *   header this build can read
     * @throws java.io.IOException if the file cannot be read, or gets shorter
     */
    suspend fun read(onReading: (MonitorSnapshot) -> Unit) {
        var toldOfNs: Long? = null
        RawReader(file).follow(pollIntervalMs = pollIntervalMs).collect { line ->
            val decoded = line.decoded
            if (decoded is RawLine.Malformed) onMalformed(line.offset)
            model.accept(decoded)
            index.accept(line, decoded)
            val record = (decoded as? RawLine.Record)?.record ?: return@collect
            val waveform = record is EcgRecord || record is AccRecord
            if (waveform && toldOfNs.let { it != null && record.timeMonoNs() - it < FRAMES_TOLD_EVERY_NS }) return@collect
            val snapshot = model.snapshot()
            toldOfNs = snapshot.lastFrameMonoNs
            onReading(snapshot)
        }
    }

    companion object {
        /** Well under the minute without a frame that is said aloud (decisions `0052` and `0071`). */
        const val FRAMES_TOLD_EVERY_NS = 10_000_000_000L
    }
}
