package com.benwrk.jabjotjai.monitor

import kotlin.math.abs

/** A value read off a heart-rate or RR trace: [value] at [tNs] on the device's monotonic clock. */
data class TrendPoint(val tNs: Long, val value: Int)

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
            if (t !in latestNs..tNs) continue
            latestNs = t
            latestIsBreak = trend.values[i] == TrendSnapshot.BREAK
        }
    }
    return latestIsBreak
}

/** What a heart-rate or RR row reads under a finger (see [trendReadingAt]). */
sealed interface TrendReading {
    /** The value drawn nearest the finger. */
    data class Value(val point: TrendPoint) : TrendReading

    /**
     * A value the row leaves out, sent without skin contact (see [TrendFilter.hideNoContact]), where
     * none is drawn: said, so a stretch left out for it does not read as one where nothing came.
     */
    data class NoContact(val tNs: Long) : TrendReading

    /** A break: a gap, a disconnection or the end of an earlier segment (see [inTrendBreak]). */
    data object Break : TrendReading

    /** Nothing near: only the time. */
    data object TimeOnly : TrendReading
}

/**
 * What a row of [trends] reads at [tNs]: the value [filter] draws nearest it, no further from it than
 * [withinNs] and later than [fromNs] up to [toNs]; where there is none, one left out for having no
 * skin contact, then a break, and otherwise only the time.
 */
fun trendReadingAt(trends: List<TrendSnapshot>, tNs: Long, fromNs: Long, toNs: Long, withinNs: Long, filter: TrendFilter): TrendReading {
    nearestTrendPoint(trends, tNs, fromNs, toNs, withinNs, filter)?.let { return TrendReading.Value(it) }
    if (filter.hideNoContact) {
        nearestTrendPoint(trends, tNs, fromNs, toNs, withinNs, filter.copy(hideNoContact = false))?.let { return TrendReading.NoContact(it.tNs) }
    }
    return if (inTrendBreak(trends, tNs)) TrendReading.Break else TrendReading.TimeOnly
}

/**
 * The value of [trends] nearest [tNs], no further from it than [withinNs] and later than [fromNs] up
 * to [toNs], the stretch the trace shows; null if there is none. Breaks are not values, and nor are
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
            val distance = abs(t - tNs)
            if (distance <= withinNs && distance < nearestDistance) {
                nearest = TrendPoint(t, value)
                nearestDistance = distance
            }
        }
    }
    return nearest
}
