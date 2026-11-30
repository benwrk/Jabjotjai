package com.benwrk.jabjotjai.monitor

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.LiveReading
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.UnreadableRawFileException
import com.benwrk.jabjotjai.recordings.Recording
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

/**
 * A finished recording being viewed: its timeline runs from [startNs], its first segment's start,
 * to [endNs], its last line, both on its last segment's clock, which every segment is placed on
 * (see [clockShiftNs]); [read] is how far reading its segments has got, and once read, what was
 * read (see [readRecordingTrends]).
 */
data class Viewing(val recording: Recording, val startNs: Long, val endNs: Long, val read: EarlierTrends)

/**
 * Feeds the monitor screen from raw files. It never receives data from the capture service
 * directly: the file is the only source (`AGENTS.md`, "Live is a reader tailing the raw file").
 *
 * One instance shows the running recording: the activity's default view model. At live, the
 * waveforms come from its own tail of the running segment's file, which starts near the end of the
 * file so a sweep fills at once, and everything that depends on the whole file (connection, heart
 * rate, battery, gaps, beats) comes from [Capture.live], read from the first line by the capture
 * service.
 *
 * Another, made by [VIEWER_FACTORY], plays back a finished recording given to [view]
 * (`docs/spec.md` 0.8 item 11): it reads every segment first, then shows it from its start, paused,
 * and is never live. It does not touch the capture or the beep, so the running recording, if there
 * is one, carries on as before.
 *
 * In the past, everything comes from a second reader, [replay], that starts a little before the
 * moment shown and reads on only as fast as the playhead moves, so it holds exactly what had been
 * received by then. It starts from a mark noted when the segment was read from its first line
 * ([CaptureTimeline]), with the state as it stood there, so jumping back does not mean reading the
 * file from its start.
 */
class MonitorViewModel private constructor(application: Application, private val viewer: Boolean) : AndroidViewModel(application) {

    /** The running recording's monitor. The default factory makes the activity's view model with this constructor. */
    constructor(application: Application) : this(application, viewer = false)

    /** What is shown: the running recording's segment in [Running.file], or a finished recording. */
    private sealed interface Source {
        data class Running(val file: File) : Source
        data class Finished(val recording: Recording) : Source
    }

    private val mutableViewing = MutableStateFlow<Viewing?>(null)

    /** The finished recording this view model plays back, if it is the viewer's; always null for the running recording's. */
    val viewing: StateFlow<Viewing?> = mutableViewing.asStateFlow()

    private val source: Flow<Source?> =
        if (viewer) {
            mutableViewing.map { viewing -> viewing?.recording?.let { Source.Finished(it) } }.distinctUntilChanged()
        } else {
            Capture.state.map { state -> (state as? CaptureState.Running)?.file?.let { Source.Running(it) } }.distinctUntilChanged()
        }

    private val mutableSnapshot = MutableStateFlow(MonitorSnapshot.EMPTY)

    /** The live waveforms and their timing; read the rest from [live]. */
    val snapshot: StateFlow<MonitorSnapshot> = mutableSnapshot.asStateFlow()

    /**
     * The running segment as the capture service's reader has read it from its first line. A
     * finished recording has no such reading, since its history is in [earlierTrends]: for it this
     * holds only its last segment's header, which places its times on the wall clock.
     */
    val live: StateFlow<LiveReading> =
        if (viewer) {
            mutableViewing.map { viewing -> LiveReading(MonitorSnapshot.EMPTY.copy(header = viewing?.recording?.segments?.last()?.header), readError = null) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, LiveReading.EMPTY)
        } else {
            Capture.live
        }

    /**
     * The heart-rate and RR history of the segments the running one continues, read by the capture
     * service; for a finished recording, of all its segments, read here.
     */
    val earlierTrends: StateFlow<EarlierTrends> =
        if (viewer) {
            mutableViewing.map { it?.read ?: EarlierTrends.None }.stateIn(viewModelScope, SharingStarted.Eagerly, EarlierTrends.None)
        } else {
            Capture.earlierTrends
        }

    private val mutableReplay = MutableStateFlow(MonitorSnapshot.EMPTY)

    /** In the past: everything, as of the playhead. */
    val replay: StateFlow<MonitorSnapshot> = mutableReplay.asStateFlow()

    private val mutableReplayReady = MutableStateFlow(false)

