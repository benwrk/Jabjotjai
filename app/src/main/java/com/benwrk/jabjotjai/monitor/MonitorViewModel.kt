package com.benwrk.jabjotjai.monitor

import android.app.Application
import android.os.Process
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
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.clockShiftNs
import com.benwrk.jabjotjai.recordings.Recording
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.milliseconds

/**
 * A finished recording being viewed: it runs from [startNs], its first segment's start, to [endNs],
 * its last line, both on its last segment's clock, which every segment is placed on (see
 * [clockShiftNs]); [read] is how far reading its segments has got, and once read, what was read
 * (see [readRecordingTrends]).
 */
data class Viewing(val recording: Recording, val startNs: Long, val endNs: Long, val read: EarlierTrends) {
    /**
     * Where its timeline ends and playing it stops: a moment after its last line, when the waveforms have
     * drawn all of it (see [finishedEndNs]). The playback bar's line and the length it shows stop at
     * [endNs], as Main's length does.
     */
    val timelineEndNs: Long get() = finishedEndNs(endNs)
}

/**
 * Logs, under [tag], where each line that could not be read is, by its file and its offset in it, so a
 * damaged file can be found and looked at; the first [MAX_MALFORMED_LOGGED] of one read, so a file
 * damaged throughout does not flood the log. How many there were in all is the read's to say.
 */
internal fun malformedLineLogger(tag: String): (File, Long) -> Unit {
    var logged = 0
    return { file, offset ->
        if (logged++ < MAX_MALFORMED_LOGGED) Log.w(tag, "passing over a line of ${file.name} at byte $offset, which could not be read")
    }
}

private const val MAX_MALFORMED_LOGGED = 20

