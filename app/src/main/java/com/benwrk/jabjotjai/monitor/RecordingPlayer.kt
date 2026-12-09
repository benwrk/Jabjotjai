package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.timeMonoNs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

/**
 * A segment of a recording, as [RecordingPlayer] reads it: [shiftNs] places its times on the
 * recording's clock (see [com.benwrk.jabjotjai.raw.clockShiftNs]), on which it starts at [startNs]; [timeline] maps those
 * times to places in [file]; and [endNs] is its last line, on the same clock, or null while it is still
 * being written, as the running recording's last segment is. [dropoutsBefore] is how many dropouts the
 * recording's segments before it had, so the count shown runs across the whole recording (decision
 * `0064`).
 */
class PlayedSegment(
    val file: File,
    val shiftNs: Long,
    val startNs: Long,
    val timeline: CaptureTimeline,
    val endNs: Long?,
    val dropoutsBefore: Int = 0,
) {
    /** Whether it is still being written, so never ends, rather than ending where its file does. */
    val growing: Boolean get() = endNs == null
}

/** This segment, which is no longer being written, as the player reads it, after [dropoutsBefore] dropouts in the segments before it. */
fun EarlierSegment.played(dropoutsBefore: Int): PlayedSegment = PlayedSegment(file, shiftNs, startNs, timeline, endNs, dropoutsBefore)

/**
 * These segments, oldest first, as the player reads them, none still being written: each after the
 * dropouts of those before it, counted on from [dropoutsBefore] in segments earlier still, so the
 * count shown runs across the whole recording (decision `0064`).
 */
fun List<EarlierSegment>.played(dropoutsBefore: Int = 0): List<PlayedSegment> {
    var counted = dropoutsBefore
    return map { segment -> segment.played(counted).also { counted += segment.dropouts } }
}

/**
 * A recording as [RecordingPlayer] plays it: its [segments], oldest first, all on the clock that
 * [header]'s start is on, and where its timeline starts, which is before the first of [segments] when
 * the recording's own first segment could not be read.
 */
class PlayedRecording(val header: HeaderRecord, val startNs: Long, val segments: List<PlayedSegment>)

/**
 * What the monitor shows: the moment [playback] is at, drawn from [past], everything received by
 * then, or from the live readings while that is null. The two change together, so one moment's
 * readings are never drawn at another.
 *
 * @param replaced how many times the playhead has landed somewhere else, replacing what the screen
 *   shows all at once: a drag let go, a jump, a tap on the timeline, going back to live, and a finished
 *   recording opened. It changes with the first content shown there, so the scales fit that (see
 *   [ViewReplacements]); playing on, pausing, another speed and catching up with live leave it.
 * @param scrubbing the timeline is being dragged, and what is shown is the moment under the finger,
 *   at which the waveforms' gain stays as it was (decision `0118`); it stays so until the moment let go
 *   at is shown
 */
data class Shown(val playback: Playback, val past: MonitorSnapshot?, val replaced: Int = 0, val scrubbing: Boolean = false)

/**
 * Plays a recording's past from its raw files: the running recording's, rewound, and a finished
 * one's. It keeps the playhead ([playback]), which the controls move, and reads the files up to it,
 * so what is shown is exactly what had been received by then ([shown]).
 *
 * Each read starts from a mark noted when the segment was read from its first line
 * ([CaptureTimeline]), with the state as it stood there, so jumping back does not mean reading the
 * file from its start, and it crosses from each segment into the next.
 *
 * Plain Kotlin, given its clock and dispatcher, so tests can play a recording without waiting for
 * it. Not thread-safe: [run] and the controls are called on one thread, the main thread in the app,
 * and only the reading runs elsewhere, on [dispatcher].
 *
 * @param recording what there is to play, asked for at each read and each move of the playhead,
 *   since the running recording's earlier segments take a moment to be read; null while there is
 *   nothing to play
 * @param history how much waveform the chart needs read; read again when it changes, as when a trace
 *   takes more rows
 * @param nowNs the real time, which moves the playhead; for the running recording, also where live is.
 *   Read on [dispatcher] too.
 * @param dispatcher where the files are read and decoded, their lines taken in, and what is shown
 *   copied out, so the thread that runs the player only shows it
 * @param onReadError told, on [dispatcher], why reading stopped, if a file could not be read
 * @param onPassedOver told, on [dispatcher], of a segment that could not be read to its end
 */
