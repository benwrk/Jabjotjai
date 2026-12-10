package com.benwrk.jabjotjai.ui.monitor

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.waterfall
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.LiveReading
import com.benwrk.jabjotjai.monitor.AutoScale
import com.benwrk.jabjotjai.monitor.BandScale
import com.benwrk.jabjotjai.monitor.BeatBeep
import com.benwrk.jabjotjai.monitor.ChartTrace
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.EarlierTrends
import com.benwrk.jabjotjai.monitor.FrameTiming
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.MonitorViewModel
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.monitor.ScaleLadder
import com.benwrk.jabjotjai.monitor.Sweep
import com.benwrk.jabjotjai.monitor.SweepSpeed
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.monitor.TimelineSegment
import com.benwrk.jabjotjai.monitor.TraceScale
import com.benwrk.jabjotjai.monitor.TraceSignal
import com.benwrk.jabjotjai.monitor.TraceSnapshot
import com.benwrk.jabjotjai.monitor.TraceStrip
import com.benwrk.jabjotjai.monitor.TrendFilter
import com.benwrk.jabjotjai.monitor.TrendScaleHold
import com.benwrk.jabjotjai.monitor.TrendSnapshot
import com.benwrk.jabjotjai.monitor.ViewReplacements
import com.benwrk.jabjotjai.monitor.heartRateFilter
import com.benwrk.jabjotjai.monitor.interruptions
import com.benwrk.jabjotjai.monitor.interruptionsBetween
import com.benwrk.jabjotjai.monitor.missingAt
import com.benwrk.jabjotjai.monitor.onTimeline
import com.benwrk.jabjotjai.monitor.positionNs
import com.benwrk.jabjotjai.monitor.rowShare
import com.benwrk.jabjotjai.monitor.rrFilter
import com.benwrk.jabjotjai.monitor.timelineGaps
import com.benwrk.jabjotjai.monitor.tracesShown
import com.benwrk.jabjotjai.monitor.trendRangeAt
import com.benwrk.jabjotjai.monitor.waitingForSensor
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.rememberFrameClock
import com.benwrk.jabjotjai.ui.components.rememberSecondsClock
import com.benwrk.jabjotjai.ui.currentWindowClass
import com.benwrk.jabjotjai.ui.pages.LocalPageShown
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import java.util.Date
import kotlin.math.roundToInt

/**
 * The live monitor, laid out like a bedside patient monitor: waveforms sweeping on black, with the
 * heart-rate numeric in the same colour as the ECG. In either orientation the numerics sit in the
 * one bar above the full-width chart, and the playback bar below it.
 */
@Composable
fun MonitorScreen(
    viewModel: MonitorViewModel,
    running: CaptureState.Running,
    onStop: () -> Unit,
    onOpenLicences: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Monitor(
        viewModel,
        running.sensorId,
        running.sensorName,
        running.file.nameWithoutExtension,
        viewed = null,
        onStop = onStop,
        onBack = {},
        onOpenLicences = onOpenLicences,
        modifier,
    )
}

/**
 * The monitor playing back the finished [recording] from [viewModel], the viewer's (`docs/spec.md`
 * 0.8 item 11): as the running recording's past is played, from its start to its end, under a bar
 * that names it. It has no LIVE and no Stop. The beat beep follows it as it does the running
 * recording's past, while it is on screen, and the running recording's beep waits meanwhile (decision
 * `0096`). Until its segments have been read, it shows how far that has got.
 */
@Composable
fun ViewerScreen(
    viewModel: MonitorViewModel,
    recording: Recording,
    onBack: () -> Unit,
    onOpenLicences: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(recording) { viewModel.view(recording) }
    Monitor(
        viewModel,
        recording.sensor.id,
        recording.sensor.name,
        recording.segments.last().id,
        viewed = recording,
        onStop = null,
        onBack = onBack,
        onOpenLicences = onOpenLicences,
        modifier,
    )
}

/**
 * The monitor for the running recording, or with [viewed] for a finished one, which [onBack]
 * leaves; the running monitor's Back is its host's. [segment] tags the history of earlier segments
 * that belongs on screen: the running segment's, or a finished recording's last.
 */
