package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

/**
 * A segment of a recording, as [RecordingPlayer] reads it: [shiftNs] places its times on the
 * recording's clock (see [clockShiftNs]), on which it starts at [startNs]; [timeline] maps those
 * times to places in [file]; and [growing] says whether it is still being written, as the running
 * recording's last segment is, or ends where its file does.
 */
class PlayedSegment(val file: File, val shiftNs: Long, val startNs: Long, val timeline: CaptureTimeline, val growing: Boolean)

/** This segment, which is no longer being written, as the player reads it. */
fun EarlierSegment.played(): PlayedSegment = PlayedSegment(file, shiftNs, startNs, timeline, growing = false)

/**
 * A recording as [RecordingPlayer] plays it: its [segments], oldest first, all on the clock that
 * [header]'s start is on, and where its timeline starts, which is before the first of [segments] when
 * the recording's own first segment could not be read.
 */
class PlayedRecording(val header: HeaderRecord, val startNs: Long, val segments: List<PlayedSegment>)

/**
 * Plays a recording's past from its raw files: the running recording's, rewound, and a finished
 * one's. It keeps the playhead ([playback]), which the controls move, and reads the files up to it
 * ([replay]), so what is drawn is exactly what had been received by then.
 *
 * Each read starts from a mark noted when the segment was read from its first line
 * ([CaptureTimeline]), with the state as it stood there, so jumping back does not mean reading the
 * file from its start, and it crosses from each segment into the next.
 *
 * Plain Kotlin, given its clock and dispatcher, so tests can play a recording without waiting for
 * it. Not thread-safe: [run] and the controls are called on one thread, the main thread in the app.
 *
 * @param recording what there is to play, asked for at each read and each move of the playhead,
 *   since the running recording's earlier segments take a moment to be read; null while there is
 *   nothing to play
 * @param sweepsKept how many sweeps of waveform the chart needs (see [mostWaveformRows])
 * @param nowNs the real time, which moves the playhead; for the running recording, also where live is
 * @param dispatcher where the files are read and decoded
 * @param onReadError told why reading stopped, if a file could not be read
 * @param onPassedOver told, on [dispatcher], of a segment that could not be read to its end
 */
