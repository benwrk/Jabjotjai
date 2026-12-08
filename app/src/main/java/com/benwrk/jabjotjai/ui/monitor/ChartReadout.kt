package com.benwrk.jabjotjai.ui.monitor

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.FrameTiming
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.SensorGap
import com.benwrk.jabjotjai.monitor.Sweep
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.monitor.TraceDisplay
import com.benwrk.jabjotjai.monitor.TraceSnapshot
import com.benwrk.jabjotjai.monitor.TraceStrip
import com.benwrk.jabjotjai.monitor.inGap
import com.benwrk.jabjotjai.monitor.nearestSample
import com.benwrk.jabjotjai.monitor.sensorMonoNs
import com.benwrk.jabjotjai.monitor.sensorWallMs
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Keeps in [heldX] where a finger is held on the chart, across it: from a long press until the
 * finger lifts, following it as it moves, and null otherwise. Every row of the chart reads its own
 * value at that place across the glass (see [WaveReadout] and [TrendReadout]), so traces at
 * different speeds, and the rows of one trace, each read their own moment there.
 */
fun Modifier.holdToRead(heldX: MutableState<Float?>): Modifier = pointerInput(heldX) {
    detectDragGesturesAfterLongPress(
        onDragStart = { heldX.value = it.x },
        onDragEnd = { heldX.value = null },
        onDragCancel = { heldX.value = null },
        onDrag = { change, _ -> heldX.value = change.position.x },
    )
}

/** How far either side of the finger a value is still read as the one under it. */
internal val READOUT_REACH = 12.dp

/**
 * The time format a readout gives its time in: the device's, with hours as the device is set to show
 * them, to the second, or with [milliseconds] to the millisecond. A skeleton that asks for fractions
 * of a second gets them after the seconds, behind the locale's own decimal separator
 * (`DateFormat.getBestDateTimePattern` hands the skeleton to ICU's `DateTimePatternGenerator`, whose
 * `setDecimal` documents this; SDK 37 source, read 2026-11-28). Every reading looks at [TimeSettings]
 * again, so it is written as the device is set then.
 */
