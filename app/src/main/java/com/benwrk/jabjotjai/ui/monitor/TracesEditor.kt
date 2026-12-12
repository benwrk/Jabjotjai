package com.benwrk.jabjotjai.ui.monitor

import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.Baseline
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
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.DestructiveActionButton
import com.benwrk.jabjotjai.ui.components.ExpandIcon
import com.benwrk.jabjotjai.ui.components.MenuChoice
import com.benwrk.jabjotjai.ui.components.OutlinedActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.SegmentedChoices
import com.benwrk.jabjotjai.ui.components.Setting
import com.benwrk.jabjotjai.ui.components.Stepper
import com.benwrk.jabjotjai.ui.components.Swatch
import com.benwrk.jabjotjai.ui.components.TonalActionButton
import com.benwrk.jabjotjai.ui.components.openState
import com.benwrk.jabjotjai.ui.components.unavailableBecause
import com.benwrk.jabjotjai.ui.theme.inCells
import com.benwrk.jabjotjai.ui.theme.signalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * The chart's traces, top to bottom (decision `0023`), each a titled panel whose line, with a swatch
 * in its signal's colour, opens its settings: what it shows, how many rows it is folded across, how
 * tall each row is, whether it sweeps or scrolls, its speed or span, its gain or range, and where a
 * waveform's band sits at a fixed gain. One
 * trace is open at a time, so the list stays short. A trace can be moved up or down or removed, and
 * one added at the bottom showing what the last one shows, until the chart holds [MAX_CHART_ROWS]
 * rows. What cannot be done is greyed, and says why through [explain] when tapped.
 *
 * Two to five choices are a segmented row and more a menu (`docs/rules/ui.md`): the signal and a
 * waveform's gain are menus. The gain menu's field shows the step in use whether the user chose it
 * or auto scaling did: [stepInUse] gives it by the trace's place. Choosing a step turns auto off,
 * so choosing the step auto shows keeps the trace where it is. Heart rate and RR fix their range at
 * the range in use, which [rangeInUse] gives, so the trace does not jump.
 */
