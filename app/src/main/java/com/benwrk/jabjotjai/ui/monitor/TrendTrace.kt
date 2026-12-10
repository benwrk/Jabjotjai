package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.ChartTrace
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.monitor.TraceSignal
import com.benwrk.jabjotjai.monitor.TrendFilter
import com.benwrk.jabjotjai.monitor.TrendReading
import com.benwrk.jabjotjai.monitor.TrendScaleHold
import com.benwrk.jabjotjai.monitor.TrendSnapshot
import com.benwrk.jabjotjai.monitor.trendRangeAt
import com.benwrk.jabjotjai.monitor.trendReadingAt
import com.benwrk.jabjotjai.monitor.trendStrip
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import java.util.Date
import java.util.Locale

/**
 * Row [row] of a heart-rate or RR [trace]: [trends], each a series oldest first, such as the history
 * of the segments a recording continues and the running one's, up to [nowMonoNs], the playhead, at
 * the trace's span across each row. It sweeps like the waveforms, folded across its rows the same
 * way, or scrolls with the newest value at the right edge of its last row (see `TraceStrip`). Its
 * rows are read as one strip: the scale is the trace's fixed range, or one that covers what the
 * whole strip shows (see `trendRangeAt`), so every row of it reads alike; the scale's ends are
 * written at the right, in room of their own that the trace does not reach (see
 * [rememberScaleWidth]). Values join into a line, or with [dots] stand alone, one per beat; a line
 * never crosses a break (a gap or a disconnection) or [maxJoinNs] without a value. [filter] decides
 * which values set an automatic scale and which are drawn: one beyond the scale is marked at its
 * edge, and one sent without skin contact is drawn dimmed, if it is drawn at all. With [hold], an
 * automatic scale is held while its values fit it, as every row of the trace and the cog menu read
 * it.
 */
@Composable
@Suppress("SameParameterValue") // How far a line may join is the caller's to say; the monitor gives one value.
fun TrendTrace(
    trends: () -> List<TrendSnapshot>,
    nowMonoNs: State<Long>,
    trace: ChartTrace,
    row: Int,
    color: Color,
    dots: Boolean,
    maxJoinNs: Long,
    filter: TrendFilter,
    modifier: Modifier = Modifier,
    hold: TrendScaleHold? = null,
) {
    val textMeasurer = rememberTextMeasurer()
    val cutout = LocalCutout.current
    val scaleWidth = rememberScaleWidth(trace.signal)
    Canvas(modifier) {
        val series = trends()
        val width = size.width - scaleWidth
        if (series.all { it.size == 0 } || width <= 0f) return@Canvas
        val now = nowMonoNs.value
        val strip = trace.trendStrip(now)
        val earliest = strip.fromNs
        val range = trace.trendRangeAt(series, now, filter, hold) ?: return@Canvas
        val (low, high) = range

        val path = Path()
        // Line segments ending at a value sent without skin contact, drawn dimmed.
        val dimPath = Path()
        val dim = color.copy(alpha = NO_CONTACT_ALPHA)
        val dotRadius = 1.5.dp.toPx()
        val marker = 3.dp.toPx()
        for (points in series) {
            var drawing = false
            var lastX = 0f
            var lastY = 0f
            var lastT = Long.MIN_VALUE
            for (i in 0 until points.size) {
                val t = points.tNs[i]
                val value = points.values[i]
                if (t !in (earliest + 1)..now || !filter.shows(points, i)) {
                    drawing = false
                    continue
                }
                val along = strip.along(t)
                val valueRow = along.toInt().coerceIn(0, trace.rows - 1)
                if (valueRow != row) {
                    drawing = false
                    continue
                }
                val x = (along - valueRow) * width
                // Beyond the scale: a marker pinned at the edge it is beyond, in the clipped colour,
                // so an outlier shows without setting the scale; a line breaks there.
                if (value !in low..high) {
                    val edge = if (value > high) 0f else size.height
                    val tip = if (value > high) marker else -marker
                    val triangle = Path().apply {
                        moveTo(x - marker, edge + tip)
                        lineTo(x + marker, edge + tip)
                        lineTo(x, edge)
                        close()
                    }
                    drawPath(triangle, MonitorColors.Clipped)
                    drawing = false
                    continue
                }
                val y = size.height * (1f - (value - low).toFloat() / (high - low))
                val shade = if (points.contact[i]) color else dim
                if (dots) {
                    drawCircle(shade, dotRadius, Offset(x, y))
                } else {
                    // A wrap to the left edge, or too long without a value, starts a new line.
                    val joins = drawing && x >= lastX && t - lastT <= maxJoinNs
                    val target = if (points.contact[i]) path else dimPath
                    if (joins) {
                        target.moveTo(lastX, lastY)
                        target.lineTo(x, y)
                    }
                    drawing = true
                }
                lastX = x
                lastY = y
                lastT = t
            }
        }
        if (!dots) {
            val stroke = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            drawPath(dimPath, dim, style = stroke)
            drawPath(path, color, style = stroke)
        }

        // Smaller where the row is too low for one end above the other, so they never change places, and
        // where an end has more digits than the room kept for them, so it never stands into the trace.
        val margin = scaleMargin(size.height, SCALE_MARGIN.toPx())
        val shrink = scaleEndsShrink(high.toString(), low.toString(), size.height, margin, room = scaleWidth - 2 * SCALE_MARGIN.toPx()) {
            textMeasurer.measure(it, SCALE_STYLE).size
        }
        val style = SCALE_STYLE.copy(fontSize = SCALE_STYLE.fontSize * shrink)
        val top = textMeasurer.measure(high.toString(), style)
        val bottom = textMeasurer.measure(low.toString(), style)
        val outline = Stroke(width = TEXT_OUTLINE.toPx(), join = StrokeJoin.Round)
        // Each moved left of the camera cut-out if it would be under it, and outlined in black like
        // the row's label, so the values drawn under it cannot hide it.
        for ((text, y) in listOf(top to margin, bottom to size.height - bottom.size.height - margin)) {
            val x = size.width - text.size.width - margin
            val shift = clearanceLeft(Rect(x, y, x + text.size.width, y + text.size.height), cutout, CUTOUT_GAP.toPx())
            val at = Offset(x - shift, y)
            drawText(text, color = MonitorColors.Background, topLeft = at, drawStyle = outline)
            // Fill is named: a layout's paint keeps the last draw style when none is given, so the
            // digits would be stroked again (AndroidTextPaint.setDrawStyle returns on null in Compose
            // UI text 1.13.0, read 2026-11-30, and the test phone drew them so).
            drawText(text, color = style.color, topLeft = at, drawStyle = Fill)
        }
    }
}

