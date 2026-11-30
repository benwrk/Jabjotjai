package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.monitor.FrameTiming
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.Sweep
import com.benwrk.jabjotjai.monitor.TraceDisplay
import com.benwrk.jabjotjai.monitor.TraceSnapshot
import com.benwrk.jabjotjai.monitor.TraceStrip
import com.benwrk.jabjotjai.ui.theme.MonitorColors

/**
 * One row of a waveform trace, sweeping as a bedside monitor does or scrolling (see [TraceStrip]).
 * The snapshot, the clock and the lambdas' own state are read only while drawing, so a new frame, a
 * clock tick or a scale change redraws the trace without recomposing the screen.
 *
 * A sample beyond the band's edge is drawn on the edge, and each such stretch is drawn again in
 * [MonitorColors.Clipped], so a peak cut off by the display cannot pass for a flat-topped wave.
 *
 * @param mmPerSecond the trace's speed, read while drawing
 * @param offsetPx how far above the band's centre a sample value is drawn
 * @param row this row's place in its trace, from 0 at the top
 * @param rows how many rows the trace is folded across
 * @param display whether the trace sweeps or scrolls
 */
@Composable
fun SweepTrace(
    snapshot: State<MonitorSnapshot>,
    nowMonoNs: State<Long>,
    trace: (MonitorSnapshot) -> TraceSnapshot,
    timing: (MonitorSnapshot) -> FrameTiming?,
    color: Color,
    pxPerMm: Float,
    mmPerSecond: () -> Float,
    offsetPx: (value: Int) -> Float,
    row: Int,
    rows: Int,
    display: TraceDisplay,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val current = snapshot.value
        val frameTiming = timing(current) ?: return@Canvas
        val samples = trace(current)
        if (samples.size == 0 || size.width <= 0f) return@Canvas

        // One row's width of time; the trace is one strip that many rows long.
        val rowWindowNs = Sweep.windowNs(size.width / pxPerMm, mmPerSecond())
        val strip = TraceStrip(Sweep.cursorNs(frameTiming, nowMonoNs.value), rowWindowNs, rows, display)
        val half = size.height / 2f
        val path = Path()
        val clipped = Path()
        val dotPx = 1.dp.toPx()
        for (run in strip.runs(samples.tNs)) {
            var clipStartX = Float.NaN
            var clipEdgeY = Float.NaN
            var lastX = 0f
            var drawing = false
            for (i in run) {
                val along = strip.along(samples.tNs[i])
                val sampleRow = along.toInt().coerceAtMost(rows - 1)
                if (sampleRow != row) {
                    // In another row of the trace: end this stretch here.
                    if (!clipEdgeY.isNaN()) clipped.edge(clipStartX, lastX, clipEdgeY, dotPx)
                    clipEdgeY = Float.NaN
                    drawing = false
                    continue
                }
                val x = (along - sampleRow) * size.width
                val unclipped = half - offsetPx(samples.values[i])
                val y = unclipped.coerceIn(0f, size.height)
                if (drawing) path.lineTo(x, y) else path.moveTo(x, y)
                drawing = true

                val edge = if (unclipped != y) y else Float.NaN
                if (edge != clipEdgeY && !clipEdgeY.isNaN()) clipped.edge(clipStartX, lastX, clipEdgeY, dotPx)
                if (!edge.isNaN() && edge != clipEdgeY) clipStartX = x
                clipEdgeY = edge
                lastX = x
            }
            if (!clipEdgeY.isNaN()) clipped.edge(clipStartX, lastX, clipEdgeY, dotPx)
        }
        // The same stroke for both, so a clipped stretch reads as the trace changing colour.
        val stroke = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
        drawPath(path, color, style = stroke)
        drawPath(clipped, MonitorColors.Clipped, style = stroke)
    }
}

/** A clipped stretch along the band's edge; one clipped sample still gets a visible mark. */
private fun Path.edge(fromX: Float, toX: Float, y: Float, minLengthPx: Float) {
    moveTo(fromX, y)
    lineTo(maxOf(toX, fromX + minLengthPx), y)
}
