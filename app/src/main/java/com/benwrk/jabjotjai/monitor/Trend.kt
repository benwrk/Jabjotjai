package com.benwrk.jabjotjai.monitor

import kotlin.math.ceil

/**
 * A view of a [TrendSeries] as it stood: its first [size] points, times on the device's monotonic
 * clock, oldest first, with [BREAK] for a value where a line must not be drawn across, and for each
 * whether the sensor had skin [contact] when it sent it.
 */
class TrendSnapshot(val tNs: LongArray, val values: IntArray, val contact: BooleanArray, val size: Int) {
    companion object {
        val EMPTY = TrendSnapshot(LongArray(0), IntArray(0), BooleanArray(0), 0)

        /** A point that is not a value: a gap or a disconnection, which a trend line breaks at. */
        const val BREAK = Int.MIN_VALUE
    }
}

/**
 * A growing history of one value, for the heart-rate and RR rows, which span up to an hour. It is
 * only ever appended to, and nothing below its end changes, so a snapshot shares its arrays rather
 * than copying hours of points at every line read; growing them makes new arrays and leaves earlier
 * snapshots with theirs.
 */
internal class TrendSeries {
    private var tNs = LongArray(INITIAL_CAPACITY)
    private var values = IntArray(INITIAL_CAPACITY)
    private var contact = BooleanArray(INITIAL_CAPACITY)
    private var size = 0

    /** Adds [value] at [tNs], with whether the sensor had skin [contact] when it sent it. */
    fun append(tNs: Long, value: Int, contact: Boolean = true) {
        if (size == this.tNs.size) {
            this.tNs = this.tNs.copyOf(size * 2)
            values = values.copyOf(size * 2)
            this.contact = this.contact.copyOf(size * 2)
        }
        this.tNs[size] = tNs
        values[size] = value
        this.contact[size] = contact
        size++
    }

    /** No line is drawn across [tNs]; one already broken there is not broken twice. */
    fun breakAt(tNs: Long) {
        if (size > 0 && values[size - 1] != TrendSnapshot.BREAK) append(tNs, TrendSnapshot.BREAK)
    }

    fun snapshot(): TrendSnapshot = TrendSnapshot(tNs, values, contact, size)

    private companion object {
        const val INITIAL_CAPACITY = 256
    }
}

/**
 * When each of a heart-rate frame's RR intervals ended, on the device's monotonic clock: the last at
 * [receivedMonoNs], when the frame arrived, and each earlier one an interval before the next. The
 * sensor sends no time per interval: Polar counts heart rate among the streams where "time of the
 * individual sample cannot be defined" (polar-ble-sdk `documentation/TimeSystemExplained.md`, read
 * 2026-12-01). So this places them as the frame implies.
 */
fun rrEndTimes(receivedMonoNs: Long, rrMs: List<Int>): LongArray {
    val times = LongArray(rrMs.size)
    var t = receivedMonoNs
    for (i in rrMs.indices.reversed()) {
        times[i] = t
        t -= rrMs[i] * 1_000_000L
    }
    return times
}

/**
 * How a heart-rate or RR row treats values that would mislead it, such as an RR interval of
 * twelve seconds sent while the sensor had no skin contact. Only what is drawn changes; the raw file
 * keeps every value.
 *
 * @param robust the scale fits the middle [ROBUST_SHARE] of the values rather than all of them, and
 *   values beyond it are drawn at its edge as clipped
 * @param hideNoContact values the sensor sent without skin contact are not drawn; otherwise they are
 *   drawn dimmed. Either way they do not set the scale.
 * @param ceiling values above it are not counted towards the scale, so they are drawn at its top
 *   edge as clipped; null for none
 */
data class TrendFilter(val robust: Boolean = false, val hideNoContact: Boolean = false, val ceiling: Int? = null) {

    /** Whether point [i] of [trend] is drawn at all. */
    fun shows(trend: TrendSnapshot, i: Int): Boolean =
        trend.values[i] != TrendSnapshot.BREAK && (trend.contact[i] || !hideNoContact)

    /** Whether point [i] of [trend], if shown, counts towards the scale. */
    fun scales(trend: TrendSnapshot, i: Int): Boolean =
        shows(trend, i) && trend.contact[i] && (ceiling == null || trend.values[i] <= ceiling)

    companion object {
        /** The share of the values a robust scale fits: all but the lowest and highest percent. */
        const val ROBUST_SHARE = 0.98
    }
}