@Composable
private fun Monitor(
    viewModel: MonitorViewModel,
    sensorId: String,
    sensorName: String,
    segment: String,
    viewed: Recording?,
    onStop: (() -> Unit)?,
    onBack: () -> Unit,
    onOpenLicences: () -> Unit,
    modifier: Modifier,
) {
    val finished = viewed != null
    // Whether this is the page the app is on, rather than one giving way to another (see PageHost).
    val pageShown = LocalPageShown.current
    // Only the page the app is on is heard: a page a back gesture previews, or one giving way, still
    // reads its past to draw it, but the beep does not follow it (decision `0096`).
    DisposableEffect(viewModel, pageShown) {
        viewModel.setPageShown(pageShown)
        onDispose { viewModel.setPageShown(false) }
    }
    // Collected only while the screen is started, and the view model reads only while it is collected.
    val liveWaves = viewModel.snapshot.collectAsStateWithLifecycle()
    val live = viewModel.live.collectAsStateWithLifecycle()
    val shown = viewModel.shown.collectAsStateWithLifecycle()
    val playback = viewModel.playback.collectAsStateWithLifecycle()
    val readError by viewModel.readError.collectAsStateWithLifecycle()
    val beepError by BeatBeep.error.collectAsStateWithLifecycle()
    val settings = viewModel.displaySettings.collectAsStateWithLifecycle()
    val frameClock = rememberFrameClock()
    val secondsClock = rememberSecondsClock()
    val pxPerMm = rememberPxPerMm()

    // What is drawn is the moment shown, which after a jump is the one before it until the one jumped
    // to has been read: the playback bar's knob is already there. derivedStateOf makes these states
    // that change only when what they read does, so the past read line by line composes nothing again.
    val shownPlayback = remember { derivedStateOf { shown.value.playback } }
    val displayClock = remember { derivedStateOf { shownPlayback.value.positionNs(frameClock.value) } }
    val waves = remember { derivedStateOf { shown.value.past ?: liveWaves.value } }
    val vitals = remember { derivedStateOf { shown.value.past ?: live.value.snapshot } }

    // How many times the view's content has been replaced all at once, at which every automatic scale
    // fits what the screen shows afresh (decision 0118). ViewReplacements is the one place that says
    // when: the player counts the playhead's landings, and the screen's starting, as the monitor opens or
    // the app comes back, counts the first content after the one it had. A derived state changes in the
    // same frame as the content, so no scale follows its own rule for a frame on content it then fits.
    val replacements = remember { ViewReplacements() }
    LifecycleStartEffect(replacements) {
        replacements.started(waves.value)
        onStopOrDispose { }
    }
    val view = remember { derivedStateOf { replacements.at(waves.value, shown.value.replaced) } }
    val scrubbing = remember { derivedStateOf { shown.value.scrubbing } }

    val traces = settings.value.traces
    // The height and width of each trace's rows, by the trace's place in the chart, which its automatic
    // scale fits the trace to.
    val bandMm = remember { mutableStateMapOf<Int, Float>() }
    val bandWidthMm = remember { mutableStateMapOf<Int, Float>() }
    // How many rows each is drawn on, read only as its scale fits, so a map no state reads follow.
    val bandRows = remember { mutableMapOf<Int, Int>() }
    // Each waveform trace's scale, its own and never another's (decision 0023); none for heart rate
    // and RR, which scale as they draw. Keyed by the trace's place and signal, so a scale is never
    // carried over to another signal's ladder; a single accelerometer axis is centred on its own level.
    val scales = traces.mapIndexed { index, trace ->
        key(index, trace.signal) {
            trace.signal.ladder?.let { ladder ->
                rememberBandScale(
                    snapshot = waves,
                    ladder = ladder,
                    trace = trace,
                    bandMm = { bandMm[index] ?: 0f },
                    bandWidthMm = { bandWidthMm[index] ?: 0f },
                    rows = { bandRows[index] ?: trace.rows },
                    clock = displayClock,
                    view = view,
                    scrubbing = scrubbing,
                    lines = waveLines(trace.signal),
                    timing = waveTiming(trace.signal),
                )
            }
        }
    }
    var showDisplaySheet by rememberSaveable { mutableStateOf(false) }
    // Locked against stray touches, as during exercise (see LockLayer), and kept so across a rotation.
    var locked by rememberSaveable { mutableStateOf(false) }
    var lockSlot by remember { mutableStateOf(Rect.Zero) }
    // Not while this page gives way to another, which may be a monitor too, with the window its own.
    if (pageShown) MonitorWindow(settings.value, locked, finished)

    // Heart-rate and RR rows draw on the capture service's reading, which holds their whole history.
    // A finished recording's whole history is in its earlier trends.
    val trends = remember { derivedStateOf { live.value.snapshot } }
    // The history of the segments this recording continues: only ever this segment's, never a late
    // result for another.
    val earlierTrends = viewModel.earlierTrends.collectAsStateWithLifecycle()
    val earlier = remember(segment) { derivedStateOf { earlierTrends.value.takeIf { it.segment == segment } ?: EarlierTrends.None } }
    val viewingState = viewModel.viewing.collectAsStateWithLifecycle()
    val viewing = viewingState.value?.takeIf { it.recording.id == viewed?.id }
    // The whole recording's start, once its earlier segments are read; until then, this segment's.
    // A finished recording's, only once all its segments are read: until then nothing moves.
    val captureStartNs = if (finished) {
        viewing?.takeIf { it.read is EarlierTrends.Read }?.startNs
    } else {
        (earlier.value as? EarlierTrends.Read)?.segments?.firstOrNull()?.startNs ?: live.value.snapshot.header?.start?.monoNs
    }
    // Where playing stops: now, or a second after a finished recording's last line, so its waveforms
    // draw the last of it. The playback bar's line and the length it shows stop at that last line.
    val timelineEndNs = viewing?.timelineEndNs ?: secondsClock.value
    // The running recording's past, which its traces show in muted colours under a banner that says so
    // (decision 0062); a finished recording has no live to be taken for.
    val inPast = remember(finished) { derivedStateOf { !finished && shownPlayback.value is Playback.Past } }
    // Where it has nothing recorded: between its segments, and its dropouts. A finished recording's
    // run to its last line, not into the second its timeline goes on for. The running segment is
    // being recorded up to now, but for a dropout under way, which also runs to now.
    val gaps = if (finished) {
        viewing?.timelineGaps().orEmpty()
    } else {
        captureStartNs?.let { startNs ->
            val read = (earlier.value as? EarlierTrends.Read)?.segments.orEmpty().map { it.onTimeline() }
            val running = live.value.snapshot.header?.let { header ->
                TimelineSegment(header.start.monoNs, timelineEndNs, live.value.timeline?.dropouts(openUntilNs = timelineEndNs).orEmpty())
            }
            timelineGaps(startNs, timelineEndNs, read + listOfNotNull(running))
        }.orEmpty()
    }
    // Where the app was stopped between two of its segments, which the top bar and the readings under a
    // finger say (decision 0086): a finished recording's once its segments are read, and the running
    // one's between the earlier segments read and the one being written. On the clock of the moment shown.
    val interruptions = remember(finished, viewed?.id, segment) {
        derivedStateOf {
            if (finished) {
                viewingState.value?.takeIf { it.recording.id == viewed.id }?.interruptions().orEmpty()
            } else {
                interruptionsBetween((earlier.value as? EarlierTrends.Read)?.segments.orEmpty(), live.value.snapshot.header)
            }
        }
    }
    // Every argument is a remembered state object, so one holder serves for as long as the density
    // and the segment shown hold.
    val bands = remember(pxPerMm, segment) {
        Bands(waves, trends, earlier, displayClock, pxPerMm, settings, bandMm, bandWidthMm, bandRows, finished, inPast, interruptions, view)
    }
    val playheadAtSecond = shownPlayback.value.positionNs(secondsClock.value)
    // The wall-clock time of the moment shown, for the clock and the banner; none at live, where the
    // clock is the device's own. Placed by the header of the segment whose clock the times are on.
    val header = live.value.snapshot.header
    val shownWallMs = if (shownPlayback.value is Playback.Live) null else header?.let { wallMsAt(it, playheadAtSecond) }
    // The system bars and the camera cut-out, which every other screen keeps clear of whole. Here the
    // monitor, if set to, uses the space around the cut-out (decision 0134): it reaches the screen's
    // edges, and its top, where the hidden status bar leaves only the strip the camera sits in. The bar
    // at the top lays its parts out either side of the camera (see BesideCutout), the bars below the
    // chart keep in from a side the camera overlaps (see ClearOfCutout), and the chart's labels move clear
    // of it (see Band), while the traces pass behind it. A cut-out at the bottom is kept clear of whole.
    // A waterfall screen's curved edges, which have no bounding rect, are kept clear of as a camera is
    // (see waterfallEdges): the bars keep in from the curved sides, the chart's labels move clear of them
    // while the traces reach into them, and a curved top, as on such a screen held on its side, is one more
    // area across the top that the bar at the top goes below. A curved bottom is kept clear of whole, with
    // the bottom of the cut-out, whose insets are not documented to hold the curves.
    val safe = ScaffoldDefaults.contentWindowInsets
    val underCutout = settings.value.chartUnderCutout
    val reach = if (underCutout) WindowInsets.systemBars else safe
    val chartSides = reach.only(WindowInsetsSides.Horizontal)
    val sides = (if (underCutout) reach.union(WindowInsets.waterfall) else reach).only(WindowInsetsSides.Horizontal)
    val waterfall = if (underCutout) rememberWaterfallInWindow() else null
    val cutout = if (underCutout) rememberCutoutInWindow() + listOfNotNull(waterfall?.top) else emptyList()
    BoxWithConstraints(
        modifier.fillMaxSize().background(MonitorColors.Background)
            .windowInsetsPadding(reach.only(WindowInsetsSides.Top))
            .windowInsetsPadding(safe.union(WindowInsets.waterfall).only(WindowInsetsSides.Bottom)),
    ) {
        // In portrait the playback bar is lifted clear of the gesture handle, which covered the playback
        // time and left the cog in the screen's rounded corner. With gesture navigation the test phone
        // reports no navigation bar, only a gesture area at the bottom, 84 px high, with the handle drawn
        // 15 to 25 px above the bottom edge (`dumpsys window` and a screenshot, One UI 9, 2026-11-28).
        // Half that area clears the handle with room to spare; the whole of it left a gap the owner found
        // too wide. With navigation buttons the device reports a navigation bar, 126 px high, which the
        // root's padding already keeps clear, so it is taken off and the bar is not lifted again. Landscape
        // keeps the height for the traces.
        val density = LocalDensity.current
        val navigationBottom =
            WindowInsets.mandatorySystemGestures.getBottom(density) / 2 - WindowInsets.navigationBars.getBottom(density)
        val aboveNavigation = if (maxHeight > maxWidth && navigationBottom > 0) {
            Modifier.padding(bottom = with(density) { navigationBottom.toDp() })
        } else {
            Modifier
        }
        MonitorText(maxHeight, currentWindowClass()) {
            CompositionLocalProvider(LocalCutout provides cutout) {
                // As tall as the window, but where even the least the chart keeps and the bars do not fit,
                // taller, and scrolled: only then, so a drag on the chart is otherwise never a scroll.
                val scroll = rememberScrollState()
                MonitorColumn(
                    viewport = maxHeight,
                    leastChart = LEAST_ROW,
                    // A steel-blue bar across the very top whenever the past is shown, above the top bar
                    // (decision 0133): the viewer's, or the running recording's banner in its past.
                    stateBar = {
                        if (viewed != null) {
                            BesideCutout(Modifier.fillMaxWidth().windowInsetsPadding(sides)) { atTop ->
                                val read = earlier.value as? EarlierTrends.Read
                                ViewingBar(
                                    viewed.startWallMs,
                                    unreadable = read?.unreadable ?: 0,
                                    onBack = onBack,
                                    unreadableLines = read?.malformedLines ?: 0,
                                    cutout = atTop,
                                )
                            }
                        } else if (inPast.value) {
                            BesideCutout(Modifier.fillMaxWidth().windowInsetsPadding(sides)) { atTop ->
                                ReplayBanner(onLive = viewModel::goLive, cutout = atTop)
                            }
                        }
                    },
                    topBar = { heightBudget ->
                        BesideCutout(Modifier.fillMaxWidth().windowInsetsPadding(sides)) { atTop ->
                            MonitorTopBar(
                                sensorId = sensorId,
                                sensorName = sensorName,
                                vitals = vitals,
                                frameClock = displayClock,
                                playheadNs = playheadAtSecond,
                                shownWallMs = shownWallMs,
                                interrupted = interruptions.value.any { playheadAtSecond in it },
                                beepError = beepError,
                                onStop = onStop,
                                locked = locked,
                                onLock = { locked = true },
                                onLockPlaced = { lockSlot = it },
                                cutout = atTop,
                                heightBudget = heightBudget,
                            )
                        }
                    },
                    readError = {
                        (readError ?: live.value.readError)?.let {
                            Text(
                                stringResource(R.string.monitor_read_error, it),
                                color = MonitorColors.Alarm,
                                modifier = Modifier.windowInsetsPadding(sides).padding(horizontal = 12.dp),
                            )
                        }
                    },
                    chart = {
                        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(chartSides)) {
                            // Fewer traces, or the ECG on fewer rows, where the chart is too low for every row
                            // (decision 0137).
                            val shownTraces = tracesShown(traces, maxHeight.value, LEAST_ROW.value)
                            // The traces reach into a waterfall screen's curved sides; the rows' labels move clear of them.
                            CompositionLocalProvider(LocalCutout provides cutout + waterfall?.sides.orEmpty()) {
                                Waveforms(bands, shownTraces, scales, Modifier.fillMaxSize())
                            }
                            // What is written across the chart keeps in from the curved sides, as the bars do.
                            Box(Modifier.matchParentSize().windowInsetsPadding(sides)) {
                                val reading = earlier.value as? EarlierTrends.Reading
                                if (finished && reading != null) ViewingProgress(reading.fraction, Modifier.align(Alignment.Center))
                                // Only while the live readings are drawn: an earlier segment of the same recording
                                // may be on screen otherwise.
                                if (!finished && shown.value.past == null) NothingOfTheSensor(live.value, secondsClock.value, shownTraces.map { it.value })
                            }
                        }
                    },
                    playbackBar = {
                        ClearOfCutout(Modifier.fillMaxWidth().windowInsetsPadding(sides).then(aboveNavigation)) {
                            PlaybackBar(
                                playback = playback.value,
                                startNs = captureStartNs,
                                nowNs = secondsClock.value,
                                endNs = timelineEndNs,
                                // A finished recording's length counts to its last line, as Main's does.
                                recordedToNs = viewing?.endNs ?: timelineEndNs,
                                finished = finished,
                                gaps = gaps,
                                settings = settings.value,
                                onSettings = viewModel::updateDisplaySettings,
                                onOpenSettings = { showDisplaySheet = true },
                                onTogglePause = viewModel::togglePause,
                                onScrub = viewModel::scrub,
                                onSeek = viewModel::endScrub,
                                onSpeed = viewModel::setSpeed,
                                onJump = viewModel::jump,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    // While locked, a screen reader cannot reach the controls under the lock either.
                    modifier = Modifier.fillMaxWidth()
                        .verticalScroll(scroll, enabled = scroll.maxValue > 0)
                        .then(if (locked) Modifier.clearAndSetSemantics {} else Modifier),
                )
            }
            if (locked) LockLayer(lockSlot, onUnlock = { locked = false })
        }
    }

    if (showDisplaySheet && pageShown) {
        DisplaySheet(
            settings = settings.value,
            stepInUse = { index -> scales.getOrNull(index)?.value?.index },
            rangeInUse = { index -> traces.getOrNull(index)?.let(bands::trendRangeOf) },
            onChange = viewModel::updateDisplaySettings,
            onOpenLicences = {
                // Closed first, as the sheet is a window of its own, over every page.
                showDisplaySheet = false
                onOpenLicences()
            },
            onDismiss = { showDisplaySheet = false },
        )
    }
}

/**
 * What the monitor asks of its window and of the device while it is the page shown: its status bar
 * hidden, the screen kept on if set to, the volume keys that set the beep's volume, and, for the
 * running recording alone, its live beep; and while [locked], what locking asks.
 */
@Composable
private fun MonitorWindow(settings: DisplaySettings, locked: Boolean, finished: Boolean) {
    HideStatusBar()
    if (!finished) ReportMonitorVisible()
    KeepScreenOnWhile(settings.keepScreenOn)
    MediaVolumeKeys(enabled = settings.beep)
    DimWhile(locked && settings.dimWhenLocked)
    HoldOrientationWhile(locked && settings.holdOrientationWhenLocked)
    HideNavigationWhile(locked)
}

/**
 * Says across the waveforms, in amber, what the running recording, read as [live], is not receiving
 * from its sensor at [nowMonoNs]: that it waits for its sensor, which has sent nothing since it started,
 * and what to do about it (decision `0052`); with the device's Bluetooth off, whatever was received
 * before, to turn it on (decision `0061`); or otherwise which of its streams have sent nothing for a
 * minute, and since when, in the notice's words, as "No ECG since 18:55" (decision `0078`). Nothing
 * while its file cannot be read, which says none of these.
 */
@Composable
private fun NothingOfTheSensor(live: LiveReading, nowMonoNs: Long, traces: List<ChartTrace>) {
    if (live.readError != null) return
    val snapshot = live.snapshot
    val said = when {
        snapshot.bluetoothOff -> stringResource(R.string.waiting_for_bluetooth)

        snapshot.waitingForSensor -> stringResource(R.string.waiting_for_sensor)

        else -> {
            val missing = snapshot.missingAt(nowMonoNs) ?: return
            val header = snapshot.header ?: return
            // In the monitor's own digits, as its other times are (see MonitorText).
            val since = rememberReadoutTimeFormat(milliseconds = false).format(Date(wallMsAt(header, missing.sinceMonoNs)))
            RecordingText.missing(LocalResources.current, missing.streams, since)
        }
    }
    AcrossTheChart(traces, said)
}

/**
 * [text] across the waveforms, in amber. It stands in the middle of the chart's middle row, as
 * [Waveforms] lays [traces] out, clear of the labels at the tops of rows.
 */
@Composable
private fun AcrossTheChart(traces: List<ChartTrace>, text: String) {
    val rows = traces.flatMap { trace -> List(trace.rows) { trace.rowShare(traces) } }
    val middle = (rows.size - 1) / 2
    Column(Modifier.fillMaxSize()) {
        rows.forEachIndexed { index, share ->
            Box(Modifier.weight(share).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (index == middle) {
                    Text(
                        text,
                        color = MonitorColors.Warning,
                        textAlign = TextAlign.Center,
                        // Whole however low the row is, and over the monitor's black, so a trace under
                        // it, as of heart rate from before a resume, stops clear of the words.
                        modifier = Modifier.wrapContentHeight(unbounded = true)
                            .padding(horizontal = 24.dp).background(MonitorColors.Background).padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

/**
 * The device's wall-clock time, in milliseconds, of [monoNs] on the monotonic clock of the segment
 * [header] starts, as its start stamp places one on the other.
 */
private fun wallMsAt(header: HeaderRecord, monoNs: Long): Long = header.start.wallMs + (monoNs - header.start.monoNs) / 1_000_000

/** What the chart's rows draw from, gathered so they pass one value. */
private class Bands(
    val snapshot: State<MonitorSnapshot>,
    val trends: State<MonitorSnapshot>,
    val earlier: State<EarlierTrends>,
    val frameClock: State<Long>,
    val pxPerMm: Float,
    val settings: State<DisplaySettings>,
    /** The height of each trace's rows, in millimetres, by the trace's place in the chart. */
    val bandMm: MutableMap<Int, Float>,
    /** The width of each trace's rows, in millimetres, by the trace's place in the chart. */
    val bandWidthMm: MutableMap<Int, Float>,
    /** How many rows each trace is drawn on, by its place in the chart: fewer than set in a low chart (see [tracesShown]). */
    val bandRows: MutableMap<Int, Int>,
    /** A finished recording, whose reading shows over the whole chart rather than on each trend row. */
    val finished: Boolean,
    /** Whether the running recording's past is shown, which the traces draw in muted colours (decision `0062`). */
    val inPast: State<Boolean>,
    /** The interruptions between the recording's segments, which the readings under a finger say (decision `0086`). */
    val interruptions: State<List<TimelineGap>>,
    /** How many times the view's content has been replaced all at once (see [ViewReplacements]). */
    val view: State<Int>,
) {
    /** [signal]'s colour as the traces draw it: muted while the running recording's past is shown. */
    fun color(signal: Color): Color = if (inPast.value) MonitorColors.past(signal) else signal

    /**
     * The history a heart-rate or RR trace draws: the segments this recording continues, once read,
     * then the running one's, from the capture service's reading.
     */
    fun trendSeries(signal: TraceSignal): List<TrendSnapshot> {
        val earlier = this.earlier.value as? EarlierTrends.Read
        val running = trends.value
        return if (signal == TraceSignal.RR) listOfNotNull(earlier?.rr, running.rrTrend) else listOfNotNull(earlier?.heartRate, running.heartRateTrend)
    }

    /** How a heart-rate or RR trace treats values that would mislead it. */
    fun trendFilter(signal: TraceSignal): TrendFilter =
        if (signal == TraceSignal.RR) settings.value.rrFilter else settings.value.heartRateFilter

    /**
     * Each heart-rate or RR trace's automatic scale, held from frame to frame (decision `0027`),
     * and shared by its rows and the cog menu, so they all read the one it is drawn at. Kept by
     * the trace's settings, so a trace whose settings change starts afresh, and started afresh
     * whenever the view's content is replaced all at once (decision `0118`). Reading [view] where
     * drawn draws the trace again when it changes.
     */
    private val holds = mutableMapOf<ChartTrace, TrendScaleHold>()

    fun holdOf(trace: ChartTrace): TrendScaleHold = holds.getOrPut(trace) { TrendScaleHold() }.also { it.inView(view.value) }

    /** The range heart-rate or RR [trace] is drawn across now; null for a waveform, or while there is nothing to fit it to. */
    fun trendRangeOf(trace: ChartTrace): Pair<Int, Int>? =
        if (trace.signal.trend) trace.trendRangeAt(trendSeries(trace.signal), frameClock.value, trendFilter(trace.signal), holdOf(trace)) else null
}

/**
 * The chart: its [traces] top to bottom, each by its place among the traces set and folded across its
 * rows, each row as tall as its trace's height against every other row's. Each waveform trace is drawn
 * at its own scale, from [scales] by its place, which its automatic scale fits to its rows. A trace's
 * label and calibration pulse are drawn once, on its first row, where its strip starts. A finger held
 * anywhere on the chart is read by every row at once, each at that place across it (see [holdToRead]).
 */
@Composable
private fun Waveforms(bands: Bands, traces: List<IndexedValue<ChartTrace>>, scales: List<State<BandScale>?>, modifier: Modifier) {
    val heldX = remember { mutableStateOf<Float?>(null) }
    val shown = traces.map { it.value }
    Column(modifier.holdToRead(heldX)) {
        for ((index, trace) in traces) {
            // The scale belongs to the trace in this place with this signal; see Monitor.
            key(index, trace.signal) {
                val scale = scales.getOrNull(index)
                // The rows it is drawn on, which its automatic scale fits what they show to: fewer than set
                // where the chart is low (see tracesShown).
                SideEffect { bands.bandRows[index] = trace.rows }
                for (row in 0 until trace.rows) {
                    val rowModifier = Modifier.weight(trace.rowShare(shown)).onSizeChanged { size ->
                        bands.bandMm[index] = size.height / bands.pxPerMm
                        bands.bandWidthMm[index] = size.width / bands.pxPerMm
                    }
                    when (trace.signal) {
                        TraceSignal.ECG -> if (scale != null) EcgBand(bands, trace, row, scale, heldX, rowModifier)
                        TraceSignal.HR -> TrendBand(
                            stringResource(R.string.monitor_bpm), bands.trendFilter(trace.signal),
                            {
                                bands.trendSeries(trace.signal)
                            },
                            bands, trace, row,
                            bands.color(MonitorColors.Ecg), dots = false, heldX, rowModifier,
                        )

                        TraceSignal.RR -> TrendBand(
                            stringResource(R.string.monitor_ms), bands.trendFilter(trace.signal),
                            {
                                bands.trendSeries(trace.signal)
                            },
                            bands, trace, row,
                            bands.color(MonitorColors.Text), dots = true, heldX, rowModifier,
                        )

                        TraceSignal.ACC, TraceSignal.ACC_X, TraceSignal.ACC_Y, TraceSignal.ACC_Z ->
                            if (scale != null) AccBand(bands, accAxes(trace.signal), scale, trace, row, heldX, rowModifier)
                    }
                }
            }
        }
    }
}

/** Row [row] of an ECG [trace], drawn at [scale]. */
@Composable
private fun EcgBand(bands: Bands, trace: ChartTrace, row: Int, scale: State<BandScale>, heldX: State<Float?>, modifier: Modifier) {
    val index = scale.value.index
    val auto = if (trace.scale == TraceScale.Auto) " " + stringResource(R.string.monitor_auto) else ""
    val gain = plainNumber(ScaleLadder.ECG.mmPerUnit(index))
    val speed = plainNumber(trace.speed.mmPerSecond)
    val label = stringResource(R.string.monitor_ecg_label, plainNumber(ecgMultiple(index)), gain, speed) + auto
    // Where even that does not fit at its smallest: without the multiple, which mm/mV gives too, then without auto.
    val short = stringResource(R.string.monitor_ecg_label_short, gain, speed)
    val shorter = listOf(short + auto, short).distinct().map(::AnnotatedString)
    Band(
        label = { if (row == 0) RowLabel(AnnotatedString(label), bands.color(MonitorColors.Ecg), shorter = shorter) },
        modifier,
        overlay = {
            WaveReadout(
                snapshot = bands.snapshot,
                nowMonoNs = bands.frameClock,
                heldX = heldX,
                channels = listOf(WaveChannel(name = null) { it.ecg }),
                timing = { it.ecgTiming },
                gaps = { it.ecgGaps },
                interruptions = { bands.interruptions.value },
                unit = stringResource(R.string.monitor_uv),
                pxPerMm = bands.pxPerMm,
                mmPerSecond = { trace.speed.mmPerSecond },
                row = row,
                rows = trace.rows,
                display = trace.display,
                color = bands.color(MonitorColors.Ecg),
                description = rowDescription(trace, row),
                modifier = Modifier.fillMaxSize(),
            )
        },
    ) { labelBottom ->
        SweepTrace(
            snapshot = bands.snapshot,
            nowMonoNs = bands.frameClock,
            trace = { it.ecg },
            timing = { it.ecgTiming },
            color = bands.color(MonitorColors.Ecg),
            pxPerMm = bands.pxPerMm,
            mmPerSecond = { trace.speed.mmPerSecond },
            offsetPx = bandOffset(ScaleLadder.ECG, scale, bands.pxPerMm),
            row = row,
            rows = trace.rows,
            display = trace.display,
            modifier = Modifier.fillMaxSize(),
        )
        if (bands.settings.value.calibrationPulse && row == 0) CalibrationPulse(bands, scale, trace.speed, labelBottom, Modifier.fillMaxSize())
    }
}

/**
 * Row [row] of an accelerometer [trace]: [axes] on one scale and around one centre, so with all
 * three each axis keeps its true level (gravity included) relative to the others, and one axis alone
 * is centred on its own.
 */
@Composable
private fun AccBand(bands: Bands, axes: List<AccAxis>, scale: State<BandScale>, trace: ChartTrace, row: Int, heldX: State<Float?>, modifier: Modifier) {
    val title = stringResource(R.string.monitor_acc_label)
    val scaleText = stringResource(R.string.monitor_acc_scale, plainNumber(ScaleLadder.ACC.mmPerUnit(scale.value.index))) +
        " " + stringResource(R.string.monitor_speed, plainNumber(trace.speed.mmPerSecond))
    val auto = if (trace.scale == TraceScale.Auto) " " + stringResource(R.string.monitor_auto) else ""
    fun label(after: String) = buildAnnotatedString {
        withStyle(SpanStyle(color = MonitorColors.Text)) { append(title) }
        for (axis in axes) {
            append(" ")
            withStyle(SpanStyle(color = bands.color(axis.color))) { append(axis.name) }
        }
        withStyle(SpanStyle(color = MonitorColors.Text)) { append(" $after") }
    }
    Band(
        // Where it does not fit at its smallest, without auto.
        label = { if (row == 0) RowLabel(label(scaleText + auto), shorter = listOfNotNull(label(scaleText).takeIf { auto.isNotEmpty() })) },
        modifier,
        overlay = {
            WaveReadout(
                snapshot = bands.snapshot,
                nowMonoNs = bands.frameClock,
                heldX = heldX,
                channels = axes.map { WaveChannel(it.name, it.trace) },
                timing = { it.accTiming },
                gaps = { it.accGaps },
                interruptions = { bands.interruptions.value },
                unit = stringResource(R.string.monitor_mg),
                pxPerMm = bands.pxPerMm,
                mmPerSecond = { trace.speed.mmPerSecond },
                row = row,
                rows = trace.rows,
                display = trace.display,
                color = bands.color(MonitorColors.Text),
                description = rowDescription(trace, row),
                modifier = Modifier.fillMaxSize(),
            )
        },
    ) {
        val offset = bandOffset(ScaleLadder.ACC, scale, bands.pxPerMm)
        for (axis in axes) {
            SweepTrace(
                snapshot = bands.snapshot,
                nowMonoNs = bands.frameClock,
                trace = axis.trace,
                timing = { it.accTiming },
                color = bands.color(axis.color),
                pxPerMm = bands.pxPerMm,
                mmPerSecond = { trace.speed.mmPerSecond },
                offsetPx = offset,
                row = row,
                rows = trace.rows,
                display = trace.display,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private class AccAxis(val signal: TraceSignal, val name: String, val color: Color, val trace: (MonitorSnapshot) -> TraceSnapshot)

private val ACC_AXES = listOf(
    AccAxis(TraceSignal.ACC_X, "X", MonitorColors.AccX) { it.accX },
    AccAxis(TraceSignal.ACC_Y, "Y", MonitorColors.AccY) { it.accY },
    AccAxis(TraceSignal.ACC_Z, "Z", MonitorColors.AccZ) { it.accZ },
)

/** What a screen reader calls row [row] of [trace], beside its label, which is read on its own. */
@Composable
private fun rowDescription(trace: ChartTrace, row: Int): String {
    val chart = stringResource(
        when (trace.signal) {
            TraceSignal.ECG -> R.string.spoken_chart_ecg
            TraceSignal.HR -> R.string.spoken_chart_hr
            TraceSignal.RR -> R.string.spoken_chart_rr
            TraceSignal.ACC, TraceSignal.ACC_X, TraceSignal.ACC_Y, TraceSignal.ACC_Z -> R.string.spoken_chart_acc
        },
    )
    return if (trace.rows == 1) chart else stringResource(R.string.spoken_chart_row, chart, row + 1, trace.rows)
}

/**
 * A heart-rate or RR trace's row label, "HR · bpm · 5m", its span said in words to a screen reader,
 * which can read "5m" as metres (`docs/rules/ui.md`).
 */
@Composable
internal fun TrendRowLabel(trace: ChartTrace, color: Color) {
    val resources = LocalResources.current
    val label = if (trace.signal == TraceSignal.RR) R.string.monitor_rr_trend else R.string.monitor_hr_trend
    RowLabel(
        AnnotatedString(resources.getString(label, Durations.short(resources, trace.span.ms))),
        color,
        spoken = resources.getString(label, Durations.spoken(resources, trace.span.ms)),
    )
}

/** The axes an accelerometer trace of [signal] draws: all three, or the one it shows. */
private fun accAxes(signal: TraceSignal): List<AccAxis> = if (signal == TraceSignal.ACC) ACC_AXES else ACC_AXES.filter { it.signal == signal }

/** The lines a waveform trace of [signal] draws, which its automatic scale fits: the ECG, or the accelerometer's axes it shows. */
private fun waveLines(signal: TraceSignal): (MonitorSnapshot) -> List<TraceSnapshot> =
    if (signal == TraceSignal.ECG) { snapshot -> listOf(snapshot.ecg) } else { snapshot -> accAxes(signal).map { it.trace(snapshot) } }

/** The timing of the stream a waveform trace of [signal] draws, which places its sweep's cursor. */
private fun waveTiming(signal: TraceSignal): (MonitorSnapshot) -> FrameTiming? =
    if (signal == TraceSignal.ECG) { snapshot -> snapshot.ecgTiming } else { snapshot -> snapshot.accTiming }

/** How far above a band's middle line a sample is drawn, at the band's current scale. */
private fun bandOffset(ladder: ScaleLadder, scale: State<BandScale>, pxPerMm: Float): (Int) -> Float = { value ->
    val current = scale.value
    (value - current.centre) * ladder.mmPerSample(current.index) * pxPerMm
}

/**
 * One waveform band: its traces across the full width, the label at the top left and a thin rule
 * below. Where the chart reaches under the camera cut-out, the label moves right of the camera if
 * it would be under it, and what is drawn inside reads the cut-out in the band's own coordinates
 * from [LocalCutout], to move clear of it the same way. [content] is given how far down the label
 * reaches, in px, which follows the text size. [overlay], the reading under a held finger, is drawn
 * over everything, the label included, so the label never covers the value read. The label ends
 * [labelEnd] from the band's right edge, clear of what is written there, as a heart-rate row's scale.
 */
@Composable
private fun Band(
    label: @Composable () -> Unit,
    modifier: Modifier,
    overlay: @Composable () -> Unit = {},
    labelEnd: Dp = LABEL_START,
    content: @Composable (labelBottom: Float) -> Unit,
) {
    val cutoutInWindow = LocalCutout.current
    var bandInWindow by remember { mutableStateOf(Rect.Zero) }
    var labelSize by remember { mutableStateOf(IntSize.Zero) }
    val cutout = remember(cutoutInWindow, bandInWindow) {
        cutoutInWindow.map { it.translate(-bandInWindow.left, -bandInWindow.top) }
    }
    val density = LocalDensity.current
    val labelShift = with(density) {
        val start = LABEL_START.toPx()
        val top = LABEL_TOP.toPx()
        clearanceRight(Rect(start, top, start + labelSize.width, top + labelSize.height), cutout, CUTOUT_GAP.toPx()).toDp()
    }
    Box(modifier.fillMaxWidth().onGloballyPositioned { bandInWindow = it.boundsInWindow() }) {
        CompositionLocalProvider(LocalCutout provides cutout) {
            content(with(density) { LABEL_TOP.toPx() } + labelSize.height)
        }
        Box(Modifier.padding(start = LABEL_START + labelShift, top = LABEL_TOP, end = labelEnd).onSizeChanged { labelSize = it }) { label() }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(MonitorColors.Divider))
        overlay()
    }
}

private val LABEL_START = 8.dp
private val LABEL_TOP = 2.dp

/**
 * The least height of a row of the chart (decision `0137`): as tall as a target on the monitor's bars
 * ([TARGET_SIZE]). Below it the row's label lies over most of its trace; where the chart has less than
 * this for each row, traces give way ([tracesShown]), and the chart keeps this much for one row of ECG
 * however short the window ([MonitorColumn]).
 */
internal val LEAST_ROW = 48.dp

/**
 * How wide the black stroke around each letter of the chart's text is. The stroke is centred on
 * the letter's edge, so the dark rim it leaves outside the letter is half this.
 */
internal val TEXT_OUTLINE = 2.dp

/**
 * A row's label: [text], in [color] or its own spans' colours, over the same letters stroked in
 * the monitor's black [TEXT_OUTLINE] wide, so a busy trace under it stops just short of each
 * letter rather than running through it. The outline is not read out, so a screen reader reads the
 * label once, as [spoken] where given. It keeps to one line, with smaller letters where the row is too
 * narrow for it at the device's text size: on a second line it would lie on the trace. Where even at its
 * smallest it does not fit, the first of [shorter] that does stands in for it, heard as the whole label,
 * so that the label is never cut inside a number and its unit (decision `0137`); only the last, where
 * none fits, is still cut.
 */
@Composable
private fun RowLabel(text: AnnotatedString, color: Color = Color.Unspecified, spoken: String? = null, shorter: List<AnnotatedString> = emptyList()) {
    val style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonitorMono)
    val outline = Stroke(width = with(LocalDensity.current) { TEXT_OUTLINE.toPx() }, join = StrokeJoin.Round)
    // Both are given the same room, so they come out the same size.
    val size = TextAutoSize.StepBased(minFontSize = SMALLEST_LABEL, maxFontSize = style.fontSize, stepSize = 0.25.sp)
    BoxWithConstraints {
        val measurer = rememberTextMeasurer()
        val smallest = style.copy(fontSize = SMALLEST_LABEL)
        val shown = labelThatFits(listOf(text) + shorter, constraints.maxWidth) { measurer.measure(it, smallest, maxLines = 1, softWrap = false).size.width }
        val heard = spoken ?: text.text.takeIf { shown != text }
        // The letters alone, without the spans' colours, so the whole outline is black.
        Text(
            shown.text,
            color = MonitorColors.Background,
            style = style.copy(drawStyle = outline),
            autoSize = size,
            softWrap = false,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Text(
            shown,
            color = color,
            style = style,
            autoSize = size,
            softWrap = false,
            maxLines = 1,
            modifier = if (heard != null) Modifier.semantics { contentDescription = heard } else Modifier,
        )
    }
}

/**
 * The first of [labels], the whole one first and then each shorter one, as wide as [width] gives at the
 * smallest a label is drawn, that fits in [room]; the last where none does.
 */
internal fun <T> labelThatFits(labels: List<T>, room: Int, width: (T) -> Int): T = labels.firstOrNull { width(it) <= room } ?: labels.last()

/** The smallest a row's label is drawn, a little over half its usual size. */
private val SMALLEST_LABEL = 6.sp

/** How far clear of the camera cut-out a label or the calibration pulse is kept. */
internal val CUTOUT_GAP = 4.dp

/** Where the calibration pulse starts, from the band's left edge, and how far its feet reach either side. */
private const val PULSE_LEFT_MM = 3f
private const val PULSE_FOOT_MM = 1.5f

/** The calibration pulse lasts 0.2 s, as on ECG paper. */
private const val PULSE_SECONDS = 0.2f

/**
 * The 1 mV calibration pulse, 0.2 s wide, at the trace's current [scale] and [speed], drawn over
 * the left of the trace. It rises from the line where the trace draws 0 mV, so a wave can be held
 * up against it: the band's middle at a fixed gain with its baseline at zero, and wherever the band
 * has moved to follow the trace otherwise. If 0 mV is off the band it stands on the edge instead,
 * and where 1 mV is taller than the room under the label, which ends at [labelBottom], its top is
 * cut there and marked as clipped, like the trace. A row with no room under its label has no pulse.
 */
@Composable
private fun CalibrationPulse(bands: Bands, scale: State<BandScale>, speed: SweepSpeed, labelBottom: Float, modifier: Modifier) {
    val cutout = LocalCutout.current
    // The ECG trace's own colour, muted with it in the past.
    val color = bands.color(MonitorColors.Ecg)
    Canvas(modifier) {
        val current = scale.value
        val pxPerMicrovolt = ScaleLadder.ECG.mmPerSample(current.index) * bands.pxPerMm
        val room = pulseRoom(size.height, labelBottom, PULSE_GAP.toPx()) ?: return@Canvas
        // Where 0 µV is drawn: the inverse of bandOffset for a value of zero.
        val zero = (size.height / 2f + current.centre * pxPerMicrovolt).coerceIn(room)
        val height = 1_000 * pxPerMicrovolt
        val top = maxOf(zero - height, room.start)
        val foot = PULSE_FOOT_MM * bands.pxPerMm
        val width = PULSE_SECONDS * speed.mmPerSecond * bands.pxPerMm
        val nominalLeft = PULSE_LEFT_MM * bands.pxPerMm
        // Moved right of the camera cut-out if it would be under it.
        val left = nominalLeft + clearanceRight(Rect(nominalLeft - foot, top, nominalLeft + width + foot, zero), cutout, CUTOUT_GAP.toPx())
        val right = left + width
        val path = Path().apply {
            moveTo(left - foot, zero)
            lineTo(left, zero)
            lineTo(left, top)
            lineTo(right, top)
            lineTo(right, zero)
            lineTo(right + foot, zero)
        }
        drawPath(path, color.copy(alpha = 0.6f), style = Stroke(width = 1.dp.toPx()))
        if (zero - height < room.start) {
            drawLine(MonitorColors.Clipped, Offset(left, top), Offset(right, top), strokeWidth = 1.dp.toPx())
        }
    }
}

/** Between the calibration pulse and the label above it, and between it and the rule below. */
private val PULSE_GAP = 2.dp

/**
 * From where to where, down a row [height] px tall, its calibration pulse may be drawn: under the
 * label, which ends at [labelBottom], and above the row's foot, [gap] from either. Null where the
 * label leaves no room, as in a row of a chart set to many of them.
 */
internal fun pulseRoom(height: Float, labelBottom: Float, gap: Float): ClosedFloatingPointRange<Float>? =
    (labelBottom + gap..height - gap).takeIf { it.start < it.endInclusive }

/**
 * A waveform trace's scale on [ladder], as [trace] sets it: chosen by [AutoScale] from the trace's
 * [lines] to fit a row [bandMm] tall; or fixed at a [TraceScale.Step], its band following the trace as
 * an automatic one does or fixed at zero, as its [ChartTrace.baseline] says (decision `0117`).
 *
 * As it starts, and whenever [view] changes, the view's content having been replaced all at once, it
 * fits what the row shows then: the moments of a strip [bandWidthMm] wide at the trace's speed, on the
 * [rows] it is drawn on, up to the cursor, which [timing] and [clock] place (decision `0118`). Otherwise
 * it follows the live rule from the step it has, keeping its step while [scrubbing]. Worked out again
 * whenever the lines, the row or [view] change. Saved across the activity being recreated, such as on rotation, so
 * where the band sits does not start over. Auto scaling and a band following the trace run only while
 * the screen is showing.
 */
@Composable
private fun rememberBandScale(
    snapshot: State<MonitorSnapshot>,
    ladder: ScaleLadder,
    trace: ChartTrace,
    bandMm: () -> Float,
    bandWidthMm: () -> Float,
    rows: () -> Int,
    clock: State<Long>,
    view: State<Int>,
    scrubbing: State<Boolean>,
    lines: (MonitorSnapshot) -> List<TraceSnapshot>,
    timing: (MonitorSnapshot) -> FrameTiming?,
): State<BandScale> {
    val fixedIndex = (trace.scale as? TraceScale.Step)?.index ?: ladder.standardIndex
    val auto = trace.scale == TraceScale.Auto
    val follows = trace.bandFollowsTrace
    val scale = rememberSaveable(stateSaver = BandScaleSaver) { mutableStateOf(BandScale(fixedIndex, centre = 0)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    // Its speed, rows and display, read as it fits, so changing them does not start the scale again.
    val latest by rememberUpdatedState(trace)
    val rowsNow by rememberUpdatedState(rows)
    LaunchedEffect(auto, fixedIndex, follows, lifecycleOwner) {
        if (!follows) {
            scale.value = BandScale(fixedIndex, centre = 0)
            return@LaunchedEffect
        }
        val autoScale = AutoScale(ladder, initial = scale.value)

        // The moments the row shows: a strip of its width at its speed, folded across its rows, up to its cursor.
        fun shownNs(shown: MonitorSnapshot): LongRange? {
            val frameTiming = timing(shown) ?: return null
            val widthMm = bandWidthMm()
            if (widthMm <= 0f) return null
            val shownStrip =
                TraceStrip(Sweep.cursorNs(frameTiming, clock.value), Sweep.windowNs(widthMm, latest.speed.mmPerSecond), rowsNow(), latest.display)
            return shownStrip.fromNs + 1..shownStrip.newestNs
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // snapshotFlow runs the block again whenever a state it read changes, here the samples read,
            // the row's height, the view and whether the timeline is dragged, and skips results equal to
            // the last. The clock is read only as the scale fits, so a frame of the screen alone does not
            // run it.
            snapshotFlow { BandInputs(snapshot.value, bandMm(), view.value, scrubbing.value) }.collect { inputs ->
                scale.value = autoScale.show(
                    lines(inputs.snapshot),
                    inputs.bandMm,
                    shownNs(inputs.snapshot),
                    inputs.view,
                    inputs.scrubbing,
                    fixedIndex = if (auto) null else fixedIndex,
                )
            }
        }
    }
    return scale
}

/** What a waveform's scale is worked out again from, whenever any of it changes. */
private data class BandInputs(val snapshot: MonitorSnapshot, val bandMm: Float, val view: Int, val scrubbing: Boolean)

private val BandScaleSaver = listSaver(
    save = { listOf(it.index, it.centre) },
    restore = { BandScale(index = it[0], centre = it[1]) },
)

/**
 * While [on], the screen stays on, past the device's own screen timeout, for as long as this
 * window shows; it goes off as usual once [on] goes off or the monitor closes.
 */
@Composable
internal fun KeepScreenOnWhile(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/**
 * Hides the system status bar while the monitor is on screen, so the traces get its height; the
 * top bar shows the time and battery instead. A swipe from the top edge shows it for a moment.
 *
 * Called inside a dialog or a sheet, which has a window of its own, it hides the bar in that
 * window: Material 3's sheet otherwise keeps the system bars visible for its window
 * (`ModalBottomSheet.android.kt`, material3 1.5.0 source), which brought the bar back and moved the
 * monitor down behind it. A dialog's window goes when the dialog closes, so the bar is not shown
 * again for it.
 */
@Composable
internal fun HideStatusBar() {
    val view = LocalView.current
    DisposableEffect(view) {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        val window = dialogWindow ?: generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, if (dialogWindow != null) it.decorView else view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.statusBars())
        onDispose { if (dialogWindow == null) controller?.show(WindowInsetsCompat.Type.statusBars()) }
    }
}

/** Physical scale from the density the device reports, so 25 mm/s is 25 millimetres on the glass. */
@Composable
private fun rememberPxPerMm(): Float {
    val metrics = LocalResources.current.displayMetrics
    return remember(metrics.xdpi, metrics.ydpi) { (metrics.xdpi + metrics.ydpi) / 2f / 25.4f }
}

/**
 * Row [row] of a heart-rate or RR [trace], with its label given once, on its first row. A line
 * breaks after [TREND_JOIN_NS] without a value, as heart rate comes about once a second. A finger
 * held on the chart, at [heldX] across it, reads the value there, in [unit] (see [TrendReadout]).
 */
@Composable
private fun TrendBand(
    unit: String,
    filter: TrendFilter,
    trends: () -> List<TrendSnapshot>,
    bands: Bands,
    trace: ChartTrace,
    row: Int,
    color: Color,
    dots: Boolean,
    heldX: State<Float?>,
    modifier: Modifier,
) {
    // The label ends where the scale's ends start, at the row's right, which it used to run over where the row
    // was narrow: "15m" over "90", in a window 229 dp wide at a text size of 2.0 (decision 0137).
    val scaleWidth = with(LocalDensity.current) { rememberScaleWidth(trace.signal).toDp() }
    Band(
        label = { if (row == 0) TrendRowLabel(trace, color) },
        modifier,
        labelEnd = scaleWidth,
        overlay = {
            TrendReadout(
                trends,
                bands.frameClock,
                heldX,
                trace,
                row,
                unit,
                filter,
                wallMsAt = { monoNs -> bands.trends.value.header?.let { wallMsAt(it, monoNs) } },
                interruptions = { bands.interruptions.value },
                color = color,
                description = rowDescription(trace, row),
                modifier = Modifier.fillMaxSize(),
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            TrendTrace(
                trends, bands.frameClock, trace, row, color, dots, maxJoinNs = TREND_JOIN_NS, filter = filter,
                hold = bands.holdOf(
                    trace,
                ),
                modifier = Modifier.fillMaxSize(),
            )
            if (row == 0) EarlierTrendsNote(bands.earlier.value, bands.trends.value.malformedLines, color, showReading = !bands.finished)
        }
    }
}

private const val TREND_JOIN_NS = 10_000_000_000L

/**
 * How the history of the segments a recording continues stands, on a heart-rate or RR graph: while
 * it is read, how far, as a bar and a percentage, unless not [showReading]; once read, how many
 * earlier segments could not be, so a stretch missing for that reason never passes for a quiet one;
 * and how many lines could not be read, in those segments and the running one's [runningMalformedLines].
 */
@Composable
private fun BoxScope.EarlierTrendsNote(earlier: EarlierTrends, runningMalformedLines: Int, color: Color, showReading: Boolean) {
    if (earlier is EarlierTrends.Reading) {
        if (showReading) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.monitor_trend_reading, (earlier.fraction * 100).roundToInt()),
                    color = MonitorColors.Secondary,
                    fontFamily = MonitorMono,
                    style = MaterialTheme.typography.labelSmall,
                )
                LinearProgressIndicator(
                    progress = { earlier.fraction },
                    modifier = Modifier.padding(top = 4.dp).width(160.dp),
                    color = color,
                    trackColor = MonitorColors.Divider,
                )
            }
        }
        return
    }
    val read = earlier as? EarlierTrends.Read
    val unreadable = read?.unreadable ?: 0
    val malformedLines = (read?.malformedLines ?: 0) + runningMalformedLines
    if (unreadable == 0 && malformedLines == 0) return
    Column(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 2.dp)) {
        if (unreadable > 0) {
            Text(
                pluralStringResource(R.plurals.monitor_trend_unreadable, unreadable, unreadable),
                color = MonitorColors.Warning,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (malformedLines > 0) {
            Text(
                pluralStringResource(R.plurals.monitor_lines_unreadable, malformedLines, malformedLines),
                color = MonitorColors.Warning,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
