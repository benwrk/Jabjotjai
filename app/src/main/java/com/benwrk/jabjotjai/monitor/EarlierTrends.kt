package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.GapRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawDecoders
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawFileLines
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawTail
import com.benwrk.jabjotjai.recordings.Recording
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File
import kotlin.math.abs

/**
 * How far back heart-rate and RR rows can look: six rows of an hour each. Reading that far back
 * holds up the capture service's reader once, when a recording resumes: on the test phone (Galaxy
 * S25) reading went at 60 to 70 MB a second (a 36 MB recording of about an hour in 0.5 to 0.6 s, a
 * chain of six segments and 20 MB in 0.55 s, 2026-11-27), so six hours, about 220 MB, takes 3 to 4 s.
 */
const val TREND_HISTORY_NS: Long = 6 * 60 * 60_000_000_000L

/**
 * What to add to [earlier]'s monotonic times to place them on [current]'s clock. Within one run of
 * the device both segments share one monotonic clock, so nothing; a restart in between starts it
 * again from zero, which shows as the gap between wall-clock and monotonic time at each segment's
 * start differing, and that difference moves the earlier times across. Network time corrections
 * are assumed to move the wall clock by far less than [RESTART_THRESHOLD_NS], and so are not taken
 * for a restart; how far they move it has not been measured (`docs/backlog.md`, "Decide how far
 * back a resumed recording's timeline reaches").
 */
fun clockShiftNs(earlier: HeaderRecord, current: HeaderRecord): Long {
    val shift = (earlier.start.wallMs * 1_000_000 - earlier.start.monoNs) - (current.start.wallMs * 1_000_000 - current.start.monoNs)
    return if (abs(shift) > RESTART_THRESHOLD_NS) shift else 0L
}

private const val RESTART_THRESHOLD_NS = 60_000_000_000L

/**
 * The segments a recording continues, each as its file and header, oldest first, and [brokenAt],
 * the segment where the chain broke because its file is missing or its header cannot be read, so
 * nothing further back is known.
 */
data class EarlierChain(val segments: List<Pair<File, HeaderRecord>>, val brokenAt: String? = null)

/**
 * The segments the one in [current] continues: each header's `continues` followed back through
 * [directory] until one started more than [historyNs] before [current], on its clock; at most
 * [MAX_EARLIER_SEGMENTS], so a chain that loops cannot run forever.
 */
fun earlierSegments(directory: File, current: HeaderRecord, historyNs: Long = TREND_HISTORY_NS): EarlierChain {
    val found = mutableListOf<Pair<File, HeaderRecord>>()
    var segment = current.continues
    while (segment != null && found.size < MAX_EARLIER_SEGMENTS) {
        val file = File(directory, "$segment.jsonl")
        val header = file.takeIf { it.isFile }?.let { runCatching { RawTail.readHeader(it) }.getOrNull() }
            ?: return EarlierChain(found.reversed(), brokenAt = segment)
        found += file to header
        if (header.start.monoNs + clockShiftNs(header, current) < current.start.monoNs - historyNs) break
        segment = header.continues
    }
    return EarlierChain(found.reversed())
}

private const val MAX_EARLIER_SEGMENTS = 200

/**
 * A segment as [readSegments] found it in [file]: [shiftNs] places its times on the clock it was
 * read on (see [clockShiftNs]), on which it runs from [startNs] to [endNs], its last line;
 * [timeline] maps those times to places in the file, as the capture service's reader maps the
 * running segment's, so the past reader can start part-way through it. For the running recording
 * it is one of the segments the running one continues; for a finished one, any of its segments.
 */
class EarlierSegment(val file: File, val header: HeaderRecord, val shiftNs: Long, val startNs: Long, val endNs: Long, val timeline: CaptureTimeline)

/**
 * How much [readSegments] read: [segments] segments of [bytes] in all, and [unreadable] that
 * could not be read, wholly or in part, or were missing from the chain; whether it [finished]
 * rather than being stopped; and the segments read, oldest first, for the past reader.
 */
