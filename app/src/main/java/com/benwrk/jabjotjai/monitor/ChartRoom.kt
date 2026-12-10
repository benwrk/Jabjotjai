package com.benwrk.jabjotjai.monitor

/**
 * The traces the chart shows in a chart [height] tall, from [traces] as set, each with its place among
 * them, by which its scale is kept: all of them where every row has at least [leastRow], and otherwise
 * fewer, so that every row shown still has it (decision `0137`). The monitor is for the ECG, so the ECG
 * is what stays: the first ECG trace, or the topmost trace where none is an ECG.
 *
 * What gives way, in turn, until the rows left are tall enough: the other traces, heart rate and RR
 * first, whose latest values the top bar also gives, then the accelerometer's, then any other ECG, each
 * kind from the bottom of the chart up; then the trace that stays folds across fewer rows, down to one.
 * One row is shown however low the chart, so the monitor never shows no ECG at all.
 *
 * Nothing is changed in the settings: the traces left out come back as the chart has room for them.
 * [height] and [leastRow] are in the same unit, px or dp.
 */
fun tracesShown(traces: List<ChartTrace>, height: Float, leastRow: Float): List<IndexedValue<ChartTrace>> {
    val shown = traces.withIndex().toMutableList()
    if (shown.isEmpty()) return shown

    // The lowest row's height: its share of the chart against every row's.
    fun fits(): Boolean = height * shown.minOf { it.value.height } / shown.sumOf { it.value.rows * it.value.height } >= leastRow
    val stays = traces.indexOfFirst { it.signal == TraceSignal.ECG }.coerceAtLeast(0)
    val givingWay = shown.filter { it.index != stays }.sortedWith(compareBy({ keptFirst(it.value.signal) }, { -it.index }))
    for (trace in givingWay) {
        if (fits()) return shown
        shown.remove(trace)
    }
    while (!fits() && shown.single().value.rows > 1) {
        val trace = shown.single()
        shown[0] = IndexedValue(trace.index, trace.value.copy(rows = trace.value.rows - 1))
    }
    return shown
}

/** How long a trace of [signal] is kept in a low chart against the others, lowest given way first. */
private fun keptFirst(signal: TraceSignal): Int = when (signal) {
    TraceSignal.HR, TraceSignal.RR -> 0
    TraceSignal.ACC, TraceSignal.ACC_X, TraceSignal.ACC_Y, TraceSignal.ACC_Z -> 1
    TraceSignal.ECG -> 2
}
