package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.ChartTrace
import com.benwrk.jabjotjai.monitor.MAX_CHART_ROWS
import com.benwrk.jabjotjai.monitor.MAX_ROW_HEIGHT
import com.benwrk.jabjotjai.monitor.MAX_TRACE_ROWS
import com.benwrk.jabjotjai.monitor.RangeSteps
import com.benwrk.jabjotjai.monitor.ScaleLadder
import com.benwrk.jabjotjai.monitor.SweepSpeed
import com.benwrk.jabjotjai.monitor.TraceDisplay
import com.benwrk.jabjotjai.monitor.TraceScale
import com.benwrk.jabjotjai.monitor.TraceSignal
import com.benwrk.jabjotjai.monitor.TrendSpan
import com.benwrk.jabjotjai.monitor.chartRows
import com.benwrk.jabjotjai.ui.theme.MonitorColors

/**
 * The chart's traces, top to bottom (decision `0023`), each a line that opens its settings: what it
 * shows, how many rows it is folded across, how tall each row is, whether it sweeps or scrolls, its
 * speed or span, and its gain or range. One trace is open at a time, so the list stays short. A
 * trace can be moved up or down or removed, and one added at the bottom showing what the last one
 * shows, until the chart holds [MAX_CHART_ROWS] rows.
 *
 * A gain step is shown selected whenever it is the one in use, whether the user chose it or auto
 * scaling did: [stepInUse] gives it by the trace's place. Choosing a step turns auto off, and turning
 * auto off keeps the step auto had chosen, so the trace does not jump. Heart rate and RR do the
 * same with their range, which [rangeInUse] gives.
 */
@Composable
fun TracesEditor(traces: List<ChartTrace>, stepInUse: (Int) -> Int?, rangeInUse: (Int) -> Pair<Int, Int>?, onChange: (List<ChartTrace>) -> Unit) {
    // The trace whose settings are open, by its place; it follows the trace when it is moved.
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val freeRows = MAX_CHART_ROWS - chartRows(traces)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.display_traces), style = MaterialTheme.typography.titleSmall)
        Text(pluralStringResource(R.plurals.display_traces_hint, MAX_CHART_ROWS, MAX_CHART_ROWS), style = MaterialTheme.typography.bodySmall, color = MonitorColors.Secondary)
        traces.forEachIndexed { index, trace ->
            val opened = open == index
            Text(
                (if (opened) "▾ " else "▸ ") + stringResource(R.string.display_trace_title, index + 1, summary(trace)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { open = if (opened) null else index }
                    .padding(vertical = 8.dp),
            )
            if (opened) {
                TraceSettings(
                    trace = trace,
                    freeRows = freeRows,
                    stepInUse = { stepInUse(index) },
                    rangeInUse = { rangeInUse(index) },
                    onChange = { changed -> onChange(traces.toMutableList().also { it[index] = changed }) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            onChange(traces.swapped(index, index - 1))
                            open = index - 1
                        },
                        enabled = index > 0,
                    ) { Text(stringResource(R.string.display_trace_up)) }
                    TextButton(
                        onClick = {
                            onChange(traces.swapped(index, index + 1))
                            open = index + 1
                        },
                        enabled = index < traces.lastIndex,
                    ) { Text(stringResource(R.string.display_trace_down)) }
                    TextButton(
                        onClick = {
                            onChange(traces.filterIndexed { i, _ -> i != index })
                            open = null
                        },
                        enabled = traces.size > 1,
                    ) { Text(stringResource(R.string.display_trace_remove)) }
                }
            }
        }
        TextButton(
            onClick = {
                onChange(traces + traces.last().copy(rows = 1))
                open = traces.size
            },
            enabled = freeRows > 0,
        ) { Text(stringResource(R.string.display_trace_add)) }
    }
}

/**
 * One trace's settings, each a line of chips. A number of rows is offered only while the chart has
 * [freeRows] left for it.
 */