/** The ends of a heart-rate or RR row's scale, at its right. */
private val SCALE_STYLE = TextStyle(color = MonitorColors.Secondary, fontSize = 10.sp, fontFamily = MonitorMono)
private val SCALE_MARGIN = 4.dp

/**
 * How much of the right of a row of [signal] its scale takes, in px: room for the digits its ends have
 * but in a rare case, so the trace does not move as the scale changes. An RR end has five digits only
 * where its automatic range reaches 10,000 ms, as when the values it fits were sent without skin contact
 * or no ceiling is set; such an end is written smaller to fit (see [scaleShrink]), rather than every RR
 * row giving up a digit's width of its trace for it.
 */
@Composable
internal fun rememberScaleWidth(signal: TraceSignal): Float {
    val textMeasurer = rememberTextMeasurer()
    val margins = with(LocalDensity.current) { (SCALE_MARGIN * 2).toPx() }
    val digits = if (signal == TraceSignal.RR) 4 else 3
    return textMeasurer.measure("0".repeat(digits), SCALE_STYLE).size.width + margins
}

/** The space above and below a scale's ends in a row [height] px tall: [usual], or less in a very low row. */
internal fun scaleMargin(height: Float, usual: Float): Float = minOf(usual, height / 10)

/**
 * What to multiply the size of a scale's ends [high] and [low] by in a row [height] px tall, as [measure]
 * sizes each at its usual size (see [scaleShrink]): the top end's line height, and the wider end's width
 * against the [room] px kept for them.
 */
internal fun scaleEndsShrink(high: String, low: String, height: Float, margin: Float, room: Float, measure: (String) -> IntSize): Float {
    val usualTop = measure(high)
    val usualBottom = measure(low)
    return scaleShrink(height, usualTop.height.toFloat(), margin, widestEnd = maxOf(usualTop.width, usualBottom.width).toFloat(), room = room)
}

