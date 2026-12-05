package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.GapRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RecordType
import com.benwrk.jabjotjai.raw.receivedAt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** How many dropouts there were, and the time they lost in all, on the device's monotonic clock. */
data class Dropouts(val count: Int, val lostNs: Long) {
    operator fun plus(other: Dropouts): Dropouts = Dropouts(count + other.count, lostNs + other.lostNs)

    companion object {
        val NONE = Dropouts(count = 0, lostNs = 0)
    }
}

/** What counting one segment's dropouts came to, with the length its file had when listed. */
sealed interface SegmentCount {
    val bytes: Long

    data class Counted(override val bytes: Long, val dropouts: Dropouts) : SegmentCount

    /** Its file could not be read to count them, and [message] says why. */
    data class Failed(override val bytes: Long, val message: String) : SegmentCount
}

/** What a recording is known to have lost to dropouts, as its segments are counted (decision `0065`). */
sealed interface RecordingDropouts {
    data class Counted(val dropouts: Dropouts) : RecordingDropouts

    /** A segment could not be read to count them, and [message] says why. */
    data class Failed(val message: String) : RecordingDropouts

    /** Not every segment has been counted yet. */
    data object Counting : RecordingDropouts

    companion object {
        /**
         * What [recording] lost to dropouts, from [counts], each segment's by its file: failed if any
         * segment failed, being counted while any has no count for the length it has now, and
         * otherwise counted, every segment's added up.
         */
        fun of(recording: Recording, counts: Map<File, SegmentCount>): RecordingDropouts {
            val found = recording.segments.map { segment -> counts[segment.file]?.takeIf { it.bytes == segment.bytes } }
            found.firstNotNullOfOrNull { it as? SegmentCount.Failed }?.let { return Failed(it.message) }
            if (null in found) return Counting
            return Counted(found.filterIsInstance<SegmentCount.Counted>().fold(Dropouts.NONE) { total, count -> total + count.dropouts })
        }
    }
}

/**
 * Where counting a segment's dropouts stands at one of its lines: how many have begun, which streams
 * have delivered a frame, and which are out in the dropout going on. It is all that a reader starting
 * part-way through the file needs to count on from there, and it changes only as a dropout begins or
 * ends and at each stream's first frame, so a map of the file can note it at each change.
 */
data class DropoutState(val count: Int = 0, val delivered: Set<String> = emptySet(), val out: Set<String> = emptySet())

/**
 * Counts a segment's dropouts as its lines are read in order (decision `0065`): the connection lost,
 * or a stream failed, while the app went on capturing. The one place they are worked out, for the
 * count the monitor, the notification and Main's card show, and for what a finished recording lost.
 *
 * It follows the gaps [com.benwrk.jabjotjai.capture.SegmentCapture] writes, from the events that open
 * them: a `disconnected` event puts out every stream that has delivered a frame in the segment, a
 * `stream_error` its own stream if that has, and the stream's `gap` record, written just before its
 * next frame, or that frame, brings it back. A dropout begins as the first stream goes out and ends as
 * the last comes back, so one disconnection is one dropout however many streams it took and in
 * whichever order the SDK reported them: in `raw-reference/2.1/20261130T160236Z-f075.jsonl` ECG and
 * motion failed 23 ms before the disconnection the first time and after it the second. A dropout is
 * counted as it begins, so the count moves at the disconnection rather than once the streams resume,
 * and one still going on is in it. A `gap` record for a stream not seen to go out, as where the event
 * that opened it cannot be read, is a dropout all the same, counted when that record is read.
 *
 * The time a dropout lost runs from the last frame before it of the first stream to go out to the
 * first frame after it of the last to come back, so streams out together are counted once, and one
 * still going on runs to whatever time [lostNs] is asked for. A stream that falls silent while
 * connected is not a gap (decision `0028`) until it is started again (decision `0057`), whose
 * `stream_error` opens a gap from its last frame, so that silence is part of the dropout it begins.
 * Neither a silence that ends by itself, nor the wait for a segment's first frame (see
 * [Recording.interruptedMs]), nor a stream that never delivered in the segment, is counted here.
 *
 * Not thread-safe: one reader feeds it.
 */
class DropoutTracker {

    /** Where counting stands; see [DropoutState]. */
    var state: DropoutState = DropoutState()
        private set

    /** The receive time of each stream's last frame. */
    private val lastFrameNs = HashMap<String, Long>()