@Composable
internal fun rememberReadoutTimeFormat(milliseconds: Boolean): SimpleDateFormat {
    val context = LocalContext.current
    // From the composition's configuration, so a change of language reformats the time.
    val locale = LocalConfiguration.current.locales[0]
    return remember(context, locale, milliseconds, TimeSettings.now(context)) {
        val skeleton = (if (DateFormat.is24HourFormat(context)) "Hms" else "hms") + if (milliseconds) "SSS" else ""
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
}

/**
 * A readout at [x] across a row: a line down it in [color] and, unless [text] is null, the text in
 * a box at its top, centred on the line and kept inside the row.
 */
internal fun DrawScope.drawReadout(x: Float, text: String?, color: Color, textMeasurer: TextMeasurer) {
    drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
    if (text == null) return
    val label = textMeasurer.measure(text, TextStyle(color = MonitorColors.Text, fontSize = 12.sp, fontFamily = MonitorMono))
    val padding = 4.dp.toPx()
    val boxWidth = label.size.width + 2 * padding
    val left = (x - boxWidth / 2).coerceIn(0f, (size.width - boxWidth).coerceAtLeast(0f))
    drawRoundRect(MonitorColors.Tip, Offset(left, padding), Size(boxWidth, label.size.height + 2 * padding), CornerRadius(4.dp.toPx()))
    drawText(label, topLeft = Offset(left + padding, 2 * padding))
}

/** One line a waveform row reads under the finger, named when the row draws more than one, as the accelerometer's axes. */
internal class WaveChannel(val name: String?, val trace: (MonitorSnapshot) -> TraceSnapshot)

/**
 * While a finger is held on the chart, at [heldX] across it, a line there on row [row] of a waveform
 * trace and the sample of each of [channels] nearest it, exactly as the file holds it, in [unit],
 * with its time to the millisecond in the device's time format. The time under the finger is the one
 * the trace draws there, as [SweepTrace] places samples: from [timing] and [nowMonoNs], at
 * [mmPerSecond] across a row [pxPerMm] to the millimetre, folded across its [rows] rows, sweeping or
 * scrolling as [display] says. A sample is shown only within [READOUT_REACH] of the finger, so
 * nothing is read across a gap; where there is none, the row says interruption if one of
 * [interruptions], on the device's monotonic clock, covers that time (decision `0086`), gap if one of
 * [gaps] does, and otherwise gives only the time.
 *
 * The text is also the row's content description while the finger is held, so a test and a screen
 * reader can read it (decision `0021`); otherwise that is [description], what the row shows. The text
 * is worked out as the readout composes, which,
 * while a finger is held, happens at every frame, because it reads the frame clock; with no finger
 * held it reads neither the clock nor the samples.
 */
@Composable
internal fun WaveReadout(
    snapshot: State<MonitorSnapshot>,
    nowMonoNs: State<Long>,
    heldX: State<Float?>,
    channels: List<WaveChannel>,
    timing: (MonitorSnapshot) -> FrameTiming?,
    gaps: (MonitorSnapshot) -> List<SensorGap>,
    interruptions: () -> List<TimelineGap>,
    unit: String,
    pxPerMm: Float,
    mmPerSecond: () -> Float,
    row: Int,
    rows: Int,
    display: TraceDisplay,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val timeFormat = rememberReadoutTimeFormat(milliseconds = true)
    val withValue = stringResource(R.string.monitor_wave_readout)
    val inInterruptionText = stringResource(R.string.monitor_readout_interruption)
    val inGapText = stringResource(R.string.monitor_readout_gap)
    val timeOnly = stringResource(R.string.monitor_readout_time)
    val reachPx = with(LocalDensity.current) { READOUT_REACH.toPx() }
    var widthPx by remember { mutableIntStateOf(0) }

    /** What the row reads at [x] across its [width], or null while it has drawn nothing yet. */
    fun textAt(x: Float, width: Float): String? {
        val current = snapshot.value
        val frameTiming = timing(current) ?: return null
        val start = current.header?.start ?: return null
        val rowWindowNs = Sweep.windowNs(width / pxPerMm, mmPerSecond())
        val strip = TraceStrip(Sweep.cursorNs(frameTiming, nowMonoNs.value), rowWindowNs, rows, display)
        val t = strip.timeAt(row, x / width)
        val reachNs = (reachPx / width * rowWindowNs).toLong()
        val points = channels.mapNotNull { nearestSample(it.trace(current), t, strip.fromNs, strip.newestNs, reachNs) }
        return if (points.size == channels.size) {
            val values = channels.zip(points).joinToString("  ") { (channel, point) ->
                listOfNotNull(channel.name, point.value.toString()).joinToString(" ")
            }
            String.format(withValue, values, unit, timeFormat.format(Date(sensorWallMs(points.first().tNs, frameTiming, start))))
        } else {
            val time = timeFormat.format(Date(sensorWallMs(t, frameTiming, start)))
            val monoNs = sensorMonoNs(t, frameTiming)
            val said = when {
                interruptions().any { monoNs in it } -> inInterruptionText
                inGap(gaps(current), t) -> inGapText
                else -> timeOnly
            }
            String.format(said, time)
        }
    }

    val held = heldX.value
    val text = if (held == null || widthPx <= 0) null else textAt(held.coerceIn(0f, widthPx.toFloat()), widthPx.toFloat())
    Canvas(modifier.onSizeChanged { widthPx = it.width }.semantics { contentDescription = text ?: description }) {
        val x = heldX.value?.coerceIn(0f, size.width) ?: return@Canvas
        // With no text, nothing is drawn yet to read: the line alone shows the finger is seen.
        drawReadout(x, text, color, textMeasurer)
    }
}