/**
 * Feeds the monitor screen from raw files. It never receives data from the capture service
 * directly: the file is the only source (`AGENTS.md`, "Live is a reader tailing the raw file").
 *
 * One instance shows the running recording: the activity's default view model. At live, the
 * waveforms come from its own tail of the running segment's file, which starts near the end of the
 * file so a sweep fills at once ([liveWaves]), and everything that depends on the whole file
 * (connection, heart rate, battery, gaps, beats) comes from [Capture.live], read from the first line
 * by the capture service.
 *
 * Another, made by [VIEWER_FACTORY], plays back a finished recording given to [view]
 * (`docs/spec.md` 0.8 item 11): it reads every segment first, then shows it from its start, paused,
 * and is never live. It does not touch the capture, so the running recording, if there is one, carries
 * on as before.
 *
 * In the past, everything comes from a [RecordingPlayer], which each gives a description of its
 * recording's segments. Either one's past, while it is on screen and its page in front, is what the
 * beat beep sounds, and the running recording's beep waits for it (decision `0096`).
 *
 * Both instances are kept for as long as the activity is, behind Main and all night in the background,
 * so they read only while the monitor is on screen ([onScreen]).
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

    /** The live waveforms and their timing; read the rest from [live]. Collected only by the screen, while it is started. */
    val snapshot: StateFlow<MonitorSnapshot> = mutableSnapshot.asStateFlow()

    /** Whether the monitor is on screen, which is when [snapshot] is collected. */
    private val onScreen: Flow<Boolean> = mutableSnapshot.subscriptionCount.map { it > 0 }.distinctUntilChanged()

    private val pageShown = MutableStateFlow(false)

    /**
     * Whether the monitor's page is the one the app is on (`LocalPageShown`), which the screen says. A
     * page a back gesture previews, or one giving way to another, is composed and collects [snapshot]
     * as one on screen does, but the past it shows is not heard (decision `0096`).
     */
    fun setPageShown(shown: Boolean) {
        pageShown.value = shown
    }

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

    private val mutableReadError = MutableStateFlow<String?>(null)
    val readError: StateFlow<String?> = mutableReadError.asStateFlow()

    val displaySettings: StateFlow<DisplaySettings> = DisplaySettingsStore.settings

    private val history = DisplaySettingsStore.settings.map { ChartHistory.of(it.traces) }.distinctUntilChanged()

    /**
     * The one thread the monitor reads its files on, takes their lines in and copies what it shows, set
     * to the main thread's priority whenever the monitor comes on screen ([readAtMainPriority]). Taken in
     * on the main thread, each line waited for a frame to end; on `Dispatchers.IO` they ran at nice 0
     * against the main thread's -10 while the app is in front, and RenderThread's -4 or -10 (`ps -T` on
     * an API 37 emulator, 2026-12-10), so where those two kept a single core busy the readings were no
     * sooner. At the main thread's priority they get the share they had there, and wait for no frame
     * (decision `0122`).
     */
    private val reading = Executors.newSingleThreadExecutor { work -> Thread(work, "monitor-reading") }.asCoroutineDispatcher()

    private val player = RecordingPlayer(
        recording = { if (viewer) finishedRecording() else runningRecording() },
        history = history,
        nowNs = ::nowNs,
        dispatcher = reading,
        onReadError = ::showReadError,
        onPassedOver = { file, e -> Log.w(TAG, "passing over ${file.name}, which cannot be read", e) },
    )

    /** See [RecordingPlayer.playback] and [RecordingPlayer.shown]. */
    val playback: StateFlow<Playback> = player.playback
    val shown: StateFlow<Shown> = player.shown

    fun updateDisplaySettings(change: (DisplaySettings) -> DisplaySettings) = DisplaySettingsStore.update(change)

    init {
        DisplaySettingsStore.init(application)
        addCloseable(reading)
        viewModelScope.launch {
            source.collectLatest { source ->
                mutableSnapshot.value = MonitorSnapshot.EMPTY
                mutableReadError.value = null
                // A finished recording is never live: it waits at its start, paused, while it is read.
                val viewing = mutableViewing.value?.takeIf { source is Source.Finished }
                player.open(viewing?.let { Playback.finished(it.startNs, it.timelineEndNs, nowNs()) } ?: Playback.Live)
                if (source is Source.Finished) readFinished(source.recording)
            }
        }
        viewModelScope.launch {
            // Read again from further back when a trace of more rows needs more kept.
            combine(source, history.distinctUntilChangedBy { it.keepNs }, onScreen, ::Triple).collectLatest { (source, history, onScreen) ->
                if (onScreen && source is Source.Running) follow(source.file, history)
            }
        }
        viewModelScope.launch {
            onScreen.collectLatest { onScreen ->
                if (onScreen) {
                    readAtMainPriority()
                    player.run()
                }
            }
        }
        // The past shown is heard while its page is in front, and the running recording's beep waits for
        // it to go, live, not on screen or not in front (decision `0096`).
        viewModelScope.launch {
            combine(onScreen, pageShown, player.shown, ::pastInFront).collect { beats -> BeatBeep.showPast(this@MonitorViewModel, beats) }
        }
    }

    override fun onCleared() {
        BeatBeep.showPast(this, null)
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
        // Its history copied out of the model there too, off the main thread: a night's is tens of thousands of values.
        val (read, trends) = try {
            withContext(Dispatchers.IO) {
                val read = readRecordingTrends(
                    model,
                    recording,
                    onProgress = { fraction -> if (context.isActive) updateViewing(recording) { it.copy(read = EarlierTrends.Reading(segment, fraction)) } },
                    keepGoing = { context.isActive },
                    onMalformed = malformedLineLogger(TAG),
                )
                read to model.snapshot()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "cannot read the recording ${recording.id}", e)
            showReadError(e)
            return
        }
        if (!read.finished) return
        val ms = (SystemClock.elapsedRealtimeNanos() - startedNs) / 1_000_000
        Log.i(
            TAG,
            "read ${read.segments} segments, ${read.bytes / 1_000_000} MB, in $ms ms, to view them; " +
                "${read.unreadable} could not be read, and ${read.malformedLines} lines",
        )
        updateViewing(recording) { viewing ->
            // The last line found by reading, if later than the one the list of recordings found.
            val endNs = maxOf(viewing.endNs, read.read.maxOfOrNull { it.endNs } ?: viewing.endNs)
            val trendsRead = EarlierTrends.Read(segment, trends.heartRateTrend, trends.rrTrend, read.unreadable, read.read, read.malformedLines)
            viewing.copy(endNs = endNs, read = trendsRead)
        }
        val viewing = mutableViewing.value?.takeIf { it.recording.id == recording.id } ?: return
        // Read: it plays from its start, as a video does once it has loaded.
        player.open(Playback.finished(viewing.startNs, viewing.timelineEndNs, nowNs(), paused = false))
    }

    /**
     * Changes what is shown of [recording], unless another recording has taken its place or the
     * viewer has been closed. Progress is reported from the reading thread, so this changes the
     * value in one step, never putting back one that changed meanwhile.
     */
    private fun updateViewing(recording: Recording, change: (Viewing) -> Viewing) {
        mutableViewing.update { viewing -> if (viewing?.recording?.id == recording.id) change(viewing) else viewing }
    }

    fun scrub(targetNs: Long) = player.scrub(targetNs)

    fun endScrub(targetNs: Long) = player.endScrub(targetNs)

    fun jump(byNs: Long) = player.jump(byNs)

    fun setSpeed(speed: Float) = player.setSpeed(speed)

    fun togglePause() = player.togglePause()

    fun goLive() = player.goLive()

    /**
     * Sets [reading]'s thread to the priority the main thread, which this is called on, has now: raised
     * while the app is in front. A priority the operating system refuses leaves it as it was, which only
     * slows the readings, so it is logged rather than shown.
     */
    private suspend fun readAtMainPriority() {
        val priority = Process.getThreadPriority(Process.myTid())
        withContext(reading) {
            try {
                Process.setThreadPriority(priority)
            } catch (e: SecurityException) {
                Log.w(TAG, "the monitor reads at its thread's own priority, not the main thread's $priority", e)
            }
        }
    }

    private suspend fun follow(file: File, history: ChartHistory) {
        // An error from when the monitor was last on screen; reading starts again.
        mutableReadError.value = null
        try {
            liveWaves(file, awaitHeader(file), history.keepNs, history.shownBytes, history.keepBytes, dispatcher = reading).collect {
                mutableSnapshot.value = it
            }
        } catch (e: IOException) {
            showReadError(e)
        }
    }

    /**
     * The running recording as the player reads it: the segments the running one continues, once the
     * capture service has read them, then the running one; null until that one's header has been read.
     * Its dropouts count from the recording's first segment, as the live count does (decision
     * `0064`): the capture service counts every earlier segment, and those before the ones read here
     * are what that count holds beyond theirs.
     */
    private fun runningRecording(): PlayedRecording? {
        val file = (Capture.state.value as? CaptureState.Running)?.file ?: return null
        val live = Capture.live.value
        val header = live.snapshot.header ?: return null
        val timeline = live.timeline ?: return null
        val earlier = (Capture.earlierTrends.value as? EarlierTrends.Read)?.takeIf { it.segment == header.segment }?.segments.orEmpty()
        val inThoseRead = earlier.sumOf { it.dropouts }
        val beforeThoseRead = ((live.earlierDropouts?.counted?.count ?: inThoseRead) - inThoseRead).coerceAtLeast(0)
        val running = PlayedSegment(file, shiftNs = 0, header.start.monoNs, timeline, endNs = null, dropoutsBefore = beforeThoseRead + inThoseRead)
        val segments = earlier.played(dropoutsBefore = beforeThoseRead) + running
        return PlayedRecording(header, segments.first().startNs, segments)
    }

    /** The finished recording as the player reads it; null until its segments have been read, so nothing moves before. */
    private fun finishedRecording(): PlayedRecording? {
        val viewing = mutableViewing.value ?: return null
        val read = viewing.read as? EarlierTrends.Read ?: return null
        return PlayedRecording(viewing.recording.segments.last().header, viewing.startNs, read.segments.played())
    }

    private fun showReadError(e: Exception) {
        mutableReadError.value = e.message ?: e.toString()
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

        private const val HEADER_POLL_MS = 20L
    }
}
