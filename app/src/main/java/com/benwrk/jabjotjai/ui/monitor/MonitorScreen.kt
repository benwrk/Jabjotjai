package com.benwrk.jabjotjai.ui.monitor

import android.app.Activity
import android.content.ContextWrapper
import android.os.SystemClock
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.monitor.AutoScale
import com.benwrk.jabjotjai.monitor.BandScale
import com.benwrk.jabjotjai.monitor.ChartGraph
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.EarlierTrends
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.MonitorViewModel
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.monitor.RowSignal
import com.benwrk.jabjotjai.monitor.ScaleLadder
import com.benwrk.jabjotjai.monitor.SweepSpeed
import com.benwrk.jabjotjai.monitor.TraceSnapshot
import com.benwrk.jabjotjai.monitor.TrendFilter
import com.benwrk.jabjotjai.monitor.TrendSnapshot
import com.benwrk.jabjotjai.monitor.chartGraphs
import com.benwrk.jabjotjai.monitor.heartRateFilter
import com.benwrk.jabjotjai.monitor.positionNs
import com.benwrk.jabjotjai.monitor.rrFilter
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** How often an automatic scale looks at its trace again. */
private const val AUTO_SCALE_TICK_MS = 250L

/** The height a band's label takes at its top, which the calibration pulse stays below. */
private val LABEL_SPACE = 20.dp

/**
 * The live monitor, laid out like a bedside patient monitor: waveforms sweeping on black, with the
 * heart-rate numeric in the same colour as the ECG. Landscape puts the numerics on the right;
 * portrait puts them above the waveforms.
 */
@Composable
fun MonitorScreen(
    viewModel: MonitorViewModel,
    running: CaptureState.Running,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Monitor(viewModel, running.sensorId, running.sensorName, running.file.nameWithoutExtension, viewed = null, onStop = onStop, onBack = {}, modifier)
}

/**
 * The monitor playing back the finished [recording] from [viewModel], the viewer's (`docs/spec.md`
 * 0.8 item 11): as the running recording's past is played, from its start to its end, under a bar
 * that names it. It has no LIVE and no Stop, and the beat beep does not follow it. Until its
 * segments have been read, it shows how far that has got.
 */