/**
 * The lowest and highest of the values of [trends] after [fromNs] and up to [toNs] that [filter]
 * counts, or with [TrendFilter.robust] those of the middle [TrendFilter.ROBUST_SHARE] of them. Where
 * the filter counts none of the values shown, all those shown are taken instead, so something is
 * still drawn. Null if there are none.
 */
fun trendExtent(trends: List<TrendSnapshot>, fromNs: Long, toNs: Long, filter: TrendFilter = TrendFilter()): Pair<Int, Int>? {
    fun valuesWhere(counts: (TrendSnapshot, Int) -> Boolean): IntArray {
        var found = IntArray(64)
        var size = 0
        for (trend in trends) {
            for (i in 0 until trend.size) {
                if (trend.tNs[i] !in (fromNs + 1)..toNs || !counts(trend, i)) continue
                if (size == found.size) found = found.copyOf(size * 2)
                found[size++] = trend.values[i]
            }
        }
        return found.copyOf(size)
    }

    val values = valuesWhere(filter::scales).takeIf { it.isNotEmpty() } ?: valuesWhere(filter::shows)
    if (values.isEmpty()) return null
    values.sort()
    // Rounded up, so a short window with a stray value still leaves it out; never past the middle.
    val cut = if (filter.robust) minOf(ceil((1 - TrendFilter.ROBUST_SHARE) / 2 * values.size).toInt(), (values.size - 1) / 2) else 0
    return values[cut] to values[values.size - 1 - cut]
}

/**
 * The scale values from [low] to [high] need: rounded out to multiples of [step], and at least
 * [minRange] apart, widened evenly about their middle, so a steady value still has room above and
 * below.
 */
fun trendScale(low: Int, high: Int, step: Int, minRange: Int): Pair<Int, Int> {
    var bottom = Math.floorDiv(low, step) * step
    var top = -Math.floorDiv(-high, step) * step
    if (top - bottom < minRange) {
        val middle = (bottom + top) / 2
        bottom = Math.floorDiv(middle - minRange / 2, step) * step
        top = bottom + -Math.floorDiv(-minRange, step) * step
    }
    return bottom to top
}

/**
 * The scale for the values of [trends] after [fromNs] and up to [toNs] that [filter] counts, worked
 * out afresh: [trendScale] of their [trendExtent]. Null if there are none.
 */
fun trendRange(
    trends: List<TrendSnapshot>,
    fromNs: Long,
    toNs: Long,
    step: Int,
    minRange: Int,
    filter: TrendFilter = TrendFilter(),
): Pair<Int, Int>? = trendExtent(trends, fromNs, toNs, filter)?.let { (low, high) -> trendScale(low, high, step, minRange) }

/**
 * The scale a trace draws at next, given the one it drew at last, [held], and the lowest and highest
 * of the values it now counts, [extent] (see [trendExtent]): [held], while every one of those values
 * still fits within it and it is less than [HOLD_SLACK_STEPS] steps wider than they need; otherwise
 * the scale they need. So a value moving by one at the edge of a steady stretch no longer moves the
 * whole scale by a step, while a value beyond it, or values that have settled two steps narrower,
 * still move it (decision `0027`).
 */
fun heldTrendScale(held: Pair<Int, Int>?, extent: Pair<Int, Int>, step: Int, minRange: Int): Pair<Int, Int> {
    val needed = trendScale(extent.first, extent.second, step, minRange)
    if (held == null) return needed
    val fits = extent.first >= held.first && extent.second <= held.second
    val slack = (held.second - held.first) - (needed.second - needed.first)
    return if (fits && slack < HOLD_SLACK_STEPS * step) held else needed
}

/** How many steps wider than its values need a held scale may be before it narrows to them. */
const val HOLD_SLACK_STEPS = 2

/**
 * The [trendExtent] of the values of some trends after [fromNs] and up to [toNs], and how far that
 * window can move on before the points in it change: until its start reaches [leavesAtNs], the
 * earliest point in it, which then leaves, or its end reaches [entersAtNs], the earliest point after
 * it, which then enters. Each is [Long.MAX_VALUE] where there is no such point.
 */
internal class TrendWindow(val fromNs: Long, val toNs: Long, val extent: Pair<Int, Int>?, val leavesAtNs: Long, val entersAtNs: Long) {

    /**
     * Whether the window after [fromNs] and up to [toNs] holds the same points as this one: it starts
     * and ends no earlier than this one, and no point has left or entered it since.
     */
    fun holdsTheSamePoints(fromNs: Long, toNs: Long): Boolean =
        fromNs >= this.fromNs && toNs >= this.toNs && fromNs < leavesAtNs && toNs < entersAtNs
}