data class EarlierTrendsRead(
    val segments: Int,
    val bytes: Long,
    val unreadable: Int,
    val finished: Boolean,
    val read: List<EarlierSegment> = emptyList(),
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
): EarlierTrendsRead = readSegments(model, earlierSegments(directory, current), current, onProgress, keepGoing)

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
): EarlierTrendsRead {
    val missing = recording.segments.first().header.continues.takeIf { recording.beginningMissing }
    val chain = EarlierChain(recording.segments.map { it.file to it.header }, brokenAt = missing)
    return readSegments(model, chain, recording.segments.last().header, onProgress, keepGoing)
}

/**
 * Reads the heart-rate and RR history of [chain]'s segments into [model], oldest first, each placed
 * on [clock]'s clock and ended with a break, so the interruption between two segments is never
 * joined (see [MonitorModel.acceptEarlier]), and maps each segment for the past reader (see
 * [EarlierSegment]). Only heart-rate, gap and event lines are decoded; a line's type is told from
 * its start, and its time from its `"mono_ns":` field, so the waveform lines that make up most of a
 * file cost little more than their reading.
 *
 * A segment that cannot be read, or stops being readable part-way, is ended with a break where its
 * reading stopped and counted in [EarlierTrendsRead.unreadable], as is the segment where the chain
 * broke ([EarlierChain.brokenAt]); the rest are still read. A segment that could not be read at all
 * is not passed on to the past reader. A line that cannot be decoded is passed over, as the capture
 * service's reader passes it over. [onProgress] is told the share of all the segments' bytes read
 * so far, from 0 to 1, at most a hundred times; reading stops, unfinished, as soon as [keepGoing]
 * says no.
 */
private fun readSegments(
    model: MonitorModel,
    chain: EarlierChain,
    clock: HeaderRecord,
    onProgress: (Float) -> Unit,
    keepGoing: () -> Boolean,
): EarlierTrendsRead {
    val earlier = chain.segments
    val segments = earlier.size + if (chain.brokenAt != null) 1 else 0
    val total = earlier.sumOf { it.first.length() }.coerceAtLeast(1)
    var before = 0L
    var reported = -1
    var unreadable = if (chain.brokenAt != null) 1 else 0
    val read = mutableListOf<EarlierSegment>()
    for ((file, header) in earlier) {
        if (!keepGoing()) return EarlierTrendsRead(segments, total, unreadable, finished = false, read)
        val shift = clockShiftNs(header, clock)
        var last = header.start.monoNs
        val timeline = CaptureTimeline()
        var connection: String? = null
        var battery: Int? = null
        var gaps = 0
        var decode: ((String) -> RawLine)? = null
        try {
            RawFileLines(file).use { lines ->
                var count = 0
                for ((lineOffset, line) in lines) {
                    if (++count % CHECK_EVERY_LINES == 0) {
                        if (!keepGoing()) return EarlierTrendsRead(segments, total, unreadable, finished = false, read)
                        val percent = ((before + lineOffset) * 100 / total).toInt()
                        if (percent > reported) {
                            reported = percent
                            onProgress(percent / 100f)
                        }
                    }
                    monoNsOf(line)?.let { time ->
                        timeline.addLine(lineOffset, time + shift)
                        if (time > last) last = time
                    }
                    val use = decode ?: RawDecoders.forHeaderLine(line, file).also { decode = it }
                    if (!line.startsWith(HR_LINE) && !line.startsWith(GAP_LINE) && !line.startsWith(EVENT_LINE)) continue
                    val decoded = use(line)
                    model.acceptEarlier(decoded, shift)
                    val record = (decoded as? RawLine.Record)?.record ?: continue
                    // Where the state changes, noted as the capture service's reader notes it.
                    val changed = when (record) {
                        is EventRecord -> when (record.event) {
                            RawEvents.CONNECTING, RawEvents.CONNECTED, RawEvents.DISCONNECTED -> true.also { connection = record.event }
                            RawEvents.BATTERY -> true.also { battery = record.levelPct }
                            else -> false
                        }

                        is GapRecord -> true.also { gaps++ }
                        else -> false
                    }
                    if (changed) timeline.addState(record.timeMonoNs() + shift, CaptureStateAt(connection, battery, gaps))
                    if (record.timeMonoNs() > last) last = record.timeMonoNs()
                }
            }
        } catch (e: Exception) {
            // Unreadable from the start (a schema this reader does not know) or part-way (a read
            // error): what was read stays, broken off here.
            unreadable++
        }
        before += file.length()
        model.endEarlier(last + shift)
        // A segment whose header could not be read has nothing the past reader could read either.
        if (decode != null) read += EarlierSegment(file, header, shift, header.start.monoNs + shift, last + shift, timeline)
    }
    onProgress(1f)
    return EarlierTrendsRead(segments, total, unreadable, finished = true, read)
}