    /**
     * When the dropout going on began, on the device's monotonic clock: the last frame before it of
     * the first stream to go out. Null while none is going on, and for one going on where reading
     * started, until a stream's `gap` record says when.
     */
    var outSinceNs: Long? = null
        private set

    /** The first frame after it of the streams back so far from the dropout going on. */
    private var backByNs: Long? = null

    /** The time lost in the dropouts that have ended, counted from where reading started. */
    var endedLostNs = 0L
        private set

    /**
     * For a reader starting part-way through the file: counting as it stood there. The time lost is
     * then counted only from there.
     */
    fun startFrom(state: DropoutState) {
        this.state = state
        lastFrameNs.clear()
        outSinceNs = null
        backByNs = null
        endedLostNs = 0L
    }

    /** Takes [record]'s effect; returns whether [state] changed. A header starts a segment, with no dropouts. */
    fun accept(record: RawRecord): Boolean = when (record) {
        is EcgRecord -> frame(RawStreams.ECG, record.monoNs)

        is AccRecord -> frame(RawStreams.ACC, record.monoNs)

        is HrRecord -> frame(RawStreams.HR, record.monoNs)

        is EventRecord -> when (record.event) {
            RawEvents.DISCONNECTED -> goOut(state.delivered, record.monoNs)
            RawEvents.STREAM_ERROR -> record.stream?.takeIf { it in state.delivered }?.let { goOut(setOf(it), record.monoNs) } ?: false
            else -> false
        }

        is GapRecord -> {
            val toNs = record.toMonoNs ?: record.fromMonoNs
            comeBack(record.stream, record.fromMonoNs, toNs) || unannounced(record.fromMonoNs, toNs)
        }

        is HeaderRecord -> (state != DropoutState()).also { startFrom(DropoutState()) }

        is EndRecord -> false
    }

    /**
     * A frame of [stream] received at [monoNs], for a reader that tells a waveform frame by its line's
     * text without decoding it. Returns whether [state] changed.
     */
    fun frame(stream: String, monoNs: Long): Boolean {
        val cameBack = comeBack(stream, fromNs = null, toNs = monoNs)
        lastFrameNs[stream] = monoNs
        if (stream in state.delivered) return cameBack
        state = state.copy(delivered = state.delivered + stream)
        return true
    }

    /** The time lost to dropouts by [untilNs], one going on counted up to then. */
    fun lostNs(untilNs: Long): Long {
        val going = outSinceNs?.let { since -> (maxOf(untilNs, backByNs ?: untilNs) - since).coerceAtLeast(0L) } ?: 0L
        return endedLostNs + going
    }

    private fun goOut(streams: Set<String>, atNs: Long): Boolean {
        val going = streams - state.out
        if (going.isEmpty()) return false
        // Each stream's last frame, unless reading started after it.
        val sinceNs = going.minOf { lastFrameNs[it] ?: atNs }
        if (state.out.isEmpty()) {
            state = state.copy(count = state.count + 1, out = going)
            outSinceNs = sinceNs
            backByNs = null
        } else {
            state = state.copy(out = state.out + going)
            outSinceNs = minOf(outSinceNs ?: sinceNs, sinceNs)
        }
        return true
    }

    /**
     * A gap record for a stream this did not see go out, as where the event that opened it could not
     * be read: a gap is a dropout's own record, so it is part of the dropout going on, or else one of
     * its own, begun and ended. Returns whether [state] changed.
     */
    private fun unannounced(fromNs: Long, toNs: Long): Boolean {
        val since = outSinceNs
        if (state.out.isNotEmpty()) {
            outSinceNs = minOf(since ?: fromNs, fromNs)
            backByNs = maxOf(backByNs ?: toNs, toNs)
            return false
        }
        state = state.copy(count = state.count + 1)
        endedLostNs += (toNs - fromNs).coerceAtLeast(0L)
        return true
    }

    private fun comeBack(stream: String, fromNs: Long?, toNs: Long): Boolean {
        if (stream !in state.out) return false
        state = state.copy(out = state.out - stream)
        // A gap record's own start is the stream's last frame before it, as the writer saw it.
        fromNs?.let { outSinceNs = minOf(outSinceNs ?: it, it) }
        val backNs = maxOf(backByNs ?: toNs, toNs)
        backByNs = backNs
        if (state.out.isEmpty()) {
            endedLostNs += (backNs - (outSinceNs ?: backNs)).coerceAtLeast(0L)
            outSinceNs = null
            backByNs = null
        }
        return true
    }
}

