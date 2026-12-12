package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RecordType
import com.benwrk.jabjotjai.raw.clockShiftNs
import com.benwrk.jabjotjai.raw.isWholeObject
import com.benwrk.jabjotjai.raw.shiftedBy
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingIndex
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File
import java.io.IOException

/**
 * How far back heart-rate and RR rows can look: six rows of an hour each. Reading that far back
 * holds up the capture service's reader once, when a recording resumes: on the test phone (Galaxy
 * S25) reading went at 60 to 70 MB a second (a 36 MB recording of about an hour in 0.5 to 0.6 s, a
 * chain of six segments and 20 MB in 0.55 s, 2026-11-27), so six hours, about 220 MB, takes 3 to 4 s.
 */
const val TREND_HISTORY_NS: Long = 6 * 60 * 60_000_000_000L

/**
 * The segments a recording continues, each as its file and header, oldest first, and [brokenAt],
 * the segment where the chain broke because its file is missing or its header cannot be read, so
 * nothing further back is known.
 */
data class EarlierChain(val segments: List<Pair<File, HeaderRecord>>, val brokenAt: String? = null)

/**
 * The segments the one in [current] continues, in [directory]: those before it in its recording, as Main
 * lists the recording ([RecordingIndex.chainOf]), back to the first that started more than [historyNs]
 * before [current], on its clock, or [MAX_EARLIER_SEGMENTS] back (decision `0089`); or, where [historyNs]
 * is null, to the recording's first segment however many there are, as the recording's dropouts are
 * counted. The chain is broken at the segment the recording's first continues if its file is not there,
 * or its header cannot be read, and the history reaches that far; a [directory] that cannot be listed
 * breaks it at the segment [current] continues.
 */
fun earlierSegments(directory: File, current: HeaderRecord, historyNs: Long? = TREND_HISTORY_NS): EarlierChain {
    val chain = try {
        RecordingIndex.chainOf(directory, current)
    } catch (_: IOException) {
        return EarlierChain(emptyList(), brokenAt = current.continues)
    }
    val earlier = chain.segments.takeWhile { (_, header) -> header !== current }
    val found = mutableListOf<Pair<File, HeaderRecord>>()
    // Whether the history stopped short of the recording's first segment.
    var cut = false
    for ((file, header) in earlier.asReversed()) {
        if (historyNs != null && found.size >= MAX_EARLIER_SEGMENTS) {
            cut = true
            break
        }
        found += file to header
        if (historyNs != null && header.start.monoNs + clockShiftNs(header, current) < current.start.monoNs - historyNs) {
            cut = true
            break
        }
    }
    // Followed back one at a time, the chain stopped at the limit before looking at the segment past it.
    if (historyNs != null && found.size >= MAX_EARLIER_SEGMENTS) cut = true
    return EarlierChain(found.reversed(), brokenAt = chain.beginningMissing.takeUnless { cut })
}

/** How many segments back a running recording's trends and timeline reach at most (decision `0089`). */
private const val MAX_EARLIER_SEGMENTS = 200

/**
 * A segment as [readSegments] found it in [file]: [shiftNs] places its times on the clock it was
 * read on (see [clockShiftNs]), on which it runs from [startNs] to [endNs], its last line;
 * [timeline] maps those times to places in the file, by the [SegmentIndex] the capture service's
 * reader maps the running segment with, so the past reader can start part-way through it. For the
 * running recording it is one of the segments the running one continues; for a finished one, any
 * of its segments. [dropouts] is how many began in it (decision `0064`), as its reading counted them.
 * [readWhole] is false for one that stopped being readable part-way, as at a read error: [endNs] is
 * then where reading stopped, not its last line, which only the unread part after it holds.
 */
class EarlierSegment(
    val file: File,
    val header: HeaderRecord,
    val shiftNs: Long,
    val startNs: Long,
    val endNs: Long,
    val timeline: CaptureTimeline,
    val dropouts: Int = 0,
    val readWhole: Boolean = true,
)

/**
 * How much [readSegments] read: [segments] segments of [bytes] in all, and [unreadable] that
 * could not be read, wholly or in part, or were missing from the chain; whether it [finished]
 * rather than being stopped; the segments read, oldest first, for the past reader; and
 * [malformedLines], the lines in them that were not records it could read.
 */