    /**
     * Whether [replay] holds the moment shown. Not yet, just after leaving live: the past reader is
     * still reading up to the playhead, and the live readings still hold that moment, so the screen
     * draws those until then rather than nothing.
     */
    val replayReady: StateFlow<Boolean> = mutableReplayReady.asStateFlow()

    private val mutablePlayback = MutableStateFlow<Playback>(Playback.Live)
    val playback: StateFlow<Playback> = mutablePlayback.asStateFlow()

    /** Changes whenever the past reader has to start again: a jump, leaving live, or a finished recording's segments read. */
    private val replayStart = MutableStateFlow(0)

    private val mutableReadError = MutableStateFlow<String?>(null)
    val readError: StateFlow<String?> = mutableReadError.asStateFlow()

    val displaySettings: StateFlow<DisplaySettings> = DisplaySettingsStore.settings

    /**
     * How many sweeps of history the chart needs: as many as its waveform trace of the most rows is
     * folded across. The model keeps, and the readers read, [MonitorModel.DEFAULT_KEEP_NS] for each,
     * which holds a whole sweep even at the slowest speed.
     */
    private val sweepsKept = DisplaySettingsStore.settings.map { mostWaveformRows(it.traces) }.distinctUntilChanged()

    /** The playback before the current drag began, or null when not dragging. */
    private var beforeScrub: Playback? = null

    /** The moment under the finger while the timeline is dragged. */
    private val scrubTarget = MutableStateFlow<Long?>(null)

    fun updateDisplaySettings(change: (DisplaySettings) -> DisplaySettings) = DisplaySettingsStore.update(change)

    init {
        DisplaySettingsStore.init(application)
        viewModelScope.launch {
            source.collectLatest { source ->
                mutableSnapshot.value = MonitorSnapshot.EMPTY
                mutableReplay.value = MonitorSnapshot.EMPTY
                mutableReplayReady.value = false
                mutableReadError.value = null
                // A finished recording is never live: it waits at its start, paused, while it is read.
                val viewing = mutableViewing.value
                mutablePlayback.value =
                    if (source is Source.Finished && viewing != null) Playback.finished(viewing.startNs, viewing.endNs, nowNs()) else Playback.Live
                if (source is Source.Finished) readFinished(source.recording)
            }
        }
        viewModelScope.launch {
            // Read again from further back when a trace of more rows needs more sweeps kept.
            combine(source, sweepsKept, ::Pair).collectLatest { (source, sweeps) ->
                if (source is Source.Running) follow(source.file, sweeps)
            }
        }
        viewModelScope.launch {
            combine(source, replayStart) { source, _ -> source }.collectLatest { source ->
                if (source == null) return@collectLatest
                if (beforeScrub == null) {
                    if (mutablePlayback.value is Playback.Past) replay(source)
                } else {
                    // Collecting a StateFlow skips the values set while a read was running, so
                    // each read finishes and the newest moment under the finger is always read next.
                    scrubTarget.filterNotNull().collect { readMoment(source, it) }
                }
            }
        }
        viewModelScope.launch {
            // Faster-than-live playback that has caught up becomes live; a finished recording
            // played to its end pauses there.
            while (true) {
                val current = mutablePlayback.value
                val next = current.caughtUp(nowNs())
                if (next != current) {
                    if (next is Playback.Live) goLive() else mutablePlayback.value = next
                }
                delay(CATCH_UP_CHECK_MS.milliseconds)
            }
        }
        // The beep follows the running recording only, never a finished one being viewed.
        if (!viewer) {
            viewModelScope.launch {
                combine(mutableReplay, mutablePlayback) { replay, playback -> replayBeatsOnRealClock(replay.beats, playback) }
                    .collect(Capture::setReplayBeats)
            }
        }
    }

    override fun onCleared() {
        if (!viewer) Capture.setReplayBeats(null)
    }

    /**
     * Plays back the finished [recording] from its start, paused, once its segments have been read;
     * it is read again only if it is another recording than the one shown. Only the viewer's
     * instance plays a finished recording.
     */
    fun view(recording: Recording) {
        check(viewer) { "the running recording's monitor cannot show a finished one" }
        if (mutableViewing.value?.recording?.id == recording.id) return
        val first = recording.segments.first().header
        val last = recording.segments.last()
        mutableViewing.value = Viewing(
            recording,
            startNs = first.start.monoNs + clockShiftNs(first, last.header),
            endNs = last.last?.monoNs ?: last.header.start.monoNs,
            read = EarlierTrends.Reading(last.id, 0f),
        )
    }