/** [trendExtent] for the window after [fromNs] and up to [toNs], with how far it can move on before it may change (see [TrendWindow]). */
internal fun trendWindow(trends: List<TrendSnapshot>, fromNs: Long, toNs: Long, filter: TrendFilter): TrendWindow {
    var leavesAtNs = Long.MAX_VALUE
    var entersAtNs = Long.MAX_VALUE
    // Every point, breaks and values the filter leaves out included, since any of them may decide
    // the extent, and a point's leaving or entering is what is looked for, not its value.
    for (trend in trends) {
        for (i in 0 until trend.size) {
            val t = trend.tNs[i]
            if (t > toNs) {
                if (t < entersAtNs) entersAtNs = t
            } else if (t > fromNs && t < leavesAtNs) {
                leavesAtNs = t
            }
        }
    }
    return TrendWindow(fromNs, toNs, trendExtent(trends, fromNs, toNs, filter), leavesAtNs, entersAtNs)
}

/**
 * One trace's automatic scale, kept from one frame to the next by [heldTrendScale], and shared by its
 * rows and the cog menu. While there is nothing to fit, it draws nothing and keeps the scale it had
 * for when values come back. When the view's content is replaced all at once, it starts afresh
 * ([inView]).
 *
 * [rangeFor] works the values in view out again only when they may have changed: when a value has
 * arrived, the filter has changed, or a value has left or entered the window as it moves, which at
 * a heart rate's pace is about twice a second. Otherwise every row of the trace, at every display
 * frame, takes the scale worked out last. Worked out at each row and frame, the scale of an RR trace
 * of five rows at an hour each, with 40,000 values, took 1.3 ms a row, 6.5 ms of the 8.3 ms a frame
 * has at 120 Hz (timed on a desktop's JVM by a review of the monitor, 2026-12-05; not on a phone).
 *
 * @param window how the values in view are found, which a test counts
 */
class TrendScaleHold internal constructor(private val window: (List<TrendSnapshot>, Long, Long, TrendFilter) -> TrendWindow) {

    constructor() : this(::trendWindow)

    private var held: Pair<Int, Int>? = null

    /** What [rangeFor] last worked out, and from what. */
    private var last: Worked? = null

    /** The view [inView] was last given; null before. */
    private var view: Int? = null

    /**
     * Lets go of the scale held whenever [view] is another than last time, as the view's content has
     * then been replaced all at once (see [ViewReplacements]), so the next is fitted to exactly the
     * values in view, and held from there (decision `0118`). Held across it, a scale could land up to
     * two steps wider than the values it then shows need.
     */
    fun inView(view: Int) {
        if (this.view != null && view != this.view) {
            held = null
            last = null
        }
        this.view = view
    }

    private class Worked(
        val trends: List<TrendSnapshot>,
        val filter: TrendFilter,
        val step: Int,
        val minRange: Int,
        val window: TrendWindow,
        val range: Pair<Int, Int>?,
    )

    /** The scale to draw at, for values whose lowest and highest are [extent]; null for none. */
    fun next(extent: Pair<Int, Int>?, step: Int, minRange: Int): Pair<Int, Int>? {
        if (extent == null) return null
        return heldTrendScale(held, extent, step, minRange).also { held = it }
    }

    /**
     * The scale to draw [trends] at, fitted to those of their values after [fromNs] and up to [toNs]
     * that [filter] counts, at [step] and [minRange]: as [next] would give for their [trendExtent],
     * worked out again only if the values may have changed since it last was.
     */
    fun rangeFor(trends: List<TrendSnapshot>, fromNs: Long, toNs: Long, filter: TrendFilter, step: Int, minRange: Int): Pair<Int, Int>? {
        val worked = last
        if (worked != null &&
            worked.filter == filter &&
            worked.step == step &&
            worked.minRange == minRange &&
            sameValues(worked.trends, trends) &&
            worked.window.holdsTheSamePoints(fromNs, toNs)
        ) {
            return worked.range
        }
        val found = window(trends, fromNs, toNs, filter)
        return next(found.extent, step, minRange).also { last = Worked(trends, filter, step, minRange, found, it) }
    }

    /**
     * Whether [a] and [b] hold the same points. A series only ever grows and nothing below its end
     * changes (see [TrendSeries]), and each snapshot of one shares its arrays until they grow, so the
     * same arrays at the same size are the same points, though the reading that holds them is new
     * with every line read.
     */
    private fun sameValues(a: List<TrendSnapshot>, b: List<TrendSnapshot>): Boolean =
        a.size == b.size && a.indices.all { a[it].tNs === b[it].tNs && a[it].size == b[it].size }
}