data class EarlierTrendsRead(
    val segments: Int,
    val bytes: Long,
    val unreadable: Int,
    val finished: Boolean,
    val read: List<EarlierSegment> = emptyList(),
    val malformedLines: Int = 0,
)

/**
 * Reads the heart-rate and RR history of the segments [current] continues into [model], as far back
 * as [earlierSegments] follows them, each placed on [current]'s clock; see [readSegments].
 */
fun readEarlierTrends(
    model: MonitorModel,
    directory: File,
    current: HeaderRecord,
    onProgress: (Float) -> Unit = {},
    keepGoing: () -> Boolean = { true },
    onMalformed: (File, Long) -> Unit = { _, _ -> },
): EarlierTrendsRead = readSegments(model, earlierSegments(directory, current), current, onProgress, keepGoing, onMalformed)

/**
 * Reads every segment of a finished [recording] into [model], its last included, each placed on the
 * last one's clock, as the segments a running one continues are read (see [readSegments]), but with
 * no bound on how far back: the whole recording is shown, and a night runs past
 * [TREND_HISTORY_NS]. A first segment that continues one whose file is not on the device is counted
 * as not read, as a running recording's chain broken by a missing file is.
 */
fun readRecordingTrends(
    model: MonitorModel,
    recording: Recording,
    onProgress: (Float) -> Unit = {},
    keepGoing: () -> Boolean = { true },
    onMalformed: (File, Long) -> Unit = { _, _ -> },
): EarlierTrendsRead {
    val missing = recording.segments.first().header.continues.takeIf { recording.beginningMissing }
    val chain = EarlierChain(recording.segments.map { it.file to it.header }, brokenAt = missing)
    return readSegments(model, chain, recording.segments.last().header, onProgress, keepGoing, onMalformed)
}

/**
 * Reads the heart-rate and RR history of [chain]'s segments into [model], oldest first, each placed
 * on [clock]'s clock and ended with a break, so the interruption between two segments is never
 * joined (see [MonitorModel.acceptEarlier]), and maps each segment for the past reader (see
 * [EarlierSegment]) with a [SegmentIndex], as the capture service's reader maps the running one.
 * Every line but the waveform frames is decoded; a frame's type and time are told from its text
 * ([RawReader.Line.type], [RawReader.Line.monoNs]), so the frames that make up most of a file cost
 * little more than their reading.
 *
 * A segment that cannot be read, or stops being readable part-way, is ended with a break where its
 * reading stopped and counted in [EarlierTrendsRead.unreadable], as is the segment where the chain
 * broke ([EarlierChain.brokenAt]); the rest are still read. A segment that could not be read at all
 * is not passed on to the past reader, and one that stopped part-way is passed on as not read whole
 * ([EarlierSegment.readWhole]).
 *
 * A line that is not a record it can read, as storage could leave one damaged in the middle of a
 * file, is reported, as `docs/raw-format.md` asks of a reader: counted in
 * [EarlierTrendsRead.malformedLines] and told to [onMalformed], with its file and its offset in it,
 * then passed over, as the capture service's reader passes it over. A waveform frame, not decoded, is
 * taken for one when its text is not one whole object ([isWholeObject]). A line of a record type this
 * build does not know is not one: the format has readers pass over those.
 *
 * [onProgress] is told the share of all the segments' bytes read so far, from 0 to 1, at most a
 * hundred times; reading stops, unfinished, as soon as [keepGoing] says no.
 */