/**
 * What [file]'s segment lost to dropouts, read from its first line to its last: how many began in
 * it, and the time they lost, one still open at its end counted to its last line. Waveform frames are
 * told by their line's type and time without being decoded, as most of a file is made of them.
 *
 * @throws IOException if the file cannot be read, or its header is of a schema this build cannot read
 */
fun dropoutsIn(file: File): Dropouts {
    val tracker = DropoutTracker()
    var lastNs: Long? = null
    RawReader(file).lines().use { lines ->
        for (line in lines) {
            val timeNs = when (line.type) {
                RecordType.ECG -> line.monoNs?.also { tracker.frame(RawStreams.ECG, it) }
                RecordType.ACC -> line.monoNs?.also { tracker.frame(RawStreams.ACC, it) }
                else -> (line.decoded as? RawLine.Record)?.record?.let { record -> record.also(tracker::accept).latestNs() }
            }
            if (timeNs != null) lastNs = maxOf(timeNs, lastNs ?: timeNs)
        }
    }
    return Dropouts(tracker.state.count, lastNs?.let(tracker::lostNs) ?: 0L)
}

/** The latest time this record holds on the device's monotonic clock: a gap's end, a header's start, or when it was received. */
private fun RawRecord.latestNs(): Long? = when (this) {
    is GapRecord -> toMonoNs ?: fromMonoNs
    is HeaderRecord -> start.monoNs
    else -> receivedAt()?.monoNs
}

/**
 * What each segment lost to dropouts ([dropoutsIn]), read from its whole file once and then kept in
 * [directory], in the app's cache, so neither Main nor the capture service reads a night's file again
 * each time. A kept count is used only while the file has the length it had when it was counted: a
 * raw file is only ever added to (`AGENTS.md`), so the same length is the same content, and a segment
 * still being written is counted again. [VERSION] moves whenever the way dropouts are counted does, so
 * a count kept by older rules is worked out again. Android "will automatically delete files in this
 * directory as disk space is needed elsewhere on the device" (`Context.getCacheDir`, SDK 37 source,
 * read 2026-12-05), which costs only reading the files again: nothing here is raw data.
 */
class DropoutCounts(private val directory: File) {

    /**
     * What [file]'s segment lost to dropouts.
     *
     * @throws IOException if it has to be counted and its file cannot be read
     */
    fun of(file: File): Dropouts {
        val kept = File(directory, file.name.removeSuffix(RawFiles.SUFFIX) + KEPT_SUFFIX)
        val bytes = file.length()
        read(kept)?.takeIf { it.version == VERSION && it.bytes == bytes }?.let { return Dropouts(it.count, it.lostNs) }
        val counted = dropoutsIn(file)
        keep(kept, KeptDropouts(version = VERSION, bytes = bytes, count = counted.count, lostNs = counted.lostNs))
        return counted
    }

    private fun read(kept: File): KeptDropouts? = try {
        if (kept.isFile) json.decodeFromString(KeptDropouts.serializer(), kept.readText().trim()) else null
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        // A SerializationException, from a file cut short or of another shape: counted again.
        null
    }

    /** Written whole or not at all, so a reader never finds half of it; one that cannot be written is counted again next time. */
    private fun keep(kept: File, counts: KeptDropouts) {
        try {
            if (!directory.isDirectory && !directory.mkdirs()) return
            val written = File.createTempFile(kept.name, null, directory)
            try {
                written.writeText(json.encodeToString(KeptDropouts.serializer(), counts) + "\n")
                Files.move(written.toPath(), kept.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                // Gone once moved; left behind only if writing or moving failed.
                written.delete()
            }
        } catch (e: IOException) {
            // Only a cache: the count is still right, and is worked out again next time.
        }
    }

    /** One segment's count as kept: by which rules, of how many bytes of its file, and what it found. */
    @Serializable
    private data class KeptDropouts(
        val version: Int,
        val bytes: Long,
        val count: Int,
        @SerialName("lost_ns") val lostNs: Long,
    )

    companion object {
        /** The way dropouts are counted; moved whenever [DropoutTracker] counts differently. */
        const val VERSION = 1

        private const val KEPT_SUFFIX = ".dropouts.json"

        private val json = Json { encodeDefaults = true }
    }
}