/**
 * What to multiply the size of a scale's ends by, so that two lines, each [lineHeight] px at their
 * usual size, stand one above the other within a row [height] px tall, [margin] from its edges, and
 * the wider end, [widestEnd] px at its usual size, within the [room] px kept for the ends beside the
 * trace (see [rememberScaleWidth]). Neither has a default: one left out would never shrink an end.
 */
internal fun scaleShrink(height: Float, lineHeight: Float, margin: Float, widestEnd: Float, room: Float): Float =
    minOf((height - 2 * margin) / (2 * lineHeight), room / widestEnd, 1f)

/**
 * While a finger is held on the chart, at [heldX] across it, a line there on row [row] of this
 * heart-rate or RR [trace] and the value of [trends] nearest it, followed by [unit], with the time it
 * was received in the device's time format; moving the finger moves both, and lifting it takes them
 * away. Where no value drawn is near the finger, the row says no contact if one it leaves out for
 * that is, interruption if one of [interruptions] covers that time (decision `0086`), gap if its line is
 * otherwise broken there, and otherwise gives only the time (see `trendReadingAt`). [wallMsAt] turns a
 * time on the device's monotonic clock into wall-clock time.
 *
 * Over the scale, at the row's right, the finger reads the trace's right edge.
 *
 * The text is also the row's content description while the finger is held, in place of
 * [description], as in `WaveReadout`.
 */
@Composable
fun TrendReadout(
    trends: () -> List<TrendSnapshot>,
    nowMonoNs: State<Long>,
    heldX: State<Float?>,
    trace: ChartTrace,
    row: Int,
    unit: String,
    filter: TrendFilter,
    wallMsAt: (Long) -> Long?,
    interruptions: () -> List<TimelineGap>,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val timeFormat = rememberReadoutTimeFormat(milliseconds = false)
    val withValue = stringResource(R.string.monitor_trend_readout)
    val inInterruptionText = stringResource(R.string.monitor_readout_interruption)
    val inGapText = stringResource(R.string.monitor_readout_gap)
    val noContactText = stringResource(R.string.monitor_readout_no_contact)
    val timeOnly = stringResource(R.string.monitor_readout_time)
    val reachPx = with(LocalDensity.current) { READOUT_REACH.toPx() }
    val scaleWidth = rememberScaleWidth(trace.signal)
    var rowWidthPx by remember { mutableIntStateOf(0) }
    val widthPx = (rowWidthPx - scaleWidth).coerceAtLeast(0f)

    /** What the row reads at [x] across its trace's [width], or null while it has no time to give. */
    fun textAt(x: Float, width: Float): String? {
        val now = nowMonoNs.value
        val strip = trace.trendStrip(now)
        val t = strip.timeAt(row, x / width)
        val reachNs = (reachPx / width * trace.span.ns).toLong()
        val reading = trendReadingAt(trends(), t, strip.fromNs, now, reachNs, filter)
        val readAt = when (reading) {
            is TrendReading.Value -> reading.point.tNs
            is TrendReading.NoContact -> reading.tNs
            TrendReading.Break, TrendReading.TimeOnly -> t
        }
        val time = wallMsAt(readAt)?.let { timeFormat.format(Date(it)) } ?: return null
        return when (reading) {
            // The root locale writes the value in the digits 0 to 9, as the rest of the monitor does (see MonitorText).
            is TrendReading.Value -> String.format(Locale.ROOT, withValue, reading.point.value, unit, time)
            is TrendReading.NoContact -> String.format(noContactText, time)
            TrendReading.Break, TrendReading.TimeOnly -> when {
                // The line breaks at the end of the segment before one, so the break is said for what it is.
                interruptions().any { t in it } -> String.format(inInterruptionText, time)
                reading == TrendReading.Break -> String.format(inGapText, time)
                else -> String.format(timeOnly, time)
            }
        }
    }

    val held = heldX.value
    val text = if (held == null || widthPx <= 0) null else textAt(held.coerceIn(0f, widthPx), widthPx)
    Canvas(modifier.onSizeChanged { rowWidthPx = it.width }.semantics { contentDescription = text ?: description }) {
        val x = heldX.value?.coerceIn(0f, widthPx) ?: return@Canvas
        drawReadout(x, text, color, textMeasurer)
    }
}

/** How strongly a value sent without skin contact is drawn, against one sent with it. */
private const val NO_CONTACT_ALPHA = 0.35f