class RecordingPlayer(
    private val recording: () -> PlayedRecording?,
    private val sweepsKept: Flow<Int>,
    private val nowNs: () -> Long,
    private val dispatcher: CoroutineDispatcher,
    private val onReadError: (IOException) -> Unit,
    private val onPassedOver: (File, IOException) -> Unit,
) {
    private val mutablePlayback = MutableStateFlow<Playback>(Playback.Live)

    /** The playhead: where it is, and whether and how fast it is moving. */
    val playback: StateFlow<Playback> = mutablePlayback.asStateFlow()

    private val mutableReplay = MutableStateFlow(MonitorSnapshot.EMPTY)

    /** In the past: everything, as of the playhead. */
    val replay: StateFlow<MonitorSnapshot> = mutableReplay.asStateFlow()

    private val mutableReplayReady = MutableStateFlow(false)

    /**
     * Whether [replay] holds the moment shown. Not yet, just after leaving live: the past is still
     * being read up to the playhead, and the live readings still hold that moment, so the screen
     * draws those until then rather than nothing.
     */
    val replayReady: StateFlow<Boolean> = mutableReplayReady.asStateFlow()

    /** Changes whenever the past has to be read from somewhere else: a jump, leaving live, or another recording. */
    private val restarts = MutableStateFlow(0)

    /** The playback before the current drag began, or null when not dragging. */
    private var beforeScrub: Playback? = null

    /** The moment under the finger while the timeline is dragged. */
    private val scrubTarget = MutableStateFlow<Long?>(null)

    /** Where a finished recording ends; null for the running one, which is the only one that has a live. */
    private val endNs: Long? get() = (mutablePlayback.value as? Playback.Past)?.endNs

    /** Plays what [recording] describes from now on, at [playback], letting go of what was read before. */
    fun open(playback: Playback) {
        mutableReplay.value = MonitorSnapshot.EMPTY
        mutableReplayReady.value = false
        mutablePlayback.value = playback
        restarts.value++
    }

    /** Reads the past up to the playhead, and keeps the playhead within the recording, until cancelled. */
    suspend fun run(): Unit = coroutineScope {
        launch {
            restarts.collectLatest {
                if (beforeScrub == null) {
                    if (mutablePlayback.value is Playback.Past) play()
                } else {
                    // Collecting a StateFlow skips the values set while a read was running, so
                    // each read finishes and the newest moment under the finger is always read next.
                    scrubTarget.filterNotNull().collect { showMoment(it) }
                }
            }
        }
        // Faster-than-live playback that has caught up becomes live; a finished recording played to
        // its end pauses there.
        while (true) {
            val current = mutablePlayback.value
            val next = current.caughtUp(nowNs())
            if (next != current) {
                if (next is Playback.Live) goLive() else mutablePlayback.value = next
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
            // Live stays on screen until the first moment has been read; the past holds still.
            if (before is Playback.Past) mutablePlayback.value = before.pausedAt(before.positionNs(now), now)
            restarts.value++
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
        mutablePlayback.value = base.seek(targetNs, start, now)
        restarts.value++
    }

    /** Moves the playhead [byNs] from where it is, back if negative; see [Playback.jump]. */
    fun jump(byNs: Long) {
        val start = recording()?.startNs ?: return
        val before = mutablePlayback.value
        mutablePlayback.value = before.jump(byNs, start, nowNs())
        if (before is Playback.Live) leaveLive() else restarts.value++
    }

    fun setSpeed(speed: Float) {
        // A finished recording plays only once its segments have been read.
        if (endNs != null && recording() == null) return
        val before = mutablePlayback.value
        mutablePlayback.value = before.withSpeed(speed, nowNs())
        if (before is Playback.Live && mutablePlayback.value is Playback.Past) leaveLive()
    }

    fun togglePause() {
        if (endNs != null && recording() == null) return
        val before = mutablePlayback.value
        mutablePlayback.value = before.togglePause(nowNs())
        if (before is Playback.Live) leaveLive()
    }

    /** Back to live; a finished recording has none. */
    fun goLive() {
        if (endNs != null) return
        mutablePlayback.value = Playback.Live
        restarts.value++
    }

    /** Starts reading the past, with the live readings on screen until that reaches the playhead. */
    private fun leaveLive() {
        mutableReplayReady.value = false
        restarts.value++
    }

    /**
     * Reads the past from a little before the playhead and keeps pace with it: a line is taken
     * only once the playhead has reached the time it was received, so the model holds exactly what
     * had arrived by then. Lines up to the playhead are taken at once, and published together.
     */
    private suspend fun play() {
        val sweeps = sweepsKept.first()
        val from = readFrom(mutablePlayback.value.positionNs(nowNs()) - REPLAY_LEAD_NS * sweeps, sweeps) ?: return
        val model = from.model
        // Nothing is published until the read reaches the playhead: the screen keeps what it shows.
        reportingReadErrors {
            linesFrom(from).collect { line ->
                val time = (line as? RawLine.Record)?.record?.timeMonoNs()
                if (time != null && time > mutablePlayback.value.positionNs(nowNs())) {
                    mutableReplay.value = model.snapshot()
                    mutableReplayReady.value = true
                    awaitPlayhead(time)
                }
                model.accept(line)
            }
            mutableReplay.value = model.snapshot()
            mutableReplayReady.value = true
        }
    }

    /**
     * Reads the [SCRUB_LEAD_NS] up to [targetNs], then shows it: the screen and the paused
     * playhead move there together, so what is drawn always matches the moment it is drawn at.
     */
    private suspend fun showMoment(targetNs: Long) {
        val sweeps = sweepsKept.first()
        val from = readFrom(targetNs - SCRUB_LEAD_NS * sweeps, sweeps) ?: return
        reportingReadErrors {
            linesFrom(from)
                .takeWhile { line -> ((line as? RawLine.Record)?.record?.timeMonoNs() ?: Long.MIN_VALUE) <= targetNs }
                .collect { line -> from.model.accept(line) }
            // A drag that ended while this read ran has already set where the playhead goes.
            if (beforeScrub == null) return@reportingReadErrors
            mutableReplay.value = from.model.snapshot()
            mutableReplayReady.value = true
            mutablePlayback.value = mutablePlayback.value.pausedAt(targetNs, nowNs())
        }
    }

    /** Where a read starts: the segment holding the moment, the place in it, and a model as things stood there. */
    private class ReadStart(val model: MonitorModel, val segments: List<PlayedSegment>, val index: Int, val start: RawReader.Start)

    /**
     * Where to read from to have [fromNs] onwards: the last mark noted at or before it in the segment
     * that holds it, with the state as it stood there. A moment between two segments reads from the
     * end of the earlier one.
     */
    private fun readFrom(fromNs: Long, sweeps: Int): ReadStart? {
        val played = recording()?.takeIf { it.segments.isNotEmpty() } ?: return null
        val index = played.segments.indexOfLast { it.startNs <= fromNs }.coerceAtLeast(0)
        val segment = played.segments[index]
        val mark = segment.timeline.markAtOrBefore(fromNs)
        val model = MonitorModel(MonitorModel.DEFAULT_KEEP_NS * sweeps)
        model.setHeader(played.header)
        model.startFrom(if (mark == null) CaptureStateAt.INITIAL else segment.timeline.stateAt(mark.monoNs - 1))
        return ReadStart(model, played.segments, index, if (mark == null) RawReader.Start.Beginning else RawReader.Start.At(mark.offset))
    }

    /**
     * The recording's lines from [from]: through each segment to its end and on into the next, the
     * interruption between them passing with no lines, so it shows as a gap and is never joined; a
     * growing segment never ends. A segment no longer being written that cannot be read, or stops
     * being readable, is left where it stops and reading goes on into the next: the time it would
     * have filled shows as a gap, and its trend rows count it as not read (see [readEarlierTrends]).
     */
    private fun linesFrom(from: ReadStart): Flow<RawLine> = flow {
        for (i in from.index until from.segments.size) {
            val segment = from.segments[i]
            val start = if (i == from.index) from.start else RawReader.Start.Beginning
            if (segment.growing) {
                RawReader(segment.file).follow(start, dispatcher = dispatcher).collect { line -> emit(line.decoded) }
            } else {
                earlierLines(segment.file, (start as? RawReader.Start.At)?.offset ?: 0L, segment.shiftNs)
                    .catch { e -> if (e is IOException) onPassedOver(segment.file, e) else throw e }
                    .collect { emit(it) }
            }
        }
    }.flowOn(dispatcher)

    private suspend fun reportingReadErrors(read: suspend () -> Unit) {
        try {
            read()
        } catch (e: IOException) {
            onReadError(e)
        }
    }

    /** Waits until the playhead reaches [timeNs]: sleeping for as long as that takes at the playing speed. */
    private suspend fun awaitPlayhead(timeNs: Long) {
        while (true) {
            val playback = mutablePlayback.value
            val position = playback.positionNs(nowNs())
            if (playback is Playback.Live || position >= timeNs) return
            val waitMs = if (playback.paused) MAX_WAIT_MS else ((timeNs - position) / playback.speed / 1e6).toLong()
            delay(waitMs.coerceIn(1, MAX_WAIT_MS).milliseconds)
        }
    }

    private companion object {
        /** How far before the playhead the past is read from: what the model keeps, so a sweep fills. */
        const val REPLAY_LEAD_NS = MonitorModel.DEFAULT_KEEP_NS

        /** While dragging: about one sweep across a device at the slower speeds, so each step reads little. */
        const val SCRUB_LEAD_NS = 10_000_000_000L

        const val MAX_WAIT_MS = 50L
        const val CATCH_UP_CHECK_MS = 200L
    }
}

/**
 * The beats the beep should sound while the monitor shows the past, moved from the recording's
 * clock onto the real one at the playing speed: null at live, when the beep follows the live
 * reading, and none while paused or faster than [MAX_BEEP_SPEED]. Faster than that, beats come
 * close enough together that 80 ms beeps would run into one tone.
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
