package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.DropoutRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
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
import kotlin.coroutines.cancellation.CancellationException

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

/** What a recording is known to have lost to dropouts, as its segments are counted (decision `0064`). */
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

/** The streams a segment records, each waited for from the segment's start until its first frame. */
val RECORDED_STREAMS: Set<String> = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR)

/**
 * How long a stream goes without a frame before it is missing, wherever that is told (decision
 * `0078`): the heard notice and the screens that name it, and the count, where a wait this long for
 * a stream's first frame in a segment is a dropout from the segment's start. A minute, the delay
 * decision `0071` set for the notice. In the recordings kept, a normal start's first ECG came at a
 * median of 6.4 s, and in the slowest tenth at 16 to 25 s.
 */
const val MISSING_AFTER_NS = 60_000_000_000L

/**
 * Where counting a segment's dropouts stands at one of its lines: how many have begun, which streams
 * have delivered a frame, which are out in the dropout going on, and when the segment started, from
 * which a stream that has not delivered is waited for. It is all that a reader starting part-way
 * through the file needs to count on from there, and it changes only as a dropout begins or ends, at
 * each stream's first frame and at the header, so a map of the file can note it at each change.
 */
data class DropoutState(
    val count: Int = 0,
    val delivered: Set<String> = emptySet(),
    val out: Set<String> = emptySet(),
    /** The segment's start, on the device's monotonic clock; null before its header is read. */
    val startNs: Long? = null,
) {
    /** The streams waited for since [startNs]: neither delivered in the segment nor out. */
    val waitingFor: Set<String> get() = if (startNs == null) emptySet() else RECORDED_STREAMS - delivered - out

    /** The segment's start while a stream is still waited for, or null. */
    val waitingSinceNs: Long? get() = startNs?.takeIf { waitingFor.isNotEmpty() }

    /**
     * Those of [waitingFor] that have been waited for [MISSING_AFTER_NS] by [atNs], each out from the
     * segment's start (decision `0078`), though the next line read has yet to count them.
     */
    fun waitedOutAt(atNs: Long): Set<String> = if (startNs != null && atNs - startNs >= MISSING_AFTER_NS) waitingFor else emptySet()

    /**
     * How many dropouts have begun by [atNs]: as of the last line read, and one more if a wait has
     * lasted [MISSING_AFTER_NS] since, unless it joins a dropout going on. Between lines nothing else
     * changes the count, so a screen that asks at the moment it shows counts as the next line will.
     */
    fun countAt(atNs: Long): Int = count + if (out.isEmpty() && waitedOutAt(atNs).isNotEmpty()) 1 else 0
}

/**
 * Counts a segment's dropouts as its lines are read in order (decision `0064`): the connection lost,
 * or a stream failed, while the app went on capturing. The one place they are worked out, for the
 * count the monitor, the notification and Main's card show, and for what a finished recording lost.
 *
 * It follows the `dropout` records [com.benwrk.jabjotjai.capture.SegmentCapture] writes, one per
 * stream, from the events that open them: a `disconnected` event puts out every stream that has
 * delivered a frame in the segment, a `stream_error` its own stream if that has, and the stream's
 * `dropout` record, written just before its next frame, or that frame, brings it back. A dropout
 * begins as the first stream goes out and ends as the last comes back, so one disconnection is one
 * dropout however many streams it took and in whichever order the SDK reported them: in
 * `raw-reference/2.1/20261130T160236Z-f075.jsonl` ECG and motion failed 23 ms before the
 * disconnection the first time and after it the second. A dropout is counted as it begins, so the
 * count moves at the disconnection rather than once the streams resume, and one still going on is in
 * it. A `dropout` record for a stream not seen to go out, as where the event that opened it cannot be
 * read, is a dropout all the same, counted when that record is read.
 *
 * A stream that has not delivered in the segment is waited for from the segment's start, its header,
 * and once that wait has lasted [MISSING_AFTER_NS] the stream is out from the start (decision
 * `0078`): a sensor asleep at Start, or ECG that never comes while heart rate does. It is counted at
 * the first line read after the minute, or at its first frame if that is the first line after it,
 * and [DropoutState.countAt] counts it between lines. A shorter wait is not counted.
 *
 * The time a dropout lost runs from the last frame before it of the first stream to go out, or the
 * segment's start for a stream waited for, to the first frame after it of the last to come back, so
 * streams out together are counted once, and one still going on runs to whatever time [lostNs] is
 * asked for. A stream that falls silent while connected is not a dropout (decision `0028`) until it
 * is taken for missing and the sensor is connected again for it (decisions `0057` and `0080`), whose
 * `stream_error` opens a dropout from its last frame, so that silence is part of the dropout it
 * begins. A silence that ends by itself is not counted here.
 *
 * Not thread-safe: one reader feeds it.
 *
 * @param onEnded told where each dropout ran, from and to, once it has ended, as the timeline draws
 *   it; not told of one going on where reading started, which it cannot place
 */
