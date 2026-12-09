package com.benwrk.jabjotjai.raw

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
 * its first hole was received, as a stream's dropout starts at its last frame's receive time
 * ([StreamDropout.fromMonoNs]), but never before the dropout that ended last ended, and one offset for
 * the whole of it keeps the time it lost the same on either clock. The frames before a hole came late,
 * and those after it caught up (`docs/observations/the-h10s-ecg-loses-whole-frames-while-connected.md`),
 * so placed by the frame after it, a run reached back over frames received before it.
 *
 * A hole that joins the run later can lie before its first on the sensor's clock, as one stream's hole
 * found after another's later one does, and so reach its start back: never past [notBeforeNs], when the
 * dropout before the run ended, so the time the two share is lost once. Reaching back past it, a run
 * counted 11.11 s not recorded where the timeline drew 10.07 s (decision `0127`).
 */
data class HoleRun(val fromTNs: Long, val toTNs: Long, val offsetNs: Long, val foundNs: Long, val notBeforeNs: Long? = null) {
    /** The time it lost, on the device's monotonic clock. */
    val lengthNs: Long get() = (toNs - fromNs).coerceAtLeast(0L)

    /** Where it lies on the device's monotonic clock. */
    val fromNs: Long get() = maxOf(fromTNs + offsetNs, notBeforeNs ?: Long.MIN_VALUE)
    val toNs: Long get() = toTNs + offsetNs

    /** Whether [hole], before a frame received at [atNs], belongs to it, by [HOLES_JOIN_WITHIN_NS]. */
    fun takes(hole: FrameHole, atNs: Long): Boolean =
        (hole.fromTNs <= toTNs + HOLES_JOIN_WITHIN_NS && hole.toTNs >= fromTNs - HOLES_JOIN_WITHIN_NS) || atNs - foundNs <= HOLES_JOIN_WITHIN_NS

    /** It with [hole], before a frame received at [atNs], taken in, spanning both. */
    fun with(hole: FrameHole, atNs: Long): HoleRun = copy(fromTNs = minOf(fromTNs, hole.fromTNs), toTNs = maxOf(toTNs, hole.toTNs), foundNs = atNs)
}

/**
 * One stream's dropout, as a segment's events and frames say it: the connection lost, or the stream
 * failing, took the stream out after its last frame, and its next frame brought it back. Found by
 * [DropoutTracker], by the rule capture wrote a `dropout` record by until schema 4.0 (`gap` before
 * 3.0), and with that record's fields, so in a file of any schema it is what such a record said
 * (decision `0127`). No file holds one.
 *
 * @property stream one of [RawStreams]
 * @property reason what took it out: [RawEvents.DISCONNECTED] or [RawEvents.STREAM_ERROR]
 * @property fromMonoNs when its last frame before was received, or, for a reader that started after
 *   that frame, the event that took it out
 * @property toMonoNs when its first frame after was received; null while it is still out
 * @property fromTNs the sensor time of its last sample before; null for heart rate, which has none, and
 *   for a reader that started after that frame
 * @property toTNs the sensor time of its first sample after, as the SDK stamped it; null for heart rate
 *   and while it is still out
 */
data class StreamDropout(
    val stream: String,
    val reason: String,
    val fromMonoNs: Long,
    val toMonoNs: Long? = null,
    val fromTNs: Long? = null,
    val toTNs: Long? = null,
)

/**
 * Where counting a segment's dropouts stands at one of its lines: how many have begun, which streams
 * have delivered a frame, which are out in the dropout going on, when the segment started, from
 * which a stream that has not delivered is waited for, each waveform stream's sample period, by which
 * a hole before one of its frames is told, the run of holes counted last, which a later hole can
 * join, and where each stream taken out by the connection or its own failure went out. It is all
 * that a reader starting part-way through the file needs to count on from there, and it changes only
 * as a dropout begins or ends, as a stream goes out or comes back, at each stream's first frame, at a
 * hole and at the header, so a map of the file can note it at each change.
 */
