package com.benwrk.jabjotjai.monitor

/**
 * The chart's rows as 0.8 and earlier kept them, read only to turn them into traces that look the
 * same (`docs/spec.md` `chart-defaults`, decision `0023`).
 *
 * The rows were text, comma separated, top to bottom: each row's signal, after `>` if cascaded or
 * `+` if joined to the row above, and after `@` its speed, or for a heart-rate or RR row its span
 * and, after `~`, whether it swept or scrolled, such as
 * `ECG@MM_12_5,>ECG@MM_25,ACC@MM_25,+ACC@MM_25,HR@MIN_5~SCROLL`. A cascaded row carried the trace on
 * from the row above at that row's speed, a joined row made the graph above it as tall as both, and
 * a separate row, or any row below a row of another signal, started a graph of its own at its own
 * setting. 0.4 wrote no `@`: it had one sweep speed for every row, kept on its own, and cascaded
 * every unjoined row below a row of its signal.
 */
object RowsKeptBy08 {

    /** The rows 0.7 and 0.8 showed when none were kept: two cascaded ECG rows, then heart rate and RR. */
    const val DEFAULT = "ECG@MM_25,>ECG@MM_25,HR@MIN_15~SWEEP,RR@MIN_15~SWEEP"

    /** The most rows 0.8 kept: text with more was not read. */
    private const val MOST_ROWS = 6

    /**
     * The traces that draw what [text] drew, or null if it is not text 0.8 would have read: it then
     * showed [DEFAULT] instead. A cascade becomes one trace of as many rows, a joined graph one row
     * as tall as the rows it joined, and a graph of its own a trace of its own. Each waveform trace
     * takes the one scale its signal had: [ecgScale] for ECG, [accScale] for the accelerometer and
     * each of its axes. [legacySpeed] is the speed 0.4 kept, for text without one.
     *
     * Two things 0.8 could show do not carry over exactly, since a trace's rows are all one height
     * and it is folded across at most [MAX_TRACE_ROWS]: a cascade with a joined graph in it gets
     * the average height of its graphs, rounded, and a graph joined from more than [MAX_ROW_HEIGHT]
     * rows, or a cascade of more than [MAX_TRACE_ROWS], is cut to that.
     */
    fun traces(text: String, legacySpeed: SweepSpeed, ecgScale: TraceScale, accScale: TraceScale): List<ChartTrace>? {
        val legacy = '@' !in text
        val parts = text.split(",")
        if (parts.size > MOST_ROWS) return null

        // Each cascade, with the height of each of its graphs, in rows; a graph not cascaded is a cascade of one.
        class Cascade(val first: ChartTrace, val heights: MutableList<Int>)

        val cascades = mutableListOf<Cascade>()
        for (part in parts) {
            val joined = part.startsWith("+")
            val cascaded = part.startsWith(">")
            val body = part.removePrefix("+").removePrefix(">")
            val signal = TraceSignal.entries.firstOrNull { it.name == body.substringBefore('@') } ?: return null
            val above = cascades.lastOrNull()?.takeIf { it.first.signal == signal }
            when {
                above != null && joined -> above.heights[above.heights.lastIndex]++
                above != null && (cascaded || legacy) -> above.heights += 1
                else -> cascades += Cascade(row(signal, body.substringAfter('@', ""), legacy, legacySpeed), mutableListOf(1))
            }
        }
        return cascades.map { cascade ->
            val heights = cascade.heights
            // The average, rounded half up: the same as the one height of a cascade without a joined graph.
            val height = (2 * heights.sum() + heights.size) / (2 * heights.size)
            cascade.first.copy(
                rows = heights.size.coerceAtMost(MAX_TRACE_ROWS),
                height = height.coerceAtMost(MAX_ROW_HEIGHT),
                scale = when (cascade.first.signal) {
                    TraceSignal.ECG -> ecgScale
                    TraceSignal.HR, TraceSignal.RR -> TraceScale.Auto
                    TraceSignal.ACC, TraceSignal.ACC_X, TraceSignal.ACC_Y, TraceSignal.ACC_Z -> accScale
                },
            )
        }
    }

    /**
     * A trace of one row of [signal] with the [setting] its row kept after `@`. A speed or span that
     * cannot be read is taken as 0.8 took it: [legacySpeed], 15 minutes, sweeping.
     */
    private fun row(signal: TraceSignal, setting: String, legacy: Boolean, legacySpeed: SweepSpeed): ChartTrace =
        if (signal.trend) {
            ChartTrace(
                signal,
                span = TrendSpan.entries.firstOrNull { it.name == setting.substringBefore('~') } ?: TrendSpan.MIN_15,
                display = TraceDisplay.entries.firstOrNull { it.name == setting.substringAfter('~', "") } ?: TraceDisplay.SWEEP,
            )
        } else {
            ChartTrace(signal, speed = if (legacy) legacySpeed else SweepSpeed.entries.firstOrNull { it.name == setting } ?: legacySpeed)
        }
}
