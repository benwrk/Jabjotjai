package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.DropoutRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import com.benwrk.jabjotjai.raw.SILENCE_NS
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.WriteTimes
import java.io.File
import java.io.IOException

/**
 * Turns what happens during one run into raw records, including the dropout bookkeeping: when the
 * connection drops or a stream fails, each stream that had been delivering gets an open dropout, and
 * the dropout record is written, with both ends, just before that stream's next frame. And a started
 * stream that delivers nothing for [SILENCE_NS] while connected is written as silent when that runs
 * out, and as heard again just before its next frame (decision `0028`).
 *
 * Not thread-safe: the owner calls it from one thread.
 */
class SegmentCapture(private val writer: RawWriter) {

    private data class LastFrame(val monoNs: Long, val tNs: Long?)

    private val lastFrames = LinkedHashMap<String, LastFrame>()
    private val openDropouts = LinkedHashMap<String, DropoutRecord>()

    /**
     * The streams being watched for silence, each started since the last disconnection and its own
     * last error, with the receive time of its last frame, or of its `stream_started` until it
     * delivers one.
     */
    private val heardSince = LinkedHashMap<String, Long>()

    private val silent = HashSet<String>()

    /**
     * The streams written as failing on this connection. One that delivers again, as one silent while
     * another delivered can (decision `0080`), is still running, and is watched again from that frame.
     */
    private val failed = HashSet<String>()

    /** The streams written as silent and not heard from since. */
    val silentStreams: Set<String> get() = silent

    var ended: Boolean = false
        private set

    fun start(header: HeaderRecord) = write(header)

    fun event(event: EventRecord) {
        write(event)
        if (event.event == RawEvents.STREAM_STARTED) {
            event.stream?.let { stream ->
                heardSince[stream] = event.monoNs
                silent -= stream
                failed -= stream
            }
        }
    }

    /** Records the disconnect and opens a dropout for every stream that has delivered a frame. */
    fun disconnected(event: EventRecord) {
        write(event)
        for (stream in lastFrames.keys) openDropout(stream, RawEvents.DISCONNECTED)
        // Its dropouts say what happened; each stream is watched again from its next start.
        heardSince.clear()
        silent.clear()
        failed.clear()
    }

    /** Records the error and opens a dropout for its stream, unless that stream is already in one. */
    fun streamError(event: EventRecord) {
        write(event)
        event.stream?.let { stream ->
            openDropout(stream, RawEvents.STREAM_ERROR)
            heardSince -= stream
            silent -= stream
            failed += stream
        }
    }

    fun frame(record: EcgRecord) =
        frame(RawStreams.ECG, record.wallMs, record.monoNs, record.tNs.firstOrNull(), record.tNs.lastOrNull(), record)

    fun frame(record: AccRecord) =
        frame(RawStreams.ACC, record.wallMs, record.monoNs, record.tNs.firstOrNull(), record.tNs.lastOrNull(), record)

    fun frame(record: HrRecord) = frame(RawStreams.HR, record.wallMs, record.monoNs, null, null, record)

    /** Writes the `end` record, listing the dropouts that never closed, and closes the file. */
    fun end(stamp: Stamp, reason: String) {
        write(EndRecord(wallMs = stamp.wallMs, monoNs = stamp.monoNs, reason = reason, openDropouts = openDropouts.values.toList()))
        ended = true
        writer.close()
    }

    fun syncIfDue() {
        if (!ended) writer.syncIfDue()
    }

    /** How long the file's writes and syncs took since this was last called (see [RawWriter.takeTimes]). */
    fun takeWriteTimes(): WriteTimes = writer.takeTimes()

    /**
     * Writes `stream_silent` for each watched stream that has delivered nothing for [SILENCE_NS] by
     * [now], once, as soon as that runs out (decision `0028`). The owner calls it every second or so.
     *
     * Delivered means arrived, as [arrivedNs] gives it for a stream, not written: frames that
     * arrived while a slow write or sync held the capture thread are still waiting to be written,
     * and a stream that kept delivering would otherwise read as silent, then heard again at a time
     * before that.
     */
    fun checkSilence(now: Stamp, arrivedNs: (String) -> Long?) {
        if (ended) return
        for ((stream, heardNs) in heardSince) {
            if (stream in silent) continue
            val sinceNs = maxOf(heardNs, arrivedNs(stream) ?: heardNs)
            if (now.monoNs - sinceNs < SILENCE_NS) continue
            write(EventRecord(wallMs = now.wallMs, monoNs = now.monoNs, event = RawEvents.STREAM_SILENT, stream = stream, sinceMonoNs = sinceNs))
            silent += stream
        }
    }

    private fun frame(stream: String, wallMs: Long, monoNs: Long, firstTNs: Long?, lastTNs: Long?, record: RawRecord) {
        // Forgotten only once written: if the write fails, `end` still lists the dropout as open, and
        // the stream is still silent, rather than the stretch going unrecorded.
        openDropouts[stream]?.let { dropout ->
            write(dropout.copy(toMonoNs = monoNs, toTNs = firstTNs))
            openDropouts.remove(stream)
        }
        if (stream in silent) {
            write(EventRecord(wallMs = wallMs, monoNs = monoNs, event = RawEvents.STREAM_HEARD, stream = stream))
            silent -= stream
        }
        write(record)
        lastFrames[stream] = LastFrame(monoNs, lastTNs)
        if (stream in heardSince || failed.remove(stream)) heardSince[stream] = monoNs
    }

    /** A stream that never delivered has nothing to resume, so it gets no dropout. */
    private fun openDropout(stream: String, reason: String) {
        if (stream in openDropouts) return
        val last = lastFrames[stream] ?: return
        openDropouts[stream] = DropoutRecord(stream = stream, reason = reason, fromMonoNs = last.monoNs, fromTNs = last.tNs)
    }

    private fun write(record: RawRecord) {
        check(!ended) { "the segment has ended; nothing more may be written" }
        writer.write(record)
    }

    companion object {
        /**
         * Starts a segment in [file], which [create] makes, with [header] as its first line. If that
         * line cannot be written whole, the file holds nothing of a recording and could only ever be
         * listed as one that cannot be read, so it is deleted again; one whose header did reach it is
         * a segment, and stays.
         *
         * @throws IOException if the file cannot be made or its header cannot be written
         */
        fun startIn(file: File, header: HeaderRecord, create: (File) -> RawWriter): SegmentCapture {
            val writer = create(file)
            try {
                return SegmentCapture(writer).also { it.start(header) }
            } catch (e: IOException) {
                try {
                    writer.close()
                } catch (closing: IOException) {
                    e.addSuppressed(closing)
                }
                if (RawReader(file).header() == null) file.delete()
                throw e
            }
        }

        /**
         * Whether [file] is a segment, as a start that failed can leave it: one holding its header. Not
         * one that was never made, or holds no complete first line, as when it could not be opened or
         * deleted again. One that cannot be read is taken for a segment, so that it is kept and offered
         * rather than passed over.
         */
        fun isSegment(file: File): Boolean = file.isFile &&
            try {
                RawReader(file).header() != null
            } catch (_: IOException) {
                true
            }
    }
}