class RecordingPlayer(
    private val recording: () -> PlayedRecording?,
    private val history: Flow<ChartHistory>,
    private val nowNs: () -> Long,
    private val dispatcher: CoroutineDispatcher,
    private val onReadError: (IOException) -> Unit,
    private val onPassedOver: (File, IOException) -> Unit,
) {
    private val mutablePlayback = MutableStateFlow<Playback>(Playback.Live)

    /** The playhead as the controls have set it: where it is, and whether and how fast it is moving. */
    val playback: StateFlow<Playback> = mutablePlayback.asStateFlow()

    private val mutableShown = MutableStateFlow(Shown(Playback.Live, past = null))

    /** What is on the screen, which after a jump is the moment before it until the one jumped to has been read. */
    val shown: StateFlow<Shown> = mutableShown.asStateFlow()

    /** Whether the screen holds still at an earlier moment, until the one the playhead is at has been read. */
    private var holding = false

    /** Whether the past next shown replaces what the screen shows all at once (see [Shown.replaced]). */
    private var replacing = false

    /** Changes whenever the past has to be read from somewhere else: a jump, leaving live, or another recording. */
    private val restarts = MutableStateFlow(0)

    /** The playback before the current drag began, or null when not dragging. */
    private var beforeScrub: Playback? = null

    /** The moment under the finger while the timeline is dragged. */
    private val scrubTarget = MutableStateFlow<Long?>(null)

    /** Where a finished recording ends; null for the running one, which is the only one that has a live. */
    private val endNs: Long? get() = (mutablePlayback.value as? Playback.Past)?.endNs

    /**
     * Plays what [recording] describes from now on, at [playback], letting go of what was read before.
     * The past it opens at replaces the screen's content once it is shown; live is the running segment's
     * own, which starts as it starts.
     */
    fun open(playback: Playback) {
        beforeScrub = null
        scrubTarget.value = null
        holding = false
        replacing = playback is Playback.Past
        mutablePlayback.value = playback
        mutableShown.value = Shown(playback, if (playback is Playback.Live) null else MonitorSnapshot.EMPTY, mutableShown.value.replaced)
        restarts.value++
    }

    /**
     * Reads the past up to the playhead, and keeps the playhead within the recording, until cancelled,
     * as when the monitor leaves the screen. The playhead moves on all the same. Run again, this reads
     * the moment it has come to, and until then the screen holds still at the last one read.
     */
    suspend fun run() {
        try {
            readToPlayhead()
        } finally {
            holdStill()
        }
    }

    private suspend fun readToPlayhead(): Unit = coroutineScope {
        launch {
            combine(restarts, history, ::Pair).collectLatest { (restart, history) ->
                if (beforeScrub == null) {
                    if (mutablePlayback.value is Playback.Past) play(restart, history)
                } else {
                    // Collecting a StateFlow skips the values set while a read was running, so
                    // each read finishes and the newest moment under the finger is always read next.
                    scrubTarget.filterNotNull().collect { showMoment(it, restart, history) }
                }
            }
        }
        // Faster-than-live playback that has caught up becomes live; a finished recording played to
        // its end pauses there. Within a second of live, the screen goes on rather than being replaced.
        while (true) {
            val current = mutablePlayback.value
            val next = current.caughtUp(nowNs())
            if (next != current) {
                if (next is Playback.Live) jumpTo(Playback.Live, replaces = false) else carryOn(next)
            }
            delay(CATCH_UP_CHECK_MS.milliseconds)
        }
    }

    /**
     * Shows [targetNs] while the timeline is being dragged, paused. The screen moves there once
     * that moment has been read, so it always shows a whole sweep, one read behind the finger;
     * see [showMoment].
     */
    fun scrub(targetNs: Long) {
        val start = recording()?.startNs ?: return
        val now = nowNs()
        if (beforeScrub == null) {
            val before = mutablePlayback.value
            beforeScrub = before
            jumpTo(if (before is Playback.Past) before.pausedAt(before.positionNs(now), now) else before, replaces = false)
            // The drag replaces whatever was to be; the scales keep their step until it is let go.
            replacing = false
            mutableShown.value = mutableShown.value.copy(scrubbing = true)
        }
        scrubTarget.value = targetNs.coerceIn(start, maxOf(start, endNs ?: now))
    }

    /** Ends a drag at [targetNs]: jumps there and plays or stays paused as before the drag began. */
    fun endScrub(targetNs: Long) {
        val before = beforeScrub ?: mutablePlayback.value
        beforeScrub = null
        scrubTarget.value = null
        val start = recording()?.startNs ?: return
        val now = nowNs()
        val base = when (before) {
            Playback.Live -> Playback.Live
            is Playback.Past -> before.copy(anchorNs = targetNs, anchorNowNs = now)
        }
        jumpTo(base.seek(targetNs, start, now), replaces = true)
    }

    /** Moves the playhead [byNs] from where it is, back if negative; see [Playback.jump]. */
    fun jump(byNs: Long) {
        val start = recording()?.startNs ?: return
        jumpTo(mutablePlayback.value.jump(byNs, start, nowNs()), replaces = true)
    }

    fun setSpeed(speed: Float) {
        // A finished recording plays only once its segments have been read.
        if (endNs != null && recording() == null) return
        carryOn(mutablePlayback.value.withSpeed(speed, nowNs()))
    }

    fun togglePause() {
        if (endNs != null && recording() == null) return
        carryOn(mutablePlayback.value.togglePause(nowNs()))
    }

    /** Back to live, as the REPLAY banner and LIVE take it, replacing what the screen shows; a finished recording has none. */
    fun goLive() {
        if (endNs == null) jumpTo(Playback.Live, replaces = true)
    }

    /**
     * Goes on as [playback] from the moment the playhead is at, paused or at another speed, and the
     * screen with it. Leaving live this way, the live readings still hold that moment, so the screen
     * draws those until the past has been read up to it.
     */
    private fun carryOn(playback: Playback) {
        val leavingLive = mutablePlayback.value is Playback.Live && playback is Playback.Past
        mutablePlayback.value = playback
        if (!holding) mutableShown.value = mutableShown.value.copy(playback = playback)
        if (leavingLive) restarts.value++
    }

    /**
     * Moves the playhead to another moment, [playback]'s. Live is shown at once; the past once it
     * has been read, and until then the screen stays as it was: live goes on, and the past holds still.
     * Where it [replaces] what the screen shows, [Shown.replaced] counts it as that moment is shown.
     */
    private fun jumpTo(playback: Playback, replaces: Boolean) {
        mutablePlayback.value = playback
        if (playback is Playback.Live) {
            replacing = false
            mutableShown.value = Shown(playback, past = null, mutableShown.value.replaced + if (replaces) 1 else 0)
        } else if (replaces) {
            replacing = true
        }
        holdStill()
        restarts.value++
    }

    /** Keeps the past on the screen at the moment it has come to until the playhead's has been read; live goes on. */
    private fun holdStill() {
        holding = mutablePlayback.value is Playback.Past
        val now = nowNs()
        val on = mutableShown.value
        if (on.playback is Playback.Past) mutableShown.value = on.copy(playback = on.playback.pausedAt(on.playback.positionNs(now), now))
    }

    /**
     * Shows [past], everything received by the moment [playback] is at, unless the playhead has been
     * moved elsewhere since the read that found it began, at [restart].
     */
    private fun show(past: MonitorSnapshot, restart: Int, playback: Playback = mutablePlayback.value) {
        if (restart != restarts.value) return
        holding = false
        mutablePlayback.value = playback
        val replaced = mutableShown.value.replaced + if (replacing) 1 else 0
        replacing = false
        mutableShown.value = Shown(playback, past, replaced, scrubbing = beforeScrub != null)
    }

    /** Reads the past from a little before the playhead and keeps pace with it, showing each moment as [playing] gives it. */
    private suspend fun play(restart: Int, history: ChartHistory) {
        val from = readFrom(mutablePlayback.value.positionNs(nowNs()) - history.keepNs, history.keepNs) ?: return
        playing(from).collect { past -> show(past, restart) }
    }

    /**
     * Everything received by the playhead, from [from] on, as it moves: a line is taken only once the
     * playhead has reached the time it was received, so the model holds exactly what had arrived by then.
     * Lines up to the playhead are taken at once, and given together.
     *
     * Read, taken in and copied out of the model on [dispatcher], so the thread that shows what this gives,
     * the main thread in the app, does none of it. A moment is copied at most once a frame ([FRAME_NS]):
     * within a frame of the last one given, the next waits for the frame to end, and a line the playhead
     * reaches before then is taken in to be given with it. One the collector has not taken by the time
     * the next is given is passed over.
     */
    private fun playing(from: ReadStart): Flow<MonitorSnapshot> = flow {
        val model = from.model
        // Whether the model holds something not given yet. Nothing is given until the read reaches
        // the playhead: the screen keeps what it shows.
        var unshown = true
        // The real time the frame of the last moment given ends at; null before the first.
        var frameEndsNs: Long? = null
        readingFrom(from).reportingReadErrors().collect { read ->
            val time = ((read as? Read.Line)?.line as? RawLine.Record)?.record?.timeMonoNs()
            val ahead = time != null && time > mutablePlayback.value.positionNs(nowNs())
            if (unshown && (ahead || read is Read.AtEnd)) {
                // Within the frame of the last moment given, a line the playhead reaches before the frame
                // ends is taken in to be given with this one; otherwise this waits for the frame to end.
                val frameEnds = frameEndsNs
                val givenWithNext = frameEnds != null && ahead && awaitPlayhead(time, untilNs = frameEnds)
                if (!givenWithNext) {
                    if (frameEnds != null) awaitRealTime(frameEnds)
                    emit(model.snapshot())
                    frameEndsNs = nowNs() + FRAME_NS
                    unshown = false
                }
            }
            if (ahead) awaitPlayhead(time)
            if (read is Read.Line) {
                read.into(model)
                unshown = true
            }
        }
        if (unshown) emit(model.snapshot())
    }.conflate().flowOn(dispatcher)

    /**
     * Reads what the chart shows up to [targetNs], or as much of it as has been written, then shows
     * it: the screen and the paused playhead move there together, so what is drawn always matches
     * the moment it is drawn at. Read, taken in and copied on [dispatcher], as [playing] is.
     */
    private suspend fun showMoment(targetNs: Long, restart: Int, history: ChartHistory) {
        val from = readFrom(targetNs - history.shownNs, history.keepNs) ?: return
        val past = withContext(dispatcher) {
            readingFrom(from)
                .takeWhile { read -> read is Read.Line && ((read.line as? RawLine.Record)?.record?.timeMonoNs() ?: Long.MIN_VALUE) <= targetNs }
                .reportingReadErrors()
                .collect { read -> if (read is Read.Line) read.into(from.model) }
            from.model.snapshot()
        }
        show(past, restart, mutablePlayback.value.pausedAt(targetNs, nowNs()))
    }

    /** Where a read starts: the segment holding the moment, the place in it, and a model as things stood there. */
    private class ReadStart(val model: MonitorModel, val segments: List<PlayedSegment>, val index: Int, val start: RawReader.Start)

    /**
     * Where to read from to have [fromNs] onwards: the last mark noted at or before it in the segment
     * that holds it, with the state as it stood there. A moment between two segments reads from the
     * end of the earlier one. Null while there is nothing to play.
     */
    private fun readFrom(fromNs: Long, keepNs: Long): ReadStart? {
        val played = recording() ?: return null
        val model = MonitorModel(keepNs)
        model.setHeader(played.header)
        val index = played.segments.indexOfLast { it.startNs <= fromNs }.coerceAtLeast(0)
        val segment = played.segments.getOrNull(index)
        // Where it ends, before any of its lines is read, as from a mark at its last.
        model.segmentEndsAt(segment?.endNs)
        // The segment's own state, after the dropouts of the segments before it.
        val before = CaptureStateAt.INITIAL.copy(dropoutsBefore = segment?.dropoutsBefore ?: 0)
        val timeline = segment?.timeline
        val mark = timeline?.markAtOrBefore(fromNs)
        if (mark == null) {
            model.startFrom(before)
            return ReadStart(model, played.segments, index, RawReader.Start.Beginning)
        }
        model.startFrom(timeline.stateAt(mark.monoNs - 1).copy(dropoutsBefore = before.dropoutsBefore))
        return ReadStart(model, played.segments, index, RawReader.Start.At(mark.offset))
    }

    /** What reading the past comes to next. */
    private sealed interface Read {
        /**
         * A [line] of the segment that ends at [segmentEndNs], or null if it is still being written, whose
         * times were moved by [shiftNs] onto the clock it is read on ([earlierLines]).
         */
        class Line(val line: RawLine, val segmentEndNs: Long?, val shiftNs: Long = 0L) : Read {
            /** Takes it into [model], in its segment. */
            fun into(model: MonitorModel) {
                model.segmentEndsAt(segmentEndNs)
                model.accept(line, shiftNs)
            }
        }

        /** The growing segment has been read as far as it has been written. */
        data object AtEnd : Read
    }

    /**
     * The recording's lines from [from]: through each segment to its end and on into the next, the
     * interruption between them passing with no lines, so it shows as a gap and is never joined; a
     * growing segment never ends. A segment no longer being written that cannot be read, or stops
     * being readable, is left where it stops and reading goes on into the next: the time it would
     * have filled shows as a gap, and its trend rows count it as not read (see [readEarlierTrends]).
     */
    private fun readingFrom(from: ReadStart): Flow<Read> = flow {
        for (i in from.index until from.segments.size) {
            val segment = from.segments[i]
            val start = if (i == from.index) from.start else RawReader.Start.Beginning
            if (segment.growing) {
                RawReader(segment.file).followWithEnds(start, dispatcher = dispatcher).collect { followed ->
                    emit(if (followed is RawReader.Line) Read.Line(followed.decoded, segmentEndNs = null) else Read.AtEnd)
                }
            } else {
                earlierLines(segment.file, (start as? RawReader.Start.At)?.offset ?: 0L, segment.shiftNs)
                    .catch { e -> if (e is IOException) onPassedOver(segment.file, e) else throw e }
                    .collect { emit(Read.Line(it, segment.endNs, segment.shiftNs)) }
            }
        }
    }.flowOn(dispatcher)

    /** These reads, ending where a file could not be read, which [onReadError] is told of, on [dispatcher]. */
    private fun Flow<Read>.reportingReadErrors(): Flow<Read> = catch { e -> if (e is IOException) onReadError(e) else throw e }

    /**
     * Waits until the playhead reaches [timeNs], sleeping for as long as that takes at the playing speed,
     * or until the real time reaches [untilNs], if that comes first. Gives whether the playhead reached it.
     */
    private suspend fun awaitPlayhead(timeNs: Long, untilNs: Long = Long.MAX_VALUE): Boolean {
        while (true) {
            val playback = mutablePlayback.value
            val now = nowNs()
            val position = playback.positionNs(now)
            if (playback is Playback.Live || position >= timeNs) return true
            if (now >= untilNs) return false
            val waitMs = if (playback.paused) MAX_WAIT_MS else ((timeNs - position) / playback.speed / 1e6).toLong()
            delay(minOf(waitMs, ceilMs(untilNs - now)).coerceIn(1, MAX_WAIT_MS).milliseconds)
        }
    }

    /** Waits until the real time reaches [timeNs]. */
    private suspend fun awaitRealTime(timeNs: Long) {
        val waitNs = timeNs - nowNs()
        if (waitNs > 0) delay(ceilMs(waitNs).milliseconds)
    }

    /** [ns], which is positive, in whole milliseconds, rounded up, so a wait of that long has not ended early. */
    private fun ceilMs(ns: Long): Long = ns / 1_000_000 + if (ns % 1_000_000 != 0L) 1 else 0

    private companion object {
        const val MAX_WAIT_MS = 50L
        const val CATCH_UP_CHECK_MS = 200L

        /**
         * The least real time between two moments of the past copied for the screen: a frame at 60 Hz.
         * At 8× the past brings a line every 15 ms or so, most of which a moment copied for each would
         * have the screen never draw. One that draws more often draws a moment again, which copies nothing.
         */
        const val FRAME_NS = 16_666_667L
    }
}

/**
 * The beats the beep should sound while the monitor shows the past, moved from the recording's
 * clock onto the real one at the playing speed: null at live, when the beep follows the live
 * reading, and none while paused or faster than [MAX_BEEP_SPEED], when it is silent (see
 * [pastInFront]). Faster than that, beats come close enough together that 80 ms beeps would run into
 * one tone.
 */
fun replayBeatsOnRealClock(beats: List<Long>, playback: Playback): List<Long>? = when (playback) {
    Playback.Live -> null
    is Playback.Past ->
        if (playback.paused || playback.speed > MAX_BEEP_SPEED) {
            emptyList()
        } else {
            beats.map { playback.anchorNowNs + ((it - playback.anchorNs) / playback.speed.toDouble()).toLong() }
        }
}

/** The fastest playback the beep sounds at. */
const val MAX_BEEP_SPEED = 2f