@Composable
private fun TraceSettings(trace: ChartTrace, freeRows: Int, stepInUse: () -> Int?, rangeInUse: () -> Pair<Int, Int>?, onChange: (ChartTrace) -> Unit) {
    Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Chips(stringResource(R.string.display_trace_signal)) {
            for (signal in TraceSignal.entries) {
                FilterChip(selected = trace.signal == signal, onClick = { onChange(trace.showing(signal)) }, label = { Text(stringResource(signal.label)) })
            }
        }
        Chips(stringResource(R.string.display_trace_rows)) {
            for (rows in 1..MAX_TRACE_ROWS) {
                FilterChip(
                    selected = trace.rows == rows,
                    onClick = { onChange(trace.copy(rows = rows)) },
                    enabled = rows <= trace.rows + freeRows,
                    label = { Text(rows.toString()) },
                )
            }
        }
        Chips(stringResource(R.string.display_trace_height)) {
            for (height in 1..MAX_ROW_HEIGHT) {
                FilterChip(selected = trace.height == height, onClick = { onChange(trace.copy(height = height)) }, label = { Text(height.toString()) })
            }
        }
        Chips(stringResource(R.string.display_trace_display)) {
            for (display in TraceDisplay.entries) {
                FilterChip(selected = trace.display == display, onClick = { onChange(trace.copy(display = display)) }, label = { Text(stringResource(display.label)) })
            }
        }
        if (trace.signal.trend) {
            Chips(stringResource(R.string.display_trace_span)) {
                for (span in TrendSpan.entries) {
                    FilterChip(
                        selected = trace.span == span,
                        onClick = { onChange(trace.copy(span = span)) },
                        label = { Text(stringResource(R.string.display_trace_minutes, span.minutes)) },
                    )
                }
            }
        } else {
            Chips(stringResource(R.string.display_trace_speed)) {
                for (speed in SweepSpeed.entries) {
                    FilterChip(
                        selected = trace.speed == speed,
                        onClick = { onChange(trace.copy(speed = speed)) },
                        label = { Text(stringResource(R.string.display_trace_mm_per_second, plainNumber(speed.mmPerSecond))) },
                    )
                }
            }
        }
        trace.signal.ladder?.let { ladder ->
            val auto = trace.scale == TraceScale.Auto
            val inUse = stepInUse() ?: (trace.scale as? TraceScale.Step)?.index ?: ladder.standardIndex
            Chips(stringResource(R.string.display_trace_gain)) {
                FilterChip(
                    selected = auto,
                    onClick = { onChange(trace.copy(scale = if (auto) TraceScale.Step(inUse) else TraceScale.Auto)) },
                    label = { Text(stringResource(R.string.display_auto)) },
                )
                for (step in 0 until ladder.size) {
                    FilterChip(
                        selected = step == inUse,
                        onClick = { onChange(trace.copy(scale = TraceScale.Step(step))) },
                        label = {
                            Text(
                                if (trace.signal == TraceSignal.ECG) {
                                    stringResource(R.string.display_gain_step, plainNumber(ecgMultiple(step)))
                                } else {
                                    stringResource(R.string.display_trace_mm_per_g, plainNumber(ScaleLadder.ACC.mmPerUnit(step)))
                                },
                            )
                        },
                    )
                }
            }
        }
        trace.signal.rangeSteps?.let { steps -> RangeSettings(trace, steps, rangeInUse, onChange) }
    }
}

/**
 * A heart-rate or RR trace's range: automatic, or fixed with its low and high each moved a step at a
 * time, the low always a step or more below the high. Fixing it starts from the range in use, from
 * [rangeInUse], so the trace does not jump.
 */