data class DropoutState(
    val count: Int = 0,
    val delivered: Set<String> = emptySet(),
    /** The streams out: those in [open], and those waited for [MISSING_AFTER_NS] or more since [startNs]. */
    val out: Set<String> = emptySet(),
    /** The segment's start, on the device's monotonic clock; null before its header is read. */
    val startNs: Long? = null,
    /** Each waveform stream's sample period, in ns, learned from its frames ([FrameHoles.periodAfter]). */
    val periodsNs: Map<String, Long> = emptyMap(),
    /** The run of holes counted last, until a stream goes out after it; null for none. */
    val holes: HoleRun? = null,
    /** The dropout of each stream the connection or its own failure took out, by stream, in the order they went out. */
    val open: Map<String, StreamDropout> = emptyMap(),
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

    /**
     * This state with its times on the device's monotonic clock moved by [ns], as a reader of an earlier
     * segment reads its lines moved onto the clock it plays them on: the segment's start, from which a
     * first frame is waited for, where each stream out went out, and where the run of holes counted last
     * lies. The sensor's times stay as it sent them.
     */
    fun shiftedBy(ns: Long): DropoutState = if (ns == 0L) {
        this
    } else {
        copy(
            startNs = startNs?.plus(ns),
            holes = holes?.let { it.copy(offsetNs = it.offsetNs + ns, foundNs = it.foundNs + ns, notBeforeNs = it.notBeforeNs?.plus(ns)) },
            open = open.mapValues { (_, dropout) -> dropout.copy(fromMonoNs = dropout.fromMonoNs + ns) },
        )
    }
}

/**
 * Finds a segment's dropouts as its lines are read in order, from its events and frames alone, and
 * counts them (decisions `0064` and `0127`): the connection lost, or a stream failed, while the app
 * went on capturing, a wait for a stream's first frame, and whole frames the sensor lost while
 * connected. The one place they are worked out, for every schema, for the count the monitor, the
 * notification and Main's card show, for what a finished recording lost, for the timeline, and for
 * where the monitor breaks a waveform or the heart rate. The `dropout` records capture wrote until
 * schema 4.0 are not read (`RawLine.Retired`): they said what this finds.
 *
 * A `disconnected` event takes out every stream that has delivered a frame in the segment, and a
 * `stream_error` its own stream if that has, each from its last frame, unless it is out already; the
 * stream's next frame brings it back ([StreamDropout]). A dropout begins as the first stream goes out
 * and ends as the last comes back, so one disconnection is one dropout however many streams it took
 * and in whichever order the SDK reported them: in `raw-reference/2.1/20261130T160236Z-f075.jsonl` ECG
 * and motion failed 23 ms before the disconnection the first time and after it the second. A dropout
 * is counted as it begins, so the count moves at the disconnection rather than once the streams
 * resume, and one still going on is in it; a segment that ends with a stream out ends inside it.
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
 * one's end ([HoleRun]); a hole while a stream is out is part of the dropout going on; and the hole
 * before the frame that brings its stream back, which the SDK can spread back over the dropout, is
 * part of that one.
 *
 * The time a dropout lost runs from the last frame before it of the first stream to go out, or the
 * segment's start for a stream waited for, to the first frame after it of the last to come back, so
 * streams out together are counted once, and one still going on runs to whatever time [lostNs] is
 * asked for. One that would start before the one before it ended starts at that end, so no time is lost
 * twice. A stream that falls silent while connected is not a dropout (decision `0028`) until it
 * is taken for missing and the sensor is connected again for it (decisions `0057` and `0080`), whose
 * `stream_error` takes it out from its last frame, so that silence is part of the dropout it begins. A
 * silence that ends by itself is not counted here.
 *
 * Not thread-safe: one reader feeds it.
 *
 * @param onEnded told where each dropout ran, from and to, once it has ended, as the timeline draws
 *   it; not told of one going on where reading started that no stream back from it has placed. A run of
 *   holes is told again, over all of it, each time a hole joins it.
 * @param onStreamBack told of each stream's dropout, with both its ends, as the frame that brings the
 *   stream back is read
 */
