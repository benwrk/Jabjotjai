package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.DropoutRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.FrameHole
import com.benwrk.jabjotjai.raw.FrameHoles
import com.benwrk.jabjotjai.raw.FrameStamps
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RecordType
import com.benwrk.jabjotjai.raw.frameStampsOf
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
 * How near two holes in the waveform streams' frames ([FrameHole]) must be to be one run, one dropout
 * (decision `0126`): within this of each other on the sensor's clock, or the frame after the later
 * received within this of the frame after the one before it. In the recordings kept, the holes came in
 * bursts while frames arrived late and then caught up, ECG's and the accelerometer's interleaved: 0.15 to
 * 1.97 s apart on the sensor's clock within a burst, mostly one accelerometer frame's 0.17 s, and 2.5 s or
 * more between bursts. Holes are found in the order their frames arrived, and one stream's hole can be
 * found after another's later one, so a hole that lies further off than this from the run as found so
 * far, as one ECG hole in a burst of 1 December did by 2.24 s, still joins it if its frame came in the
 * same burst, there 0.56 s after the one before.
 */
const val HOLES_JOIN_WITHIN_NS = 2_000_000_000L

/**
 * The run of holes in the waveform streams' frames counted last, as one dropout (decision `0126`):
 * from the last sample before its first hole to the first sample after its last, on the sensor's
 * clock; [offsetNs], added to a sensor time to place it on the device's monotonic clock; and [foundNs],
 * when the frame after its latest hole was received. The run starts there when the last frame before
 * its first hole was received, as a `dropout` record's `from_mono_ns` is that frame's receive time, but
 * never before the dropout that ended last ended, and one offset for the whole of it keeps the time it
 * lost the same on either clock. The frames before a hole came late, and those after it caught up
 * (`docs/observations/the-h10s-ecg-loses-whole-frames-while-connected.md`), so placed by the frame after
 * it, a run reached back over frames received before it.
 */
data class HoleRun(val fromTNs: Long, val toTNs: Long, val offsetNs: Long, val foundNs: Long) {
    val lengthNs: Long get() = toTNs - fromTNs

    /** Where it lies on the device's monotonic clock. */
    val fromNs: Long get() = fromTNs + offsetNs
    val toNs: Long get() = toTNs + offsetNs

    /** Whether [hole], before a frame received at [atNs], belongs to it, by [HOLES_JOIN_WITHIN_NS]. */
    fun takes(hole: FrameHole, atNs: Long): Boolean =
        (hole.fromTNs <= toTNs + HOLES_JOIN_WITHIN_NS && hole.toTNs >= fromTNs - HOLES_JOIN_WITHIN_NS) || atNs - foundNs <= HOLES_JOIN_WITHIN_NS

    /** It with [hole], before a frame received at [atNs], taken in, spanning both. */
    fun with(hole: FrameHole, atNs: Long): HoleRun = copy(fromTNs = minOf(fromTNs, hole.fromTNs), toTNs = maxOf(toTNs, hole.toTNs), foundNs = atNs)
}

/**
 * Where counting a segment's dropouts stands at one of its lines: how many have begun, which streams
 * have delivered a frame, which are out in the dropout going on, when the segment started, from
 * which a stream that has not delivered is waited for, each waveform stream's sample period, by which
 * a hole before one of its frames is told, and the run of holes counted last, which a later hole can
 * join. It is all that a reader starting part-way through the file needs to count on from there, and
 * it changes only as a dropout begins or ends, at each stream's first frame, at a hole and at the
 * header, so a map of the file can note it at each change.
 */