private fun readSegments(
    model: MonitorModel,
    chain: EarlierChain,
    clock: HeaderRecord,
    onProgress: (Float) -> Unit,
    keepGoing: () -> Boolean,
    onMalformed: (File, Long) -> Unit,
): EarlierTrendsRead {
    val earlier = chain.segments
    val segments = earlier.size + if (chain.brokenAt != null) 1 else 0
    val total = earlier.sumOf { it.first.length() }.coerceAtLeast(1)
    var before = 0L
    var reported = -1
    var unreadable = if (chain.brokenAt != null) 1 else 0
    var malformed = 0
    val read = mutableListOf<EarlierSegment>()
    fun unfinished() = EarlierTrendsRead(segments, total, unreadable, finished = false, read, malformed)
    for ((file, header) in earlier) {
        if (!keepGoing()) return unfinished()
        val shift = clockShiftNs(header, clock)
        // Mapped by the same indexer as the running segment, so rewinding finds the same places; its
        // heart-rate dropouts, which it finds, break the history before the frame that ends each is read.
        val index = SegmentIndex(shift, onStreamBack = { dropout -> model.acceptEarlierDropout(dropout, shift) })
        // Whether the file's header was read, so its lines could be decoded, and whether every line was.
        var headerRead = false
        var readWhole = true
        try {
            // Opening refuses a file whose header is of a schema this build cannot read.
            RawReader(file).lines().use { lines ->
                var count = 0
                for (line in lines) {
                    headerRead = true
                    if (++count % CHECK_EVERY_LINES == 0) {
                        if (!keepGoing()) return unfinished()
                        val percent = ((before + line.offset) * 100 / total).toInt()
                        if (percent > reported) {
                            reported = percent
                            onProgress(percent / 100f)
                        }
                    }
                    val decoded = when {
                        line.type !in WAVEFORMS -> line.decoded
                        isWholeObject(line.text) -> null
                        else -> RawLine.Malformed(line.text, "not one whole JSON object")
                    }
                    if (decoded is RawLine.Malformed) {
                        malformed++
                        onMalformed(file, line.offset)
                    }
                    index.accept(line, decoded)
                    if (decoded != null) model.acceptEarlier(decoded, shift)
                }
            }
        } catch (e: Exception) {
            // Unreadable from the start (a schema this reader does not know) or part-way (a read
            // error): what was read stays, broken off here.
            unreadable++
            readWhole = false
        }
        before += file.length()
        val startNs = header.start.monoNs + shift
        val endNs = maxOf(startNs, index.endNs ?: startNs)
        model.endEarlier(endNs)
        // A segment whose header could not be read has nothing the past reader could read either.
        if (headerRead) read += EarlierSegment(file, header, shift, startNs, endNs, index.timeline, index.state.dropouts.count, readWhole)
    }
    onProgress(1f)
    return EarlierTrendsRead(segments, total, unreadable, finished = true, read, malformed)
}

/** How many lines pass between looks at whether to stop and how far reading has got. */
private const val CHECK_EVERY_LINES = 256

/** The types [readSegments] passes over undecoded: most of a file, and neither trends nor state. */
private val WAVEFORMS = setOf(RecordType.ECG, RecordType.ACC)

/**
 * Where the history of the segments a recording continues stands, for the running [segment]; or,
 * for a finished recording being viewed, the history of all its segments, [segment] being its last,
 * on whose clock they are read (see [readRecordingTrends]).
 */
sealed interface EarlierTrends {
    val segment: String?

    /** Nothing to read: no recording, or a segment that continues nothing. */
    data object None : EarlierTrends {
        override val segment: String? = null
    }

    /** Being read in the background; [fraction] of the segments' bytes read so far. */
    data class Reading(override val segment: String, val fraction: Float) : EarlierTrends

    /**
     * Read: the history, oldest first, ending in a break; how many segments could not be read; the
     * segments, for the past reader; and how many lines in them could not be read (see [readSegments]).
     */
    data class Read(
        override val segment: String,
        val heartRate: TrendSnapshot,
        val rr: TrendSnapshot,
        val unreadable: Int,
        val segments: List<EarlierSegment> = emptyList(),
        val malformedLines: Int = 0,
    ) : EarlierTrends
}

/**
 * The lines of an earlier segment's finished file from [offset], a line start such as a timeline mark (or
 * else the next line's start), decoded as its header says and with their times moved by [shiftNs]; a
 * line that does not decode is passed on as it is, its time unmoved, for its reader to move by
 * [shiftNs] ([MonitorModel.accept]). It ends with the file's last complete line. The file is closed
 * however collecting stops, as it does at every step of a scrub.
 *
 * @throws java.io.IOException if the file cannot be read, or its header names a schema this build
 *   cannot read
 */
internal fun earlierLines(file: File, offset: Long, shiftNs: Long): Flow<RawLine> = flow {
    RawReader(file).lines(offset).use { lines ->
        for (line in lines) {
            val decoded = line.decoded
            emit(if (decoded is RawLine.Record) RawLine.Record(decoded.record.shiftedBy(shiftNs)) else decoded)
        }
    }
}
