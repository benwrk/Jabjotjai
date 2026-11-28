package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.ChartGraph
import com.benwrk.jabjotjai.monitor.Sweep
import com.benwrk.jabjotjai.monitor.TrendFilter
import com.benwrk.jabjotjai.monitor.TrendMotion
import com.benwrk.jabjotjai.monitor.TrendSnapshot
import com.benwrk.jabjotjai.monitor.inTrendBreak
import com.benwrk.jabjotjai.monitor.nearestTrendPoint
import com.benwrk.jabjotjai.monitor.trendRange
import com.benwrk.jabjotjai.monitor.trendTimeAt
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import com.benwrk.jabjotjai.ui.theme.MonitorMono
import java.util.Date

/**
 * A heart-rate or RR graph: [trends], each a series oldest first, such as the history of the
 * segments a recording continues and the running one's, up to [nowMonoNs], the playhead, across
 * the graph's span. It sweeps like the waveforms, folded across a cascade the same way, or scrolls
 * with the newest value at the right edge. A cascade is read as one strip: its scale covers what
 * the whole strip shows, rounded out to [step], so every graph of it reads alike; the scale's ends
 * are written at the right. Values join into a line, or with [dots] stand alone, one per beat; a
 * line never crosses a break (a gap or a disconnection) or [maxJoinNs] without a value. [filter]
 * decides which values set the scale and which are drawn: one beyond the scale is marked at its
 * edge, and one sent without skin contact is drawn dimmed, if it is drawn at all.
 */
@Composable
fun TrendTrace(
    trends: () -> List<TrendSnapshot>,
    nowMonoNs: State<Long>,
    graph: ChartGraph,
    color: Color,
    step: Int,
    minRange: Int,
    dots: Boolean,
    maxJoinNs: Long,
    filter: TrendFilter,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val cutout = LocalCutout.current
    Canvas(modifier) {
        val series = trends()
        if (series.all { it.size == 0 } || size.width <= 0f) return@Canvas
        val now = nowMonoNs.value
        val rowNs = graph.span.ns
        val stripNs = rowNs * graph.cascadeSize
        val sweeping = graph.motion == TrendMotion.SWEEP
        val earliest = trendWindowStart(now, graph)
        val range = trendRange(series, earliest, now, step, minRange, filter) ?: return@Canvas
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
                // How far along the strip, in graphs: its whole part is the graph, the rest how far across it.
                val along = if (sweeping) Sweep.cascadeAcross(t, rowNs, graph.cascadeSize) else (t - (now - stripNs)).toFloat() / rowNs
                val row = along.toInt().coerceIn(0, graph.cascadeSize - 1)
                if (row != graph.cascadeIndex) {
                    drawing = false
                    continue
                }
                val x = (along - row) * size.width
                // Beyond the scale: a marker pinned at the edge it is beyond, in the clipped colour,
                // so an outlier shows without setting the scale; a line breaks there.
                if (value > high || value < low) {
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

        val style = TextStyle(color = MonitorColors.Secondary, fontSize = 10.sp, fontFamily = MonitorMono)
        val top = textMeasurer.measure(high.toString(), style)
        val bottom = textMeasurer.measure(low.toString(), style)
        val margin = 4.dp.toPx()
        // Each moved left of the camera cut-out if it would be under it.
        for ((text, y) in listOf(top to margin, bottom to size.height - bottom.size.height - margin)) {
            val x = size.width - text.size.width - margin
            val shift = clearanceLeft(Rect(x, y, x + text.size.width, y + text.size.height), cutout, CUTOUT_GAP.toPx())
            drawText(text, topLeft = Offset(x - shift, y))
        }
    }
}

/**
 * The oldest time a heart-rate or RR [graph] shows when its newest is [nowNs]: a cascade's whole
 * strip back, less the gap a sweep leaves before its cursor, as the waveforms do.
 */
internal fun trendWindowStart(nowNs: Long, graph: ChartGraph): Long {
    val rowNs = graph.span.ns
    return nowNs - rowNs * graph.cascadeSize + if (graph.motion == TrendMotion.SWEEP) rowNs / ERASE_FRACTION else 0L
}

/**
 * While a finger is held on the chart, at [heldX] across it, a line there on this heart-rate or RR
 * graph and the value of [trends] nearest it, followed by [unit], with the time it was received in
 * the device's time format; moving the finger moves both, and lifting it takes them away. Where no
 * value is near the finger, the graph says gap if its line is broken there (see [inTrendBreak]), and
 * otherwise gives only the time. [wallMsAt] turns a time on the device's monotonic clock into
 * wall-clock time.
 *
 * The text is also the graph's content description while the finger is held, as in `WaveReadout`.
 */
@Composable
fun TrendReadout(
    trends: () -> List<TrendSnapshot>,
    nowMonoNs: State<Long>,
    heldX: State<Float?>,
    graph: ChartGraph,
    unit: String,
    filter: TrendFilter,
    wallMsAt: (Long) -> Long?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val timeFormat = rememberReadoutTimeFormat(milliseconds = false)
    val withValue = stringResource(R.string.monitor_trend_readout)
    val inGapText = stringResource(R.string.monitor_readout_gap)
    val timeOnly = stringResource(R.string.monitor_readout_time)
    val reachPx = with(LocalDensity.current) { READOUT_REACH.toPx() }
    var widthPx by remember { mutableIntStateOf(0) }

    /** What the graph reads at [x] across its [width], or null while it has no time to give. */
    fun textAt(x: Float, width: Float): String? {
        val now = nowMonoNs.value
        val t = trendTimeAt(x / width, now, graph)
        val reachNs = (reachPx / width * graph.span.ns).toLong()
        val shown = trends()
        val point = nearestTrendPoint(shown, t, trendWindowStart(now, graph), now, reachNs, filter)
        val time = wallMsAt(point?.tNs ?: t)?.let { timeFormat.format(Date(it)) } ?: return null
        return when {
            point != null -> String.format(withValue, point.value, unit, time)
            inTrendBreak(shown, t) -> String.format(inGapText, time)
            else -> String.format(timeOnly, time)
        }
    }

    val held = heldX.value
    val text = if (held == null || widthPx <= 0) null else textAt(held.coerceIn(0f, widthPx.toFloat()), widthPx.toFloat())
    Canvas(modifier.onSizeChanged { widthPx = it.width }.semantics { if (text != null) contentDescription = text }) {
        val x = heldX.value?.coerceIn(0f, size.width) ?: return@Canvas
        drawReadout(x, text, color, textMeasurer)
    }
}

/** How strongly a value sent without skin contact is drawn, against one sent with it. */
private const val NO_CONTACT_ALPHA = 0.35f