    /** Stops showing the finished recording, so what was read of it is let go. */
    fun close() {
        mutableViewing.value = null
    }

    /**
     * Reads every segment of [recording], publishing how far that has got, then shows it from its
     * start, paused. A failure is shown as an error, never as a recording with nothing in it.
     */
    private suspend fun readFinished(recording: Recording) {
        val segment = recording.segments.last().id
        val context = currentCoroutineContext()
        val model = MonitorModel(keepNs = 0)
        val startedNs = SystemClock.elapsedRealtimeNanos()
        val read = try {
            withContext(Dispatchers.IO) {
                readRecordingTrends(
                    model,
                    recording,
                    onProgress = { fraction -> if (context.isActive) updateViewing(recording) { it.copy(read = EarlierTrends.Reading(segment, fraction)) } },
                    keepGoing = { context.isActive },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "cannot read the recording ${recording.id}", e)
            mutableReadError.value = e.message ?: e.toString()
            return
        }
        if (!read.finished) return
        val ms = (SystemClock.elapsedRealtimeNanos() - startedNs) / 1_000_000
        Log.i(TAG, "read ${read.segments} segments, ${read.bytes / 1_000_000} MB, in $ms ms, to view them; ${read.unreadable} could not be read")
        val trends = model.snapshot()
        updateViewing(recording) { viewing ->
            // The last line found by reading, if later than the one the list of recordings found.
            val endNs = maxOf(viewing.endNs, read.read.maxOfOrNull { it.endNs } ?: viewing.endNs)
            viewing.copy(endNs = endNs, read = EarlierTrends.Read(segment, trends.heartRateTrend, trends.rrTrend, read.unreadable, read.read))
        }
        val viewing = mutableViewing.value?.takeIf { it.recording.id == recording.id } ?: return
        // Read: it plays from its start, as a video does once it has loaded.
        mutablePlayback.value = Playback.finished(viewing.startNs, viewing.endNs, nowNs(), paused = false)
        replayStart.value++
    }

    /**
     * Changes what is shown of [recording], unless another recording has taken its place or the
     * viewer has been closed. Progress is reported from the reading thread, so this changes the
     * value in one step, never putting back one that changed meanwhile.
     */
    private fun updateViewing(recording: Recording, change: (Viewing) -> Viewing) {
        mutableViewing.update { viewing -> if (viewing?.recording?.id == recording.id) change(viewing) else viewing }
    }

    /**
     * Shows [targetNs] while the timeline is being dragged, paused. The screen moves there once
     * that moment has been read, so it always shows a whole sweep, one read behind the finger;
     * see [readMoment].
     */
    fun scrub(targetNs: Long) {
        val start = captureStartNs() ?: return
        val now = nowNs()
        if (beforeScrub == null) {
            val before = mutablePlayback.value
            beforeScrub = before
            // Live stays on screen until the first moment has been read; the past holds still.
            if (before is Playback.Past) mutablePlayback.value = before.pausedAt(before.positionNs(now), now)
            replayStart.value++
        }
        scrubTarget.value = targetNs.coerceIn(start, maxOf(start, timelineEndNs(now)))
    }

    /** Ends a drag at [targetNs]: jumps there and plays or stays paused as before the drag began. */
    fun endScrub(targetNs: Long) {
        val before = beforeScrub ?: mutablePlayback.value
        beforeScrub = null
        scrubTarget.value = null
        val start = captureStartNs() ?: return
        val now = nowNs()
        val base = when (before) {
            Playback.Live -> Playback.Live
            is Playback.Past -> before.copy(anchorNs = targetNs, anchorNowNs = now)
        }
        mutablePlayback.value = base.seek(targetNs, start, now)
        replayStart.value++
    }

    /** Moves the playhead [byNs] from where it is, back if negative; see [Playback.jump]. */
    fun jump(byNs: Long) {
        val start = captureStartNs() ?: return
        val before = mutablePlayback.value
        mutablePlayback.value = before.jump(byNs, start, nowNs())
        if (before is Playback.Live) leaveLive() else replayStart.value++
    }

    fun setSpeed(speed: Float) {
        // A finished recording plays only once its segments have been read.
        if (viewer && captureStartNs() == null) return
        val before = mutablePlayback.value
        mutablePlayback.value = before.withSpeed(speed, nowNs())
        if (before is Playback.Live && mutablePlayback.value is Playback.Past) leaveLive()
    }

    fun togglePause() {
        if (viewer && captureStartNs() == null) return
        val before = mutablePlayback.value
        mutablePlayback.value = before.togglePause(nowNs())
        if (before is Playback.Live) leaveLive()
    }

    /** Starts the past reader, with the live readings on screen until it reaches the playhead. */
    private fun leaveLive() {
        mutableReplayReady.value = false
        replayStart.value++
    }

    /** Back to live; a finished recording has none. */
    fun goLive() {
        if (viewer) return
        mutablePlayback.value = Playback.Live
        replayStart.value++
    }

    private suspend fun follow(file: File, sweeps: Int) {
        val model = MonitorModel(MonitorModel.DEFAULT_KEEP_NS * sweeps)
        try {
            model.setHeader(awaitHeader(file))
            RawReader(file).follow(RawReader.Start.NearEnd(TAIL_START_BYTES * sweeps)).collect { line ->
                model.accept(line.decoded)
                mutableSnapshot.value = model.snapshot()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            mutableReadError.value = e.message ?: e.toString()
        }
    }

    /**
     * Reads the past from a little before the playhead and keeps pace with it: a line is taken
     * only once the playhead has reached the time it was received, so the model holds exactly what
     * had arrived by then. Lines up to the playhead are taken at once, and published together.
     */
    private suspend fun replay(source: Source) {
        val sweeps = sweepsKept.first()
        val from = readFrom(source, mutablePlayback.value.positionNs(nowNs()) - REPLAY_LEAD_NS * sweeps, sweeps) ?: return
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
    private suspend fun readMoment(source: Source, targetNs: Long) {
        val sweeps = sweepsKept.first()
        val from = readFrom(source, targetNs - SCRUB_LEAD_NS * sweeps, sweeps) ?: return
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

    /**
     * A segment of the recording, for the past reader: one already read from its first line (see
     * [EarlierSegment]), or the running one, which is still growing.
     */
    private class Segment(val file: File, val shiftNs: Long, val startNs: Long, val timeline: CaptureTimeline, val running: Boolean)

    /**
     * The recording's segments, oldest first: for the running recording, the earlier ones, once read,
     * then the running one in [Source.Running.file]; for a finished one, all of them, once read.
     */
    private fun segments(source: Source): List<Segment>? = when (source) {
        is Source.Running -> {
            val live = Capture.live.value
            val header = live.snapshot.header
            val timeline = live.timeline
            if (header == null || timeline == null) {
                null
            } else {
                val earlier = (Capture.earlierTrends.value as? EarlierTrends.Read)?.takeIf { it.segment == header.segment }?.segments.orEmpty()
                earlier.map { Segment(it.file, it.shiftNs, it.startNs, it.timeline, running = false) } +
                    Segment(source.file, shiftNs = 0, header.start.monoNs, timeline, running = true)
            }
        }

        is Source.Finished -> finishedRead(source)?.segments?.map { Segment(it.file, it.shiftNs, it.startNs, it.timeline, running = false) }
    }

    /** What was read of the finished recording [source], once read. */
    private fun finishedRead(source: Source.Finished): EarlierTrends.Read? =
        mutableViewing.value?.takeIf { it.recording.id == source.recording.id }?.read as? EarlierTrends.Read

    /** The header whose clock the recording's times are on: the running segment's, or a finished recording's last. */
    private fun header(source: Source): HeaderRecord? = when (source) {
        is Source.Running -> Capture.live.value.snapshot.header
        is Source.Finished -> source.recording.segments.last().header
    }

    /** Where a read starts: the segment holding the moment, the place in it, and a model as things stood there. */
    private class ReadStart(val model: MonitorModel, val segments: List<Segment>, val index: Int, val start: RawReader.Start)

    /**
     * Where to read from to have [fromNs] onwards: the last mark noted at or before it in the segment
     * that holds it, with the state as it stood there. A moment between two segments reads from the
     * end of the earlier one.
     */
    private fun readFrom(source: Source, fromNs: Long, sweeps: Int): ReadStart? {
        val segments = segments(source)?.takeIf { it.isNotEmpty() } ?: return null
        val index = segments.indexOfLast { it.startNs <= fromNs }.coerceAtLeast(0)
        val segment = segments[index]
        val mark = segment.timeline.markAtOrBefore(fromNs)
        val model = MonitorModel(MonitorModel.DEFAULT_KEEP_NS * sweeps)
        header(source)?.let(model::setHeader)
        model.startFrom(if (mark == null) CaptureStateAt.INITIAL else segment.timeline.stateAt(mark.monoNs - 1))
        return ReadStart(model, segments, index, if (mark == null) RawReader.Start.Beginning else RawReader.Start.At(mark.offset))
    }

    /**
     * The recording's lines from [from]: through each earlier segment to its end and on into the
     * next, the interruption between them passing with no lines, so it shows as a gap and is never
     * joined; then the running segment, which never ends, or, for a finished recording, the end of
     * its last. A segment already read that cannot be read, or stops being readable, is left where
     * it stops and reading goes on into the next: the time it would have filled shows as a gap, and
     * its trend rows count it as not read (see [readEarlierTrends]).
     */
    private fun linesFrom(from: ReadStart): Flow<RawLine> = flow {
        for (i in from.index until from.segments.size) {
            val segment = from.segments[i]
            val start = if (i == from.index) from.start else RawReader.Start.Beginning
            if (segment.running) {
                RawReader(segment.file).follow(start).collect { line -> emit(line.decoded) }
            } else {
                earlierLines(segment.file, (start as? RawReader.Start.At)?.offset ?: 0L, segment.shiftNs)
                    .catch { e -> if (e is IOException) Log.w(TAG, "passing over ${segment.file.name}, which cannot be read", e) else throw e }
                    .collect { emit(it) }
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * The start of the whole recording. For the running one: its first earlier segment's, once read,
     * or the running one's. For a finished one: its first segment's, once all have been read, and
     * null before, so nothing can move the playhead until there is something to show.
     */
    private fun captureStartNs(): Long? {
        mutableViewing.value?.let { viewing -> return viewing.startNs.takeIf { viewing.read is EarlierTrends.Read } }
        if (viewer) return null
        val header = Capture.live.value.snapshot.header ?: return null
        val earlier = (Capture.earlierTrends.value as? EarlierTrends.Read)?.takeIf { it.segment == header.segment }
        return earlier?.segments?.firstOrNull()?.startNs ?: header.start.monoNs
    }

    /** Where the timeline ends at real time [nowNs]: now for the running recording, a finished one's last line. */
    private fun timelineEndNs(nowNs: Long): Long = mutableViewing.value?.endNs ?: nowNs

    private suspend fun reportingReadErrors(read: suspend () -> Unit) {
        try {
            read()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            mutableReadError.value = e.message ?: e.toString()
        } catch (e: UnreadableRawFileException) {
            mutableReadError.value = e.message ?: e.toString()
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

    private suspend fun awaitHeader(file: File): HeaderRecord {
        while (true) {
            withContext(Dispatchers.IO) { RawReader(file).header() }?.let { return it }
            delay(HEADER_POLL_MS.milliseconds)
        }
    }

    /** The real time, which moves the playhead; for the running recording, also where live is. */
    private fun nowNs(): Long = SystemClock.elapsedRealtimeNanos()

    companion object {
        /**
         * Makes the view model that plays back a finished recording. The activity keeps it under a
         * key of its own, since the default key, the class's name, is the running recording's.
         */
        val VIEWER_FACTORY: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val application =
                    checkNotNull(extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) { "no application to make the viewer's view model with" }
                @Suppress("UNCHECKED_CAST")
                return MonitorViewModel(application, viewer = true) as T
            }
        }

        private const val TAG = "MonitorViewModel"

        /** About 20 seconds of data at the rates 0.1 records: enough to fill a sweep at once. */
        private const val TAIL_START_BYTES = 256L * 1024
        private const val HEADER_POLL_MS = 20L

        /** How far before the playhead the past reader starts: what the model keeps, so a sweep fills. */
        private const val REPLAY_LEAD_NS = MonitorModel.DEFAULT_KEEP_NS

        /** While dragging: about one sweep across a device at the slower speeds, so each step reads little. */
        private const val SCRUB_LEAD_NS = 10_000_000_000L

        private const val MAX_WAIT_MS = 50L
        private const val CATCH_UP_CHECK_MS = 200L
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