class DropoutTracker(
    private val onEnded: (fromNs: Long, toNs: Long) -> Unit = { _, _ -> },
    private val onStreamBack: (StreamDropout) -> Unit = {},
) {

    /** Where counting stands; see [DropoutState]. */
    var state: DropoutState = DropoutState()
        private set

    /** When each stream's last frame was received, and the sensor time of its last sample, if it has any. */
    private val lastFrames = HashMap<String, LastFrame>()

    private data class LastFrame(val monoNs: Long, val lastTNs: Long?)

    /**
     * When the dropout going on began, on the device's monotonic clock: the last frame before it of
     * the first stream to go out. Null while none is going on, and for one going on where reading
     * started, until a stream out in it comes back, whose dropout says where it went out.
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
        lastFrames.clear()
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
                RawEvents.DISCONNECTED -> takeOut(state.delivered, RawEvents.DISCONNECTED, record.monoNs)
                RawEvents.STREAM_ERROR -> record.stream?.takeIf { it in state.delivered }?.let { takeOut(setOf(it), RawEvents.STREAM_ERROR, record.monoNs) }
                    ?: false
                else -> false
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
        val dropout = state.open[stream]
        val cameBack = comeBack(stream, fromNs = dropout?.fromMonoNs, toNs = monoNs)
        dropout?.let { onStreamBack(it.copy(toMonoNs = monoNs, toTNs = stamps?.firstTNs)) }
        val periodNs = state.periodsNs[stream]
        val holed = stamps != null && !cameBack && hole(stream, monoNs, stamps, periodNs)
        val learnedNs = FrameHoles.periodAfter(periodNs, stamps, lastFrames[stream]?.lastTNs)?.takeIf { it != periodNs }
        learnedNs?.let { state = state.copy(periodsNs = state.periodsNs + (stream to it)) }
        lastFrames[stream] = LastFrame(monoNs, stamps?.lastTNs)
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
        // From the last frame before it, as a stream's dropout is placed; where reading started after
        // that frame, from this one, its receive time less its own timestamp.
        val placedNs = lastFrames[stream]?.monoNs ?: (monoNs - (stamps.lastTNs - hole.fromTNs))
        if (state.out.isNotEmpty()) {
            val toNs = placedNs + (hole.toTNs - hole.fromTNs)
            outSinceNs = notBeforeTheLast(minOf(outSinceNs ?: placedNs, placedNs))
            backByNs = maxOf(backByNs ?: toNs, toNs)
            return false
        }
        // The run it joins, if any; else it begins one, after the dropout that ended last.
        val joined = state.holes?.takeIf { it.takes(hole, monoNs) }
        val run = joined?.with(hole, monoNs)
            ?: HoleRun(hole.fromTNs, hole.toTNs, offsetNs = notBeforeTheLast(placedNs) - hole.fromTNs, foundNs = monoNs, notBeforeNs = endedNs)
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

    /**
     * Takes [streams] out, those not out already, each in a dropout of its own for [reason] from its
     * last frame, or, where reading started after that frame, from [atNs], the event's time.
     */
    private fun takeOut(streams: Set<String>, reason: String, atNs: Long): Boolean {
        val going = streams - state.out
        if (going.isEmpty()) return false
        val opened = going.associateWith { stream ->
            val last = lastFrames[stream]
            StreamDropout(stream, reason, fromMonoNs = last?.monoNs ?: atNs, fromTNs = last?.lastTNs)
        }
        state = state.copy(open = state.open + opened)
        return goOut(going) { opened.getValue(it).fromMonoNs }
    }

    /** Puts [streams] out, each from [sinceOf] it, beginning a dropout if none is going on. */
    private fun goOut(streams: Set<String>, sinceOf: (String) -> Long): Boolean {
        val going = streams - state.out
        if (going.isEmpty()) return false
        val sinceNs = notBeforeTheLast(going.minOf(sinceOf))
        if (state.out.isEmpty()) {
            // A run of holes never reaches across a stream gone out, over which the sensor's clock can go back.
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
     * [ns], or the end of the dropout that ended last if that is later: where a dropout reaches back over
     * the one before it, as a run of holes placed from the frame before it can, or a disconnection from
     * a stream that came back early and has not delivered since, the time they share is lost once, and
     * the timeline, which joins them, draws as long as was counted.
     */
    private fun notBeforeTheLast(ns: Long): Long = maxOf(ns, endedNs ?: ns)

    /**
     * Brings [stream] back at [toNs], if it is out, from its dropout's start, [fromNs], where it has one
     * of its own: which places a dropout going on where reading started, as no stream gone out since did.
     */
    private fun comeBack(stream: String, fromNs: Long?, toNs: Long): Boolean {
        if (stream !in state.out) return false
        state = state.copy(out = state.out - stream, open = state.open - stream)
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
 * Each stream's dropouts in a segment's [records], read in order from its header, as [DropoutTracker]
 * finds them: [ended], in the order their streams came back, and [open], those still out after the last
 * record, in the order they went out, as capture listed them in the `end` record until schema 4.0.
 */
data class StreamDropouts(val ended: List<StreamDropout>, val open: List<StreamDropout>)

/** The [StreamDropouts] in [records], a segment's from its header, by [DropoutTracker]. */
fun streamDropoutsIn(records: Sequence<RawRecord>): StreamDropouts {
    val ended = mutableListOf<StreamDropout>()
    val tracker = DropoutTracker(onStreamBack = { ended += it })
    records.forEach { tracker.accept(it) }
    return StreamDropouts(ended, tracker.state.open.values.toList())
}

/** The latest time this record holds on the device's monotonic clock: a header's start, or when it was received. */
internal fun RawRecord.latestNs(): Long? = if (this is HeaderRecord) start.monoNs else receivedAt()?.monoNs
