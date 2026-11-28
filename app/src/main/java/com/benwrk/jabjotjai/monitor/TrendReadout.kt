package com.benwrk.jabjotjai.monitor

/** A value read off a heart-rate or RR graph: [value] at [tNs] on the device's monotonic clock. */
data class TrendPoint(val tNs: Long, val value: Int)

/**
 * The time a heart-rate or RR [graph] shows [fraction] of the way across it, when its newest time is
 * [nowNs]: the inverse of where it draws a value, sweeping or scrolling, and folded across a
 * cascade the same way (see `TrendTrace`). In a sweep, the part right of the cursor shows the
 * sweep before, so its times are older (see [sweepTimeAt]).
 */
fun trendTimeAt(fraction: Float, nowNs: Long, graph: ChartGraph): Long {
    val rowNs = graph.span.ns
    if (graph.motion == TrendMotion.SWEEP) return sweepTimeAt(fraction, nowNs, rowNs, graph.cascadeIndex, graph.cascadeSize)
    val alongNs = ((graph.cascadeIndex + fraction.coerceIn(0f, 1f)).toDouble() * rowNs).toLong()
    return nowNs - rowNs * graph.cascadeSize + alongNs
}

/**
 * Whether [tNs] falls in a break of [trends]: the latest of their points at or before it is a
 * [TrendSnapshot.BREAK], so a gap, a disconnection or the end of an earlier segment began there and
 * no value has come since. A stretch without values that nothing broke, such as one where the sensor
 * sent a heart rate of 0, is not a break.
 */
fun inTrendBreak(trends: List<TrendSnapshot>, tNs: Long): Boolean {
    var latestNs = Long.MIN_VALUE
    var latestIsBreak = false
    // Every point is read, as nearestTrendPoint does: RR intervals are placed back from their
    // frame's arrival, so times are not guaranteed to rise from one frame to the next.
    for (trend in trends) {
        for (i in 0 until trend.size) {
            val t = trend.tNs[i]
            if (t > tNs || t < latestNs) continue
            latestNs = t
            latestIsBreak = trend.values[i] == TrendSnapshot.BREAK
        }
    }
    return latestIsBreak
}

/**
 * The value of [trends] nearest [tNs], no further from it than [withinNs] and later than [fromNs] up
 * to [toNs], the stretch the graph shows; null if there is none. Breaks are not values, and nor are
 * values [filter] does not draw.
 */
fun nearestTrendPoint(
    trends: List<TrendSnapshot>,
    tNs: Long,
    fromNs: Long,
    toNs: Long,
    withinNs: Long,
    filter: TrendFilter = TrendFilter(),
): TrendPoint? {
    var nearest: TrendPoint? = null
    var nearestDistance = Long.MAX_VALUE
    for (trend in trends) {
        for (i in 0 until trend.size) {
            val t = trend.tNs[i]
            val value = trend.values[i]
            if (!filter.shows(trend, i) || t <= fromNs || t > toNs) continue
            val distance = Math.abs(t - tNs)
            if (distance <= withinNs && distance < nearestDistance) {
                nearest = TrendPoint(t, value)
                nearestDistance = distance
            }
        }
    }
    return nearest
}