class DropoutTracker(private val onEnded: (fromNs: Long, toNs: Long) -> Unit = { _, _ -> }) {

    /** Where counting stands; see [DropoutState]. */
    var state: DropoutState = DropoutState()
        private set

    /** The receive time of each stream's last frame. */
    private val lastFrameNs = HashMap<String, Long>()

    /**
     * When the dropout going on began, on the device's monotonic clock: the last frame before it of
     * the first stream to go out. Null while none is going on, and for one going on where reading
     * started, until a stream's `dropout` record says when.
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

    /**
     * Takes [record]'s effect; returns whether [state] changed. A header starts a segment, with no
     * dropouts, waiting for every stream from its start. Any other record first counts the streams
     * waited for long enough by its time.
     */
    fun accept(record: RawRecord): Boolean {
        if (record is HeaderRecord) {
            val started = DropoutState(startNs = record.start.monoNs)
            return (state != started).also { startFrom(started) }
        }
        val waited = record.latestNs()?.let(::countWaitsBy) ?: false
        val changed = when (record) {
            is EcgRecord -> frame(RawStreams.ECG, record.monoNs)

            is AccRecord -> frame(RawStreams.ACC, record.monoNs)

            is HrRecord -> frame(RawStreams.HR, record.monoNs)

            is EventRecord -> when (record.event) {
                // Each stream's last frame, unless reading started after it.
                RawEvents.DISCONNECTED -> goOut(state.delivered) { lastFrameNs[it] ?: record.monoNs }
                RawEvents.STREAM_ERROR -> record.stream?.takeIf { it in state.delivered }?.let { stream ->
                    goOut(setOf(stream)) {
                        lastFrameNs[it]
                            ?: record.monoNs
                    }
                }
                    ?: false
                else -> false
            }

            is DropoutRecord -> {
                val toNs = record.toMonoNs ?: record.fromMonoNs
                comeBack(record.stream, record.fromMonoNs, toNs) || unannounced(record.fromMonoNs, toNs)
            }

            is EndRecord -> false
        }
        return waited || changed
    }

    /**
     * A frame of [stream] received at [monoNs], for a reader that tells a waveform frame by its line's
     * text without decoding it. Returns whether [state] changed.
     */
    fun frame(stream: String, monoNs: Long): Boolean {
        val waited = countWaitsBy(monoNs)
        val cameBack = comeBack(stream, fromNs = null, toNs = monoNs)
        lastFrameNs[stream] = monoNs
        if (stream in state.delivered) return waited || cameBack
        state = state.copy(delivered = state.delivered + stream)
        return true
    }

    /**
     * The time lost to dropouts by [untilNs], one going on counted up to then, as is a wait for a first
     * frame that has lasted [MISSING_AFTER_NS] by then.
     */
    fun lostNs(untilNs: Long): Long {
        val waitedSince = state.startNs?.takeIf { state.waitedOutAt(untilNs).isNotEmpty() }
        val since = listOfNotNull(outSinceNs, waitedSince).minOrNull()
        val going = since?.let { (maxOf(untilNs, backByNs ?: untilNs) - it).coerceAtLeast(0L) } ?: 0L
        return endedLostNs + going
    }

    /** Puts out, from the segment's start, the streams waited for [MISSING_AFTER_NS] by [atNs]. */
    private fun countWaitsBy(atNs: Long): Boolean {
        val waited = state.waitedOutAt(atNs)
        val startNs = state.startNs
        if (waited.isEmpty() || startNs == null) return false
        return goOut(waited) { startNs }
    }

    /** Puts [streams] out, each from [sinceOf] it, beginning a dropout if none is going on. */
    private fun goOut(streams: Set<String>, sinceOf: (String) -> Long): Boolean {
        val going = streams - state.out
        if (going.isEmpty()) return false
        val sinceNs = going.minOf(sinceOf)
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
     * A `dropout` record for a stream this did not see go out, as where the event that opened it could
     * not be read: such a record is part of the dropout going on, or else one of its own, begun and
     * ended. Returns whether [state] changed.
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
        onEnded(fromNs, maxOf(fromNs, toNs))
        return true
    }

    private fun comeBack(stream: String, fromNs: Long?, toNs: Long): Boolean {
        if (stream !in state.out) return false
        state = state.copy(out = state.out - stream)
        // A `dropout` record's own start is the stream's last frame before it, as the writer saw it.
        fromNs?.let { outSinceNs = minOf(outSinceNs ?: it, it) }
        val backNs = maxOf(backByNs ?: toNs, toNs)
        backByNs = backNs
        if (state.out.isEmpty()) {
            val sinceNs = outSinceNs
            endedLostNs += (backNs - (sinceNs ?: backNs)).coerceAtLeast(0L)
            if (sinceNs != null) onEnded(sinceNs, maxOf(sinceNs, backNs))
            outSinceNs = null
            backByNs = null
        }
        return true
    }
}