@Composable
private fun RangeSettings(trace: ChartTrace, steps: RangeSteps, rangeInUse: () -> Pair<Int, Int>?, onChange: (ChartTrace) -> Unit) {
    val fixed = trace.scale as? TraceScale.Range
    val unit = stringResource(if (trace.signal == TraceSignal.RR) R.string.monitor_ms else R.string.monitor_bpm)
    Chips(stringResource(R.string.display_trace_range)) {
        FilterChip(selected = fixed == null, onClick = { onChange(trace.copy(scale = TraceScale.Auto)) }, label = { Text(stringResource(R.string.display_auto)) })
        FilterChip(
            selected = fixed != null,
            onClick = {
                if (fixed == null) onChange(trace.copy(scale = rangeInUse()?.let { (low, high) -> steps.fixed(low, high) } ?: steps.initial))
            },
            label = { Text(stringResource(R.string.display_trace_fixed)) },
        )
    }
    if (fixed == null) return
    val set = { low: Int, high: Int -> onChange(trace.copy(scale = TraceScale.Range(low, high))) }
    Chips(stringResource(R.string.display_trace_low)) {
        Stepper(
            value = stringResource(R.string.display_trace_range_value, fixed.low, unit),
            onDown = { set(fixed.low - steps.step, fixed.high) }.takeIf { fixed.low - steps.step >= 0 },
            onUp = { set(fixed.low + steps.step, fixed.high) }.takeIf { fixed.low + steps.step < fixed.high },
        )
    }
    Chips(stringResource(R.string.display_trace_high)) {
        Stepper(
            value = stringResource(R.string.display_trace_range_value, fixed.high, unit),
            onDown = { set(fixed.low, fixed.high - steps.step) }.takeIf { fixed.high - steps.step > fixed.low },
            onUp = { set(fixed.low, fixed.high + steps.step) }.takeIf { fixed.high + steps.step <= steps.highest },
        )
    }
}

/** A value between a button that lowers it and one that raises it, each shown off when null. */
@Composable
private fun RowScope.Stepper(value: String, onDown: (() -> Unit)?, onUp: (() -> Unit)?) {
    TextButton(onClick = { onDown?.invoke() }, enabled = onDown != null) { Text("−") }
    Text(value, modifier = Modifier.align(Alignment.CenterVertically))
    TextButton(onClick = { onUp?.invoke() }, enabled = onUp != null) { Text("+") }
}

/**
 * What a trace's line in the list says of it: its signal, its rows, its height unless 1, its speed
 * or span, and scrolling if it scrolls, so a line fits across a phone held upright.
 */
@Composable
private fun summary(trace: ChartTrace): String = listOfNotNull(
    stringResource(trace.signal.label),
    pluralStringResource(R.plurals.display_trace_rows_count, trace.rows, trace.rows),
    if (trace.height > 1) stringResource(R.string.display_trace_height_value, trace.height) else null,
    if (trace.signal.trend) {
        stringResource(R.string.display_trace_minutes, trace.span.minutes)
    } else {
        stringResource(R.string.display_trace_mm_per_second, plainNumber(trace.speed.mmPerSecond))
    },
    if (trace.display == TraceDisplay.SCROLL) stringResource(R.string.display_trace_scrolling) else null,
).joinToString(" · ")

/** A line of chips after a fixed-width title, so the chips of every setting line up. */
@Composable
private fun Chips(title: String, chips: @Composable RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, modifier = Modifier.width(72.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = chips)
    }
}

/** These traces with the ones at [from] and [to] swapped. */
private fun List<ChartTrace>.swapped(from: Int, to: Int): List<ChartTrace> = toMutableList().also {
    it[from] = this[to]
    it[to] = this[from]
}

private val TraceSignal.label: Int
    get() = when (this) {
        TraceSignal.ECG -> R.string.signal_ecg
        TraceSignal.ACC -> R.string.signal_acc
        TraceSignal.ACC_X -> R.string.signal_acc_x
        TraceSignal.ACC_Y -> R.string.signal_acc_y
        TraceSignal.ACC_Z -> R.string.signal_acc_z
        TraceSignal.HR -> R.string.signal_hr
        TraceSignal.RR -> R.string.signal_rr
    }

private val TraceDisplay.label: Int
    get() = when (this) {
        TraceDisplay.SWEEP -> R.string.display_trace_sweep
        TraceDisplay.SCROLL -> R.string.display_trace_scroll
    }