@Composable
fun TracesEditor(
    traces: List<ChartTrace>,
    stepInUse: (Int) -> Int?,
    rangeInUse: (Int) -> Pair<Int, Int>?,
    explain: (String) -> Unit,
    onChange: (List<ChartTrace>) -> Unit,
) {
    // The trace whose settings are open, by its place; it follows the trace when it is moved.
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val freeRows = MAX_CHART_ROWS - chartRows(traces)
    val spacing = MaterialTheme.spacing
    val chartFull = pluralStringResource(R.plurals.display_unavailable_rows, MAX_CHART_ROWS, MAX_CHART_ROWS)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
        Text(stringResource(R.string.display_traces), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            pluralStringResource(R.plurals.display_traces_hint, MAX_CHART_ROWS, MAX_CHART_ROWS),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        traces.forEachIndexed { index, trace ->
            val opened = open == index
            // Opens and closes with a tap, Material's expand icon at its end saying which, heard as open or closed.
            val state = openState(opened)
            Panel(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHigh, contentPadding = PaddingValues()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { open = if (opened) null else index }
                        .semantics { stateDescription = state }
                        .padding(spacing.medium),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.small),
                ) {
                    Swatch(trace.signal.colors())
                    val spoken = stringResource(R.string.display_trace_title, index + 1, summary(trace, Durations::spoken))
                    Text(
                        stringResource(R.string.display_trace_title, index + 1, summary(trace, Durations::short)),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).semantics { contentDescription = spoken },
                    )
                    ExpandIcon(opened)
                }
                if (opened) {
                    HorizontalDivider()
                    Column(Modifier.padding(spacing.medium), verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                        TraceSettings(
                            trace = trace,
                            freeRows = freeRows,
                            stepInUse = { stepInUse(index) },
                            rangeInUse = { rangeInUse(index) },
                            explain = explain,
                            onChange = { changed -> onChange(traces.toMutableList().also { it[index] = changed }) },
                        )
                        // A row that wraps, so the three buttons stay whole at a large font size.
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.small), verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                            OutlinedActionButton(
                                stringResource(R.string.display_trace_up),
                                onClick = {
                                    onChange(traces.swapped(index, index - 1))
                                    open = index - 1
                                },
                                unavailable = if (index == 0) unavailableBecause(stringResource(R.string.display_unavailable_top), explain) else null,
                            )
                            OutlinedActionButton(
                                stringResource(R.string.display_trace_down),
                                onClick = {
                                    onChange(traces.swapped(index, index + 1))
                                    open = index + 1
                                },
                                unavailable = if (index ==
                                    traces.lastIndex
                                ) {
                                    unavailableBecause(stringResource(R.string.display_unavailable_bottom), explain)
                                } else {
                                    null
                                },
                            )
                            DestructiveActionButton(
                                stringResource(R.string.display_trace_remove),
                                onClick = {
                                    onChange(traces.filterIndexed { i, _ -> i != index })
                                    open = null
                                },
                                unavailable = if (traces.size ==
                                    1
                                ) {
                                    unavailableBecause(stringResource(R.string.display_unavailable_last_trace), explain)
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }
        TonalActionButton(
            stringResource(R.string.display_trace_add),
            onClick = {
                onChange(traces + traces.last().copy(rows = 1))
                open = traces.size
            },
            unavailable = if (freeRows <= 0) unavailableBecause(chartFull, explain) else null,
        )
    }
}

/**
 * One trace's settings, each titled. A number of rows is offered only while the chart has
 * [freeRows] left for it; the others are greyed.
 */
@Composable
private fun TraceSettings(
    trace: ChartTrace,
    freeRows: Int,
    stepInUse: () -> Int?,
    rangeInUse: () -> Pair<Int, Int>?,
    explain: (String) -> Unit,
    onChange: (ChartTrace) -> Unit,
) {
    MenuChoice(
        title = stringResource(R.string.display_trace_signal),
        options = TraceSignal.entries,
        selected = trace.signal,
        label = { stringResource(it.label) },
        onSelect = { onChange(trace.showing(it)) },
        leading = { Swatch(it.colors()) },
    )
    val chartFull = pluralStringResource(R.plurals.display_unavailable_rows, MAX_CHART_ROWS, MAX_CHART_ROWS)
    Setting(stringResource(R.string.display_trace_rows)) {
        SegmentedChoices(
            options = (1..MAX_TRACE_ROWS).toList(),
            selected = trace.rows,
            label = { it.toString() },
            onSelect = { onChange(trace.copy(rows = it)) },
            unavailable = { rows -> if (rows > trace.rows + freeRows) unavailableBecause(chartFull, explain) else null },
        )
    }
    Setting(stringResource(R.string.display_trace_height)) {
        SegmentedChoices((1..MAX_ROW_HEIGHT).toList(), trace.height, { it.toString() }, { onChange(trace.copy(height = it)) })
    }
    Setting(stringResource(R.string.display_trace_display)) {
        SegmentedChoices(TraceDisplay.entries, trace.display, { stringResource(it.label) }, { onChange(trace.copy(display = it)) })
    }
    if (trace.signal.trend) {
        Setting(stringResource(R.string.display_trace_span)) {
            SegmentedChoices(
                TrendSpan.entries,
                trace.span,
                label = { Durations.short(LocalResources.current, it.ms) },
                onSelect = { onChange(trace.copy(span = it)) },
                spoken = { Durations.spoken(LocalResources.current, it.ms) },
            )
        }
    } else {
        Setting(stringResource(R.string.display_trace_speed)) {
            SegmentedChoices(SweepSpeed.entries, trace.speed, { plainNumber(it.mmPerSecond) }, { onChange(trace.copy(speed = it)) })
        }
    }
    trace.signal.ladder?.let { ladder ->
        val inUse = stepInUse() ?: (trace.scale as? TraceScale.Step)?.index ?: ladder.standardIndex
        val step: @Composable (Int) -> String = { index ->
            if (trace.signal == TraceSignal.ECG) {
                stringResource(R.string.display_gain_step, plainNumber(ecgMultiple(index)))
            } else {
                stringResource(R.string.display_trace_mm_per_g, plainNumber(ScaleLadder.ACC.mmPerUnit(index)))
            }
        }
        MenuChoice(
            title = stringResource(R.string.display_trace_gain),
            options = listOf(TraceScale.Auto) + (0 until ladder.size).map { TraceScale.Step(it) },
            selected = trace.scale,
            label = { scale -> if (scale is TraceScale.Step) step(scale.index) else stringResource(R.string.display_auto) },
            onSelect = { onChange(trace.copy(scale = it)) },
            shown = if (trace.scale == TraceScale.Auto) stringResource(R.string.display_gain_auto_at, step(inUse)) else step(inUse),
        )
        BaselineSetting(trace, explain, onChange)
    }
    trace.signal.rangeSteps?.let { steps -> RangeSettings(trace, steps, rangeInUse, explain, onChange) }
}

/**
 * Where a waveform's band sits at a fixed gain: following the trace, or fixed at zero (decision
 * `0117`). An automatic gain always follows the trace, so while the gain is automatic the choice is
 * greyed at following, and says why when tapped.
 */
@Composable
private fun BaselineSetting(trace: ChartTrace, explain: (String) -> Unit, onChange: (ChartTrace) -> Unit) {
    val auto = trace.scale == TraceScale.Auto
    val followsWhileAuto = unavailableBecause(stringResource(R.string.display_unavailable_baseline_auto), explain)
    Setting(stringResource(R.string.display_trace_baseline)) {
        SegmentedChoices(
            options = Baseline.entries,
            selected = if (auto) Baseline.FOLLOWS else trace.baseline,
            label = { stringResource(it.label) },
            onSelect = { onChange(trace.copy(baseline = it)) },
            unavailable = { if (auto) followsWhileAuto else null },
        )
    }
}

/**
 * A heart-rate or RR trace's range: automatic, or fixed with its low and high each moved a step at a
 * time, the low always a step or more below the high. Fixing it starts from the range in use, from
 * [rangeInUse], so the trace does not jump.
 */
@Composable
private fun RangeSettings(trace: ChartTrace, steps: RangeSteps, rangeInUse: () -> Pair<Int, Int>?, explain: (String) -> Unit, onChange: (ChartTrace) -> Unit) {
    val fixed = trace.scale as? TraceScale.Range
    val unit = stringResource(if (trace.signal == TraceSignal.RR) R.string.monitor_ms else R.string.monitor_bpm)
    Setting(stringResource(R.string.display_trace_range)) {
        SegmentedChoices(
            options = listOf(false, true),
            selected = fixed != null,
            label = { isFixed -> stringResource(if (isFixed) R.string.display_trace_fixed else R.string.display_auto) },
            onSelect = { isFixed ->
                if (!isFixed) {
                    onChange(trace.copy(scale = TraceScale.Auto))
                } else if (fixed == null) {
                    onChange(trace.copy(scale = rangeInUse()?.let { (low, high) -> steps.fixed(low, high) } ?: steps.initial))
                }
            },
        )
    }
    if (fixed == null) return
    val set = { low: Int, high: Int -> onChange(trace.copy(scale = TraceScale.Range(low, high))) }
    val lowBelowHigh = unavailableBecause(stringResource(R.string.display_unavailable_low_high), explain)
    Setting(stringResource(R.string.display_trace_low)) {
        Stepper(
            value = stringResource(R.string.display_trace_range_value, fixed.low, unit).inCells(RANGE_VALUE_CELLS),
            lowerDescription = stringResource(R.string.display_trace_low_down),
            raiseDescription = stringResource(R.string.display_trace_low_up),
            onLower = { set(fixed.low - steps.step, fixed.high) },
            onRaise = { set(fixed.low + steps.step, fixed.high) },
            lowerUnavailable = if (fixed.low - steps.step < 0) unavailableBecause(stringResource(R.string.display_unavailable_low_floor), explain) else null,
            raiseUnavailable = if (fixed.low + steps.step >= fixed.high) lowBelowHigh else null,
        )
    }
    Setting(stringResource(R.string.display_trace_high)) {
        Stepper(
            value = stringResource(R.string.display_trace_range_value, fixed.high, unit).inCells(RANGE_VALUE_CELLS),
            lowerDescription = stringResource(R.string.display_trace_high_down),
            raiseDescription = stringResource(R.string.display_trace_high_up),
            onLower = { set(fixed.low, fixed.high - steps.step) },
            onRaise = { set(fixed.low, fixed.high + steps.step) },
            lowerUnavailable = if (fixed.high - steps.step <=
                fixed.low
            ) {
                unavailableBecause(stringResource(R.string.display_unavailable_high_low), explain)
            } else {
                null
            },
            raiseUnavailable = if (fixed.high + steps.step > steps.highest) {
                unavailableBecause(stringResource(R.string.display_unavailable_high_ceiling, steps.highest, unit), explain)
            } else {
                null
            },
        )
    }
}

/**
 * What a trace's line in the list says of it: its signal, its rows, its height unless 1, its speed
 * or span, and scrolling if it scrolls, so a line fits across a phone held upright. The span is written
 * by [duration]: [Durations.short] as shown, [Durations.spoken] for a screen reader.
 */
@Composable
private fun summary(trace: ChartTrace, duration: (Resources, Long) -> String): String = listOfNotNull(
    stringResource(trace.signal.label),
    pluralStringResource(R.plurals.display_trace_rows_count, trace.rows, trace.rows),
    if (trace.height > 1) stringResource(R.string.display_trace_height_value, trace.height) else null,
    if (trace.signal.trend) {
        duration(LocalResources.current, trace.span.ms)
    } else {
        stringResource(R.string.display_trace_mm_per_second, plainNumber(trace.speed.mmPerSecond))
    },
    if (trace.display == TraceDisplay.SCROLL) stringResource(R.string.display_trace_scrolling) else null,
).joinToString(" · ")

/** These traces with the ones at [from] and [to] swapped. */
private fun List<ChartTrace>.swapped(from: Int, to: Int): List<ChartTrace> = toMutableList().also {
    it[from] = this[to]
    it[to] = this[from]
}

/** The colours the monitor draws this signal in, for its swatch: the accelerometer's three axes for all three. */
@Composable
private fun TraceSignal.colors(): List<Color> {
    val signals = MaterialTheme.signalColors
    return when (this) {
        TraceSignal.ECG -> listOf(signals.ecg)
        TraceSignal.ACC -> listOf(signals.accX, signals.accY, signals.accZ)
        TraceSignal.ACC_X -> listOf(signals.accX)
        TraceSignal.ACC_Y -> listOf(signals.accY)
        TraceSignal.ACC_Z -> listOf(signals.accZ)
        TraceSignal.HR -> listOf(signals.heartRate)
        TraceSignal.RR -> listOf(signals.rr)
    }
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

private val Baseline.label: Int
    get() = when (this) {
        Baseline.FOLLOWS -> R.string.display_trace_baseline_follows
        Baseline.ZERO -> R.string.display_trace_baseline_zero
    }

/**
 * Room for the longest value of a fixed range, "3000 ms", so the low's and the high's buttons line
 * up, every character being as wide as any other in the monospaced font.
 */
private const val RANGE_VALUE_CELLS = 7