/**
 * What [file]'s segment lost to dropouts, read from its first line to its last: how many began in
 * it, and the time they lost, one still open at its end counted to its last line, as is a wait for a
 * stream's first frame that had lasted [MISSING_AFTER_NS] by then. Waveform frames are told by their
 * line's type and time without being decoded, as most of a file is made of them.
 *
 * [keepGoing] is asked at the first line and every [CHECK_EVERY_LINES] lines after it. Once it says
 * no, counting stops there, part-way through the file, with a [CancellationException], so that a count
 * of part of a file never passes for the whole. Given a coroutine's `isActive`, a count no longer
 * wanted stops as the coroutine is cancelled: "A coroutine that throws a CancellationException is
 * considered to be cancelled normally" (kotlinx.coroutines 1.11.0, `Job`, read 2026-12-09).
 *
 * @throws IOException if the file cannot be read, or its header is of a schema this build cannot read
 * @throws CancellationException if [keepGoing] says no
 */
fun dropoutsIn(file: File, keepGoing: () -> Boolean = { true }): Dropouts {
    val tracker = DropoutTracker()
    var lastNs: Long? = null
    var read = 0
    RawReader(file).lines().use { lines ->
        for (line in lines) {
            if (read++ % CHECK_EVERY_LINES == 0 && !keepGoing()) throw CancellationException("stopped counting the dropouts of ${file.name}")
            val timeNs = when (line.type) {
                RecordType.ECG -> line.monoNs?.also { tracker.frame(RawStreams.ECG, it) }
                RecordType.ACC -> line.monoNs?.also { tracker.frame(RawStreams.ACC, it) }
                else -> (line.decoded as? RawLine.Record)?.record?.let { record -> record.also(tracker::accept).latestNs() }
            }
            if (timeNs != null) lastNs = maxOf(timeNs, lastNs ?: timeNs)
        }
    }
    val endNs = lastNs ?: return Dropouts(tracker.state.count, 0L)
    return Dropouts(tracker.state.countAt(endNs), tracker.lostNs(endNs))
}

/** How many lines [dropoutsIn] reads between asking whether to go on. */
private const val CHECK_EVERY_LINES = 256

/** The latest time this record holds on the device's monotonic clock: a dropout's end, a header's start, or when it was received. */
private fun RawRecord.latestNs(): Long? = when (this) {
    is DropoutRecord -> toMonoNs ?: fromMonoNs
    is HeaderRecord -> start.monoNs
    else -> receivedAt()?.monoNs
}

/**
 * What each segment lost to dropouts ([dropoutsIn]), read from its whole file once and then kept in
 * [directory], in the app's cache, so neither Main nor the capture service reads a night's file again
 * each time. A kept count is used only while the file has the length it had when it was counted: a
 * raw file is only ever added to (`AGENTS.md`), so the same length is the same content, and a segment
 * still being written is counted again. [VERSION] moves whenever the way dropouts are counted does, so
 * a count kept by older rules is worked out again. A segment's count goes when its recording is
 * deleted permanently ([forget], [RecordingBin.deletePermanently]). Android "will automatically delete
 * files in this directory as disk space is needed elsewhere on the device" (`Context.getCacheDir`, SDK
 * 37 source, read 2026-12-05), which costs only reading the files again: nothing here is raw data.
 */
class DropoutCounts(private val directory: File) {

    /**
     * What [file]'s segment lost to dropouts. Where it has to be counted, [keepGoing] is asked as
     * [dropoutsIn] asks it, and a count it stops keeps nothing.
     *
     * @throws IOException if it has to be counted and its file cannot be read
     * @throws CancellationException if it has to be counted and [keepGoing] says no
     */
    fun of(file: File, keepGoing: () -> Boolean = { true }): Dropouts {
        val kept = keptFor(file)
        val bytes = file.length()
        read(kept)?.takeIf { it.version == VERSION && it.bytes == bytes }?.let { return Dropouts(it.count, it.lostNs) }
        val counted = dropoutsIn(file, keepGoing)
        keep(kept, KeptDropouts(version = VERSION, bytes = bytes, count = counted.count, lostNs = counted.lostNs))
        return counted
    }

    /**
     * Deletes what is kept of [file]'s count, as once its segment is deleted permanently. One that
     * cannot be deleted stays, a few bytes in the cache.
     */
    fun forget(file: File) {
        keptFor(file).delete()
    }

    /** Where [file]'s count is kept: `<segment>.dropouts.json`. */
    private fun keptFor(file: File): File = File(directory, file.name.removeSuffix(RawFiles.SUFFIX) + KEPT_SUFFIX)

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
        /**
         * The way dropouts are counted; moved whenever [DropoutTracker] counts differently. 2 counts a
         * wait for a stream's first frame of [MISSING_AFTER_NS] or more (decision `0078`).
         */
        const val VERSION = 2

        private const val KEPT_SUFFIX = ".dropouts.json"

        private val json = Json { encodeDefaults = true }
    }
}