@Composable
fun ViewerScreen(
    viewModel: MonitorViewModel,
    recording: Recording,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(recording) { viewModel.view(recording) }
    Monitor(viewModel, recording.sensor.id, recording.sensor.name, recording.segments.last().id, viewed = recording, onStop = null, onBack = onBack, modifier)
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
    modifier: Modifier,
) {
    val finished = viewed != null
    KeepScreenOn()
    HideStatusBar()
    // The beep follows the monitor only for the running recording.
    if (!finished) ReportMonitorVisible()
    val liveWaves = viewModel.snapshot.collectAsState()
    val live = viewModel.live.collectAsState()
    val replay = viewModel.replay.collectAsState()
    val replayReady = viewModel.replayReady.collectAsState()
    val playback = viewModel.playback.collectAsState()
    val readError by viewModel.readError.collectAsState()
    val beepError by Capture.beepError.collectAsState()
    val settings = viewModel.displaySettings.collectAsState()
    MediaVolumeKeys(enabled = settings.value.beep && !finished)
    val frameClock = rememberFrameClock()
    val secondsClock = rememberSecondsClock()
    val pxPerMm = rememberPxPerMm()

    // What is drawn follows the playhead: the live readers at live, the past reader otherwise.
    // derivedStateOf makes these states that change only when their source does.
    val displayClock = remember { derivedStateOf { playback.value.positionNs(frameClock.value) } }
    // Just after leaving live, the live readings hold the moment until the past reader has it.
    val showLive = remember { derivedStateOf { playback.value is Playback.Live || !replayReady.value } }
    val waves = remember { derivedStateOf { if (showLive.value) liveWaves.value else replay.value } }
    val vitals = remember { derivedStateOf { if (showLive.value) live.value.snapshot else replay.value } }

    // The height of each signal's shortest graph, which its automatic scale fits the trace to.
    val bandMm = remember { RowSignal.entries.associateWith { mutableFloatStateOf(0f) } }
    val ecgScale = rememberBandScale(waves, ScaleLadder.ECG, settings.value.ecgAuto, settings.value.ecgGainIndex, bandMm.getValue(RowSignal.ECG)) {
        listOf(it.ecg)
    }
    val accScale = rememberBandScale(waves, ScaleLadder.ACC, settings.value.accAuto, settings.value.accScaleIndex, bandMm.getValue(RowSignal.ACC)) {
        listOf(it.accX, it.accY, it.accZ)
    }
    // A single axis has a scale of its own, so it is centred on its own level rather than all three's.
    val axisScales = ACC_AXES.associate { axis ->
        axis.signal to rememberBandScale(waves, ScaleLadder.ACC, settings.value.accAuto, settings.value.accScaleIndex, bandMm.getValue(axis.signal)) {
            listOf(axis.trace(it))
        }
    }
    var showDisplaySheet by rememberSaveable { mutableStateOf(false) }
    // Locked against stray touches, as during exercise (see LockLayer), and kept so across a rotation.
    var locked by rememberSaveable { mutableStateOf(false) }
    var lockSlot by remember { mutableStateOf(Rect.Zero) }
    DimWhile(locked && settings.value.dimWhenLocked)
    HideNavigationWhile(locked)

    // Every argument is a remembered state object, so one holder serves for as long as the scale holds.
    val scales = mapOf(RowSignal.ECG to ecgScale, RowSignal.ACC to accScale) + axisScales
    // Heart-rate and RR rows draw on the capture service's reading, which holds their whole history.
    // A finished recording's whole history is in its earlier trends.
    val trends = remember { derivedStateOf { live.value.snapshot } }
    // The history of the segments this recording continues: only ever this segment's, never a late
    // result for another.
    val earlierTrends = viewModel.earlierTrends.collectAsState()
    val earlier = remember(segment) { derivedStateOf { earlierTrends.value.takeIf { it.segment == segment } ?: EarlierTrends.None } }
    val viewing = viewModel.viewing.collectAsState().value?.takeIf { it.recording.id == viewed?.id }
    // The whole recording's start, once its earlier segments are read; until then, this segment's.
    // A finished recording's, only once all its segments are read: until then nothing moves.
    val captureStartNs = if (finished) {
        viewing?.takeIf { it.read is EarlierTrends.Read }?.startNs
    } else {
        (earlier.value as? EarlierTrends.Read)?.segments?.firstOrNull()?.startNs ?: live.value.snapshot.header?.start?.monoNs
    }
    // Where the timeline ends: now, or a finished recording's last line.
    val timelineEndNs = viewing?.endNs ?: secondsClock.value
    val bands = remember(pxPerMm, segment) { Bands(waves, trends, earlier, displayClock, pxPerMm, settings, scales, bandMm, finished) }
    val playheadAtSecond = playback.value.positionNs(secondsClock.value)
    // The system bars and the camera cut-out, which every other screen keeps clear of whole. Here the
    // monitor, if set to, reaches under the cut-out from edge to edge, the bars above and below the
    // chart kept in from a side the camera overlaps (see ClearOfCutout) and the chart's labels moved
    // clear of it (see Band).
    val safe = ScaffoldDefaults.contentWindowInsets
    val underCutout = settings.value.chartUnderCutout
    val sides = (if (underCutout) WindowInsets.systemBars else safe).only(WindowInsetsSides.Horizontal)
    val cutout = if (underCutout) rememberCutoutInWindow() else emptyList()
    BoxWithConstraints(modifier.fillMaxSize().background(MonitorColors.Background).windowInsetsPadding(safe.only(WindowInsetsSides.Vertical))) {
        val wide = maxWidth >= WIDE_TOP_BAR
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
        CompositionLocalProvider(LocalCutout provides cutout) {
            // While locked, a screen reader cannot reach the controls under the lock either.
            Column(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics {} else Modifier)) {
                if (viewed != null) {
                    ClearOfCutout(Modifier.fillMaxWidth().windowInsetsPadding(sides)) {
                        ViewingBar(viewed.startWallMs, unreadable = (earlier.value as? EarlierTrends.Read)?.unreadable ?: 0, onBack = onBack)
                    }
                }
                ClearOfCutout(Modifier.fillMaxWidth().windowInsetsPadding(sides)) {
                    MonitorTopBar(
                        sensorId = sensorId,
                        sensorName = sensorName,
                        live = if (finished) null else live.value.snapshot,
                        vitals = vitals,
                        frameClock = displayClock,
                        playheadNs = playheadAtSecond,
                        beepError = if (finished) null else beepError,
                        wide = wide,
                        onStop = onStop,
                        locked = locked,
                        onLock = { locked = true },
                        onLockPlaced = { lockSlot = it },
                    )
                }
                (readError ?: live.value.readError)?.let {
                    Text(
                        stringResource(R.string.monitor_read_error, it),
                        color = MonitorColors.Alarm,
                        modifier = Modifier.windowInsetsPadding(sides).padding(horizontal = 12.dp),
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(sides)) {
                    Waveforms(bands, Modifier.fillMaxSize())
                    val reading = earlier.value as? EarlierTrends.Reading
                    if (finished && reading != null) ViewingProgress(reading.fraction, Modifier.align(Alignment.Center))
                }
                ClearOfCutout(Modifier.fillMaxWidth().windowInsetsPadding(sides).then(aboveNavigation)) {
                    PlaybackBar(
                        playback = playback.value,
                        startNs = captureStartNs,
                        nowNs = secondsClock.value,
                        endNs = timelineEndNs,
                        recordingSeconds = captureStartNs?.let { ((timelineEndNs - it) / 1_000_000_000L).coerceAtLeast(0) },
                        finished = finished,
                        settings = settings.value,
                        onSettings = viewModel::updateDisplaySettings,
                        onOpenSettings = { showDisplaySheet = true },
                        onTogglePause = viewModel::togglePause,
                        onScrub = viewModel::scrub,
                        onSeek = viewModel::endScrub,
                        onSpeed = viewModel::setSpeed,
                        onLive = viewModel::goLive,
                        onJump = viewModel::jump,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (locked) LockLayer(lockSlot, onUnlock = { locked = false })
    }

    if (showDisplaySheet) {
        DisplaySheet(
            settings = settings.value,
            ecgIndex = ecgScale.value.index,
            accIndex = accScale.value.index,
            onChange = viewModel::updateDisplaySettings,
            onDismiss = { showDisplaySheet = false },
        )
    }
}

/** What the waveform bands draw from, gathered so the two layouts pass one value. */
private class Bands(
    val snapshot: State<MonitorSnapshot>,
    val trends: State<MonitorSnapshot>,
    val earlier: State<EarlierTrends>,
    val frameClock: State<Long>,
    val pxPerMm: Float,
    val settings: State<DisplaySettings>,
    val scales: Map<RowSignal, State<BandScale>>,
    val bandMm: Map<RowSignal, MutableFloatState>,
    /** A finished recording, whose reading shows over the whole chart rather than on each trend row. */
    val finished: Boolean,
) {
    val ecgScale: State<BandScale> get() = scales.getValue(RowSignal.ECG)

}

/**
 * The chart: its graphs top to bottom (see [chartGraphs]), each as tall as its rows. Each signal's
 * automatic scale fits its shortest graph, so the trace fits in every graph of it. A cascade's
 * label and calibration pulse are drawn once, on its top graph, where its strip starts. A finger
 * held anywhere on it is read by every graph at once, each at that place across it (see [holdToRead]).
 */
@Composable
private fun Waveforms(bands: Bands, modifier: Modifier) {
    val graphs = chartGraphs(bands.settings.value.rows)
    val heightsMm = remember(graphs) { mutableStateMapOf<Int, Float>() }
    val heldX = remember { mutableStateOf<Float?>(null) }
    Column(modifier.holdToRead(heldX)) {
        graphs.forEachIndexed { index, graph ->
            val graphModifier = Modifier.weight(graph.rows.toFloat()).onSizeChanged { size ->
                heightsMm[index] = size.height / bands.pxPerMm
                bands.bandMm.getValue(graph.signal).floatValue =
                    graphs.indices.filter { graphs[it].signal == graph.signal }.minOf { heightsMm[it] ?: Float.MAX_VALUE }
            }
            when (graph.signal) {
                RowSignal.ECG -> EcgBand(bands, graph, heldX, graphModifier)
                RowSignal.HR -> TrendBand(
                    stringResource(R.string.monitor_hr_trend, graph.span.minutes), stringResource(R.string.monitor_bpm), bands.settings.value.heartRateFilter, { listOfNotNull((bands.earlier.value as? EarlierTrends.Read)?.heartRate, bands.trends.value.heartRateTrend) }, bands, graph,
                    MonitorColors.Ecg, step = 10, minRange = 40, dots = false, heldX, graphModifier,
                )
                RowSignal.RR -> TrendBand(
                    stringResource(R.string.monitor_rr_trend, graph.span.minutes), stringResource(R.string.monitor_ms), bands.settings.value.rrFilter, { listOfNotNull((bands.earlier.value as? EarlierTrends.Read)?.rr, bands.trends.value.rrTrend) }, bands, graph,
                    MonitorColors.Text, step = 100, minRange = 400, dots = true, heldX, graphModifier,
                )
                RowSignal.ACC -> AccBand(bands, ACC_AXES, bands.scales.getValue(RowSignal.ACC), graph, heldX, graphModifier)
                else -> {
                    val axis = ACC_AXES.first { it.signal == graph.signal }
                    AccBand(bands, listOf(axis), bands.scales.getValue(axis.signal), graph, heldX, graphModifier)
                }
            }
        }
    }
}

@Composable
private fun EcgBand(bands: Bands, graph: ChartGraph, heldX: State<Float?>, modifier: Modifier) {
    val scale = bands.ecgScale.value
    val gain = ScaleLadder.ECG.mmPerUnit(scale.index)
    val label = stringResource(
        R.string.monitor_ecg_label,
        plainNumber(ecgMultiple(scale.index)),
        plainNumber(gain),
        plainNumber(graph.speed.mmPerSecond),
    ) + if (bands.settings.value.ecgAuto) " " + stringResource(R.string.monitor_auto) else ""
    Band(
        label = { if (graph.cascadeIndex == 0) Text(label, color = MonitorColors.Ecg, fontFamily = MonitorMono, style = MaterialTheme.typography.labelSmall) },
        modifier,
        overlay = {
            WaveReadout(
                snapshot = bands.snapshot,
                nowMonoNs = bands.frameClock,
                heldX = heldX,
                channels = listOf(WaveChannel(name = null) { it.ecg }),
                timing = { it.ecgTiming },
                gaps = { it.ecgGaps },
                unit = stringResource(R.string.monitor_uv),
                pxPerMm = bands.pxPerMm,
                mmPerSecond = { graph.speed.mmPerSecond },
                cascadeIndex = graph.cascadeIndex,
                cascadeSize = graph.cascadeSize,
                color = MonitorColors.Ecg,
                modifier = Modifier.fillMaxSize(),
            )
        },
    ) {
        SweepTrace(
            snapshot = bands.snapshot,
            nowMonoNs = bands.frameClock,
            trace = { it.ecg },
            timing = { it.ecgTiming },
            color = MonitorColors.Ecg,
            pxPerMm = bands.pxPerMm,
            mmPerSecond = { graph.speed.mmPerSecond },
            offsetPx = bandOffset(ScaleLadder.ECG, bands.ecgScale, bands.pxPerMm),
            cascadeIndex = graph.cascadeIndex,
            cascadeSize = graph.cascadeSize,
            modifier = Modifier.fillMaxSize(),
        )
        if (bands.settings.value.calibrationPulse && graph.cascadeIndex == 0) CalibrationPulse(bands, graph.speed, Modifier.fillMaxSize())
    }
}

/**
 * The accelerometer: [axes] on one scale and around one centre, so with all three each axis keeps
 * its true level (gravity included) relative to the others, and one axis alone is centred on its own.
 */
@Composable
private fun AccBand(bands: Bands, axes: List<AccAxis>, bandScale: State<BandScale>, graph: ChartGraph, heldX: State<Float?>, modifier: Modifier) {
    val scale = bandScale.value
    val title = stringResource(R.string.monitor_acc_label)
    val scaleText = stringResource(R.string.monitor_acc_scale, plainNumber(ScaleLadder.ACC.mmPerUnit(scale.index))) +
        " " + stringResource(R.string.monitor_speed, plainNumber(graph.speed.mmPerSecond)) +
        if (bands.settings.value.accAuto) " " + stringResource(R.string.monitor_auto) else ""
    val label = buildAnnotatedString {
        withStyle(SpanStyle(color = MonitorColors.Text)) { append(title) }
        for (axis in axes) {
            append(" ")
            withStyle(SpanStyle(color = axis.color)) { append(axis.name) }
        }
        withStyle(SpanStyle(color = MonitorColors.Text)) { append(" $scaleText") }
    }
    Band(
        label = { if (graph.cascadeIndex == 0) Text(label, fontFamily = MonitorMono, style = MaterialTheme.typography.labelSmall) },
        modifier,
        overlay = {
            WaveReadout(
                snapshot = bands.snapshot,
                nowMonoNs = bands.frameClock,
                heldX = heldX,
                channels = axes.map { WaveChannel(it.name, it.trace) },
                timing = { it.accTiming },
                gaps = { it.accGaps },
                unit = stringResource(R.string.monitor_mg),
                pxPerMm = bands.pxPerMm,
                mmPerSecond = { graph.speed.mmPerSecond },
                cascadeIndex = graph.cascadeIndex,
                cascadeSize = graph.cascadeSize,
                color = MonitorColors.Text,
                modifier = Modifier.fillMaxSize(),
            )
        },
    ) {
        val offset = bandOffset(ScaleLadder.ACC, bandScale, bands.pxPerMm)
        for (axis in axes) {
            SweepTrace(
                snapshot = bands.snapshot,
                nowMonoNs = bands.frameClock,
                trace = axis.trace,
                timing = { it.accTiming },
                color = axis.color,
                pxPerMm = bands.pxPerMm,
                mmPerSecond = { graph.speed.mmPerSecond },
                offsetPx = offset,
                cascadeIndex = graph.cascadeIndex,
                cascadeSize = graph.cascadeSize,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private class AccAxis(val signal: RowSignal, val name: String, val color: Color, val trace: (MonitorSnapshot) -> TraceSnapshot)

private val ACC_AXES = listOf(
    AccAxis(RowSignal.ACC_X, "X", MonitorColors.AccX) { it.accX },
    AccAxis(RowSignal.ACC_Y, "Y", MonitorColors.AccY) { it.accY },
    AccAxis(RowSignal.ACC_Z, "Z", MonitorColors.AccZ) { it.accZ },
)

/** How far above a band's middle line a sample is drawn, at the band's current scale. */
private fun bandOffset(ladder: ScaleLadder, scale: State<BandScale>, pxPerMm: Float): (Int) -> Float = { value ->
    val current = scale.value
    (value - current.centre) * ladder.mmPerSample(current.index) * pxPerMm
}

/**
 * One waveform band: its traces across the full width, the label at the top left and a thin rule
 * below. Where the chart reaches under the camera cut-out, the label moves right of the camera if
 * it would be under it, and what is drawn inside reads the cut-out in the band's own coordinates
 * from [LocalCutout], to move clear of it the same way. [overlay], the reading under a held finger,
 * is drawn over everything, the label included, so the label never covers the value read.
 */
@Composable
private fun Band(label: @Composable () -> Unit, modifier: Modifier, overlay: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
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
            content()
        }
        Box(Modifier.padding(start = LABEL_START + labelShift, top = LABEL_TOP).onSizeChanged { labelSize = it }) { label() }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(MonitorColors.Divider))
        overlay()
    }
}

private val LABEL_START = 8.dp
private val LABEL_TOP = 2.dp

/** How far clear of the camera cut-out a label or the calibration pulse is kept. */
internal val CUTOUT_GAP = 4.dp

/** Where the calibration pulse starts, from the band's left edge, and how far its feet reach either side. */
private const val PULSE_LEFT_MM = 3f
private const val PULSE_FOOT_MM = 1.5f

/** The calibration pulse lasts 0.2 s, as on ECG paper. */
private const val PULSE_SECONDS = 0.2f

/**
 * The 1 mV calibration pulse, 0.2 s wide, at the band's current gain and sweep speed, drawn over
 * the left of the trace. It rises from the line where the trace draws 0 mV, so a wave can be held
 * up against it: the band's middle at a fixed gain, and wherever automatic scaling has moved the
 * trace otherwise. If 0 mV is off the band it stands on the edge instead, and where 1 mV is taller
 * than the room under the label its top is cut there and marked as clipped, like the trace.
 */
@Composable
private fun CalibrationPulse(bands: Bands, speed: SweepSpeed, modifier: Modifier) {
    val cutout = LocalCutout.current
    Canvas(modifier) {
        val scale = bands.ecgScale.value
        val pxPerMicrovolt = ScaleLadder.ECG.mmPerSample(scale.index) * bands.pxPerMm
        val ceiling = LABEL_SPACE.toPx()
        val floor = size.height - 2.dp.toPx()
        // Where 0 µV is drawn: the inverse of bandOffset for a value of zero.
        val zero = (size.height / 2f + scale.centre * pxPerMicrovolt).coerceIn(ceiling, floor)
        val height = 1_000 * pxPerMicrovolt
        val top = maxOf(zero - height, ceiling)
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
        drawPath(path, MonitorColors.Ecg.copy(alpha = 0.6f), style = Stroke(width = 1.dp.toPx()))
        if (zero - height < ceiling) {
            drawLine(MonitorColors.Clipped, Offset(left, top), Offset(right, top), strokeWidth = 1.dp.toPx())
        }
    }
}

/**
 * Heart rate, contact, battery and gaps at the playhead: from [Capture.live] at live, read from the
 * file's first line, and from the past reader otherwise. [nowMonoNs] is the playhead, for staleness.
 */
/**
 * A band's scale: fixed at [fixedIndex] around zero, or chosen by [AutoScale] from the band's
 * recent [traces]. Saved across the activity being recreated, such as on rotation, so an automatic
 * scale does not start over. Auto scaling runs only while the screen is showing.
 */
@Composable
private fun rememberBandScale(
    snapshot: State<MonitorSnapshot>,
    ladder: ScaleLadder,
    auto: Boolean,
    fixedIndex: Int,
    bandMm: State<Float>,
    traces: (MonitorSnapshot) -> List<TraceSnapshot>,
): State<BandScale> {
    val scale = rememberSaveable(stateSaver = BandScaleSaver) { mutableStateOf(BandScale(fixedIndex, centre = 0)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(auto, fixedIndex, lifecycleOwner) {
        if (!auto) {
            scale.value = BandScale(fixedIndex, centre = 0)
            return@LaunchedEffect
        }
        val autoScale = AutoScale(ladder, initial = scale.value)
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                scale.value = autoScale.update(traces(snapshot.value), bandMm.value, SystemClock.elapsedRealtimeNanos())
                delay(AUTO_SCALE_TICK_MS.milliseconds)
            }
        }
    }
    return scale
}

private val BandScaleSaver = listSaver<BandScale, Int>(
    save = { listOf(it.index, it.centre) },
    restore = { BandScale(index = it[0], centre = it[1]) },
)

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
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

/** From this width the top bar fits on one row; below it, it takes two. */
private val WIDE_TOP_BAR = 600.dp

/** The monotonic clock, updated every display frame, for the sweep cursor. */
@Composable
private fun rememberFrameClock(): State<Long> {
    val clock = remember { mutableLongStateOf(SystemClock.elapsedRealtimeNanos()) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos { clock.longValue = SystemClock.elapsedRealtimeNanos() }
    }
    return clock
}

/** The monotonic clock, updated once a second, for the elapsed time and stale readings. */
@Composable
private fun rememberSecondsClock(): State<Long> {
    val clock = remember { mutableLongStateOf(SystemClock.elapsedRealtimeNanos()) }
    LaunchedEffect(Unit) {
        while (true) {
            clock.longValue = SystemClock.elapsedRealtimeNanos()
            delay(1_000.milliseconds)
        }
    }
    return clock
}

/** Physical scale from the density the device reports, so 25 mm/s is 25 millimetres on the glass. */
@Composable
private fun rememberPxPerMm(): Float {
    val metrics = LocalResources.current.displayMetrics
    return remember(metrics.xdpi, metrics.ydpi) { (metrics.xdpi + metrics.ydpi) / 2f / 25.4f }
}

/**
 * A heart-rate or RR graph with its label, given once on a cascade's top graph. A line breaks after
 * [TREND_JOIN_NS] without a value, as heart rate comes about once a second. A finger held on the
 * chart, at [heldX] across it, reads the value there, in [unit] (see [TrendReadout]).
 */
@Composable
private fun TrendBand(
    label: String,
    unit: String,
    filter: TrendFilter,
    trends: () -> List<TrendSnapshot>,
    bands: Bands,
    graph: ChartGraph,
    color: Color,
    step: Int,
    minRange: Int,
    dots: Boolean,
    heldX: State<Float?>,
    modifier: Modifier,
) {
    Band(
        label = { if (graph.cascadeIndex == 0) Text(label, color = color, fontFamily = MonitorMono, style = MaterialTheme.typography.labelSmall) },
        modifier,
        overlay = {
            TrendReadout(
                trends,
                bands.frameClock,
                heldX,
                graph,
                unit,
                filter,
                wallMsAt = { monoNs -> bands.trends.value.header?.start?.let { it.wallMs + (monoNs - it.monoNs) / 1_000_000 } },
                color = color,
                modifier = Modifier.fillMaxSize(),
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            TrendTrace(trends, bands.frameClock, graph, color, step, minRange, dots, maxJoinNs = TREND_JOIN_NS, filter = filter, modifier = Modifier.fillMaxSize())
            if (graph.cascadeIndex == 0) EarlierTrendsNote(bands.earlier.value, color, showReading = !bands.finished)
        }
    }
}

private const val TREND_JOIN_NS = 10_000_000_000L

/**
 * How the history of the segments a recording continues stands, on a heart-rate or RR graph: while
 * it is read, how far, as a bar and a percentage, unless not [showReading]; once read, how many
 * earlier segments could not be, so a stretch missing for that reason never passes for a quiet one.
 */
@Composable
private fun BoxScope.EarlierTrendsNote(earlier: EarlierTrends, color: Color, showReading: Boolean) {
    when (earlier) {
        is EarlierTrends.Reading -> if (showReading) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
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
        is EarlierTrends.Read -> if (earlier.unreadable > 0) {
            Text(
                pluralStringResource(R.plurals.monitor_trend_unreadable, earlier.unreadable, earlier.unreadable),
                color = MonitorColors.Warning,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 2.dp),
            )
        }
        EarlierTrends.None -> Unit
    }
}