data class DropoutState(
    val count: Int = 0,
    val delivered: Set<String> = emptySet(),
    val out: Set<String> = emptySet(),
    /** The segment's start, on the device's monotonic clock; null before its header is read. */
    val startNs: Long? = null,
    /** Each waveform stream's sample period, in ns, learned from its frames ([FrameHoles.periodAfter]). */
    val periodsNs: Map<String, Long> = emptyMap(),
    /** The run of holes counted last, until a dropout recorded begins after it; null for none. */
    val holes: HoleRun? = null,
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
 * Whole frames an ECG or accelerometer stream lost while it stayed connected are a dropout too
 * (decision `0126`), though nothing in the file marks them: each such hole is found from the frame
 * after it ([FrameHoles.holeBefore]), and counted, and its time lost, as that frame is read. Holes in
 * either stream near one another, on the sensor's clock or by when their frames came
 * ([HOLES_JOIN_WITHIN_NS]), are one run, one dropout, its time from the first hole's start to the last
 * one's end ([HoleRun]); a hole while a dropout recorded is going on is part of that one; and the hole
 * before the frame that ends a dropout recorded of its stream, which the SDK can spread back over that
 * dropout, is part of that one.
 *
 * The time a dropout lost runs from the last frame before it of the first stream to go out, or the
 * segment's start for a stream waited for, to the first frame after it of the last to come back, so
 * streams out together are counted once, and one still going on runs to whatever time [lostNs] is
 * asked for. One that would start before the one before it ended starts at that end, so no time is lost
 * twice. A stream that falls silent while connected is not a dropout (decision `0028`) until it
 * is taken for missing and the sensor is connected again for it (decisions `0057` and `0080`), whose
 * `stream_error` opens a dropout from its last frame, so that silence is part of the dropout it
 * begins. A silence that ends by itself is not counted here.
 *
 * Not thread-safe: one reader feeds it.
 *
 * @param onEnded told where each dropout ran, from and to, once it has ended, as the timeline draws
 *   it; not told of one going on where reading started, which it cannot place. A run of holes is told
 *   again, over all of it, each time a hole joins it.
 */
class DropoutTracker(private val onEnded: (fromNs: Long, toNs: Long) -> Unit = { _, _ -> }) {

    /** Where counting stands; see [DropoutState]. */
    var state: DropoutState = DropoutState()
        private set

    /** The receive time of each stream's last frame. */
    private val lastFrameNs = HashMap<String, Long>()

    /** The streams whose `dropout` record has been read and whose next frame, which ends it, has not. */
    private val endingDropout = HashSet<String>()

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

    /** When the dropout that ended last ended, on the device's monotonic clock; null for none since reading started. */
    private var endedNs: Long? = null

    /**
     * For a reader starting part-way through the file: counting as it stood there. The time lost is
     * then counted only from there.
     */
    fun startFrom(state: DropoutState) {
        this.state = state
        lastFrameNs.clear()
        endingDropout.clear()
        outSinceNs = null
        backByNs = null
        endedLostNs = 0L
        endedNs = null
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
            is EcgRecord -> frame(RawStreams.ECG, record.monoNs, FrameStamps.of(record.tNs))

            is AccRecord -> frame(RawStreams.ACC, record.monoNs, FrameStamps.of(record.tNs))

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
                if (record.toMonoNs != null) endingDropout += record.stream
                comeBack(record.stream, record.fromMonoNs, toNs) || unannounced(record.fromMonoNs, toNs)
            }

            is EndRecord -> false
        }
        return waited || changed
    }

    /**
     * A frame of [stream] received at [monoNs], for a reader that tells a waveform frame by its line's
     * text without decoding it, with its sensor timestamps, [stamps], for an ECG or accelerometer frame
     * ([frameStampsOf]); null for a heart-rate frame, which has none. Returns whether [state] changed.
     */
    fun frame(stream: String, monoNs: Long, stamps: FrameStamps? = null): Boolean {
        val waited = countWaitsBy(monoNs)
        val cameBack = comeBack(stream, fromNs = null, toNs = monoNs)
        val endsDropout = endingDropout.remove(stream) || cameBack
        val periodNs = state.periodsNs[stream]
        val holed = stamps != null && !endsDropout && hole(stream, monoNs, stamps, periodNs)
        val learnedNs = FrameHoles.periodAfter(periodNs, stamps)?.takeIf { it != periodNs }
        learnedNs?.let { state = state.copy(periodsNs = state.periodsNs + (stream to it)) }
        lastFrameNs[stream] = monoNs
        if (stream in state.delivered) return waited || cameBack || holed || learnedNs != null
        state = state.copy(delivered = state.delivered + stream)
        return true
    }

    /**
     * Counts the hole before a frame of [stream] received at [monoNs] with [stamps], if it follows one
     * by its stream's period, [periodNs] (decision `0126`): as part of the dropout going on, if one is;
     * as part of the run of holes counted last, if it is near it ([HoleRun.takes]), the time lost growing
     * by as much as the run does; and otherwise as a dropout of its own, the start of a run, placed on
     * the device's clock as [HoleRun] says. Returns whether [state] changed.
     */
    private fun hole(stream: String, monoNs: Long, stamps: FrameStamps, periodNs: Long?): Boolean {
        val hole = FrameHoles.holeBefore(stamps, periodNs) ?: return false
        // From the last frame before it, as a `dropout` record is placed; where reading started after
        // that frame, from this one, its receive time less its own timestamp.
        val placedNs = lastFrameNs[stream] ?: (monoNs - (stamps.lastTNs - hole.fromTNs))
        if (state.out.isNotEmpty()) {
            val toNs = placedNs + (hole.toTNs - hole.fromTNs)
            outSinceNs = notBeforeTheLast(minOf(outSinceNs ?: placedNs, placedNs))
            backByNs = maxOf(backByNs ?: toNs, toNs)
            return false
        }
        // The run it joins, if any; else it begins one, after the dropout that ended last.
        val joined = state.holes?.takeIf { it.takes(hole, monoNs) }
        val run = joined?.with(hole, monoNs)
            ?: HoleRun(hole.fromTNs, hole.toTNs, offsetNs = notBeforeTheLast(placedNs) - hole.fromTNs, foundNs = monoNs)
        if (run == joined) return false
        endedLostNs += run.lengthNs - (joined?.lengthNs ?: 0L)
        state = state.copy(count = state.count + if (joined == null) 1 else 0, holes = run)
        endedNs = maxOf(endedNs ?: run.toNs, run.toNs)
        onEnded(run.fromNs, run.toNs)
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
        val sinceNs = notBeforeTheLast(going.minOf(sinceOf))
        if (state.out.isEmpty()) {
            // A run of holes never reaches across a dropout recorded, over which the sensor's clock can go back.
            state = state.copy(count = state.count + 1, out = going, holes = null)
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
            outSinceNs = notBeforeTheLast(minOf(since ?: fromNs, fromNs))
            backByNs = maxOf(backByNs ?: toNs, toNs)
            return false
        }
        val from = notBeforeTheLast(fromNs)
        state = state.copy(count = state.count + 1, holes = null)
        endedLostNs += (toNs - from).coerceAtLeast(0L)
        endedNs = maxOf(endedNs ?: toNs, toNs)
        onEnded(from, maxOf(from, toNs))
        return true
    }

    /**
     * [ns], or the end of the dropout that ended last if that is later: where a dropout reaches back over
     * the one before it, as a run of holes placed from the frame before it can, or a disconnection from
     * a stream that came back early and has not delivered since, the time they share is lost once, and
     * the timeline, which joins them, draws as long as was counted.
     */
    private fun notBeforeTheLast(ns: Long): Long = maxOf(ns, endedNs ?: ns)

    private fun comeBack(stream: String, fromNs: Long?, toNs: Long): Boolean {
        if (stream !in state.out) return false
        state = state.copy(out = state.out - stream)
        // A `dropout` record's own start is the stream's last frame before it, as the writer saw it.
        fromNs?.let { outSinceNs = notBeforeTheLast(minOf(outSinceNs ?: it, it)) }
        val backNs = maxOf(backByNs ?: toNs, toNs)
        backByNs = backNs
        if (state.out.isEmpty()) {
            val sinceNs = outSinceNs
            endedLostNs += (backNs - (sinceNs ?: backNs)).coerceAtLeast(0L)
            endedNs = maxOf(endedNs ?: backNs, backNs)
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
 * line's type, time and first and last sensor timestamps without being decoded, as most of a file is
 * made of them.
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
                RecordType.ECG -> line.monoNs?.also { tracker.frame(RawStreams.ECG, it, frameStampsOf(line.text)) }
                RecordType.ACC -> line.monoNs?.also { tracker.frame(RawStreams.ACC, it, frameStampsOf(line.text)) }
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
         * wait for a stream's first frame of [MISSING_AFTER_NS] or more (decision `0078`); 3 the runs
         * of holes in the waveform streams' frames (decision `0126`).
         */
        const val VERSION = 3

        private const val KEPT_SUFFIX = ".dropouts.json"

        private val json = Json { encodeDefaults = true }
    }
}