/**
 * The time in a raw line's `"mono_ns":` field, found as text rather than by decoding the line; for
 * a header, its start. A gap line has none: its times are `from_mono_ns` and `to_mono_ns`.
 */
internal fun monoNsOf(line: String): Long? {
    val at = line.indexOf(MONO_FIELD)
    if (at < 0) return null
    var i = at + MONO_FIELD.length
    var value = 0L
    var digits = 0
    while (i < line.length && line[i] in '0'..'9') {
        value = value * 10 + (line[i] - '0')
        i++
        digits++
    }
    return value.takeIf { digits > 0 }
}

private const val MONO_FIELD = "\"mono_ns\":"

/** How many lines pass between looks at whether to stop and how far reading has got. */
private const val CHECK_EVERY_LINES = 256

private const val HR_LINE = "{\"type\":\"hr\""
private const val GAP_LINE = "{\"type\":\"gap\""
private const val EVENT_LINE = "{\"type\":\"event\""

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

    /** Read: the history, oldest first, ending in a break; how many segments could not be read; and the segments, for the past reader. */
    data class Read(
        override val segment: String,
        val heartRate: TrendSnapshot,
        val rr: TrendSnapshot,
        val unreadable: Int,
        val segments: List<EarlierSegment> = emptyList(),
    ) : EarlierTrends
}

/**
 * [this] with its times on the device's monotonic clock moved by [ns], placing a record of an
 * earlier segment on the current segment's clock (see [clockShiftNs]); the sensor's own sample
 * times stay as it sent them. Nothing is copied when there is nothing to move, the usual case.
 */
internal fun RawRecord.shiftedBy(ns: Long): RawRecord = if (ns == 0L) {
    this
} else {
    when (this) {
        is HeaderRecord -> copy(start = start.copy(monoNs = start.monoNs + ns))
        is EventRecord -> copy(monoNs = monoNs + ns)
        is EcgRecord -> copy(monoNs = monoNs + ns)
        is AccRecord -> copy(monoNs = monoNs + ns)
        is HrRecord -> copy(monoNs = monoNs + ns)
        is GapRecord -> copy(fromMonoNs = fromMonoNs + ns, toMonoNs = toMonoNs?.plus(ns))
        is EndRecord -> copy(monoNs = monoNs + ns)
    }
}

/**
 * The lines of an earlier segment's finished file from [offset], a line start such as a timeline mark (or
 * else the next line's start), decoded as its header says and with their times moved by
 * [shiftNs]; it ends with the file's last complete line. The file is closed however collecting
 * stops, as it does at every step of a scrub.
 *
 * @throws java.io.IOException if the file cannot be read, or its header names a schema this build
 *   cannot read
 */
internal fun earlierLines(file: File, offset: Long, shiftNs: Long): Flow<RawLine> = flow {
    val headerLine = RawFileLines(file).use { lines -> if (lines.hasNext()) lines.next().text else null } ?: return@flow
    val decode = RawDecoders.forHeaderLine(headerLine, file)
    RawFileLines(file, offset).use { lines ->
        for ((_, line) in lines) {
            val decoded = decode(line)
            emit(if (decoded is RawLine.Record) RawLine.Record(decoded.record.shiftedBy(shiftNs)) else decoded)
        }
    }
}
