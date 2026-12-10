package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * The monitor's parts top to bottom, in a window [viewport] tall: [stateBar], the steel-blue bar while the
 * past is shown; [topBar]; [readError]; [chart], which takes the height the others leave; and [playbackBar].
 *
 * The chart is what the monitor is for, so it keeps at least [leastChart], one row of the ECG (decision
 * `0137`). The top bar is told how tall it may be and still leave the chart that, and where its rows need
 * more it keeps only what a short window needs ([MonitorTopBar]). Where even then the parts and the chart
 * are taller than the window, as in the smallest window Android allows, the column is as tall as they
 * are, for its parent to scroll, so that nothing is out of reach below the window's edge.
 *
 * The chart is composed before the playback bar, so the bar's timeline, which takes touches above itself
 * over the chart's foot, stays above the chart.
 */
@Composable
internal fun MonitorColumn(
    viewport: Dp,
    leastChart: Dp,
    stateBar: @Composable () -> Unit,
    topBar: @Composable (heightBudget: Int) -> Unit,
    readError: @Composable () -> Unit,
    chart: @Composable () -> Unit,
    playbackBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val topBarContent = remember { TopBarContent() }
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val loose = Constraints(maxWidth = width)
        // Composed in the order they are drawn; measured in the order their heights are needed.
        val state = subcompose(MonitorPart.STATE, stateBar).map { it.measure(loose) }
        val error = subcompose(MonitorPart.ERROR, readError).map { it.measure(loose) }
        val chartParts = subcompose(MonitorPart.CHART, chart)
        val playback = subcompose(MonitorPart.PLAYBACK, playbackBar).map { it.measure(loose) }
        val view = viewport.roundToPx()
        val least = leastChart.roundToPx()
        val others = (state + error + playback).sumOf { it.height }
        val budget = topBarBudget(view, others, least)
        val top = subcompose(MonitorPart.TOP, topBarContent.of(budget, topBar)).map { it.measure(loose) }
        val heights = columnHeights(view, others, top.sumOf { it.height }, least)
        val chartPlaced = chartParts.map { it.measure(Constraints.fixed(width, heights.chart)) }
        val order = state + top + error + chartPlaced + playback
        layout(width, heights.column) {
            var y = 0
            for (part in order) {
                part.placeRelative(0, y)
                y += part.height
            }
        }
    }
}

/**
 * How tall the top bar may be in a window [viewport] px tall where the parts but it and the chart take
 * [others] px, and still leave the chart [leastChart] px: none, where they leave less than that already.
 */
internal fun topBarBudget(viewport: Int, others: Int, leastChart: Int): Int = (viewport - others - leastChart).coerceAtLeast(0)

/** How tall the monitor's [chart] is, and its whole [column], from the top of the window down. */
internal data class ColumnHeights(val chart: Int, val column: Int)

/**
 * The heights of the monitor's column in a window [viewport] px tall, where the top bar takes [topBar] px and
 * the other parts but the chart [others] px: the chart takes what is left, but at least [leastChart] px, and
 * the column is the window's height, or taller, to be scrolled, where the chart would otherwise have less.
 */
internal fun columnHeights(viewport: Int, others: Int, topBar: Int, leastChart: Int): ColumnHeights {
    val chart = maxOf(viewport - others - topBar, leastChart)
    return ColumnHeights(chart, maxOf(viewport, others + topBar + chart))
}

/** The monitor's parts, as [MonitorColumn] composes them. */
private enum class MonitorPart { STATE, TOP, ERROR, CHART, PLAYBACK }

/**
 * The top bar's content for a height budget, the same for the same budget and bar, so that measuring
 * the column again composes the bar again only where its budget has changed.
 */
private class TopBarContent {
    private var budget = -1
    private var bar: (@Composable (Int) -> Unit)? = null
    private var content: @Composable () -> Unit = {}

    fun of(budget: Int, bar: @Composable (Int) -> Unit): @Composable () -> Unit {
        if (budget != this.budget || bar !== this.bar) {
            this.budget = budget
            this.bar = bar
            content = { bar(budget) }
        }
        return content
    }
}
