package com.benwrk.jabjotjai.monitor

import kotlin.math.abs

/**
 * Chooses a band's scale from its recent trace, the way a monitor's auto size does, and moves the
 * band to keep the trace in its middle. It only ever picks a step of the band's [ScaleLadder], so
 * the label can always state the gain in use.
 *
 * It looks at the last [LOOKBACK_NS] in one-second bins and ignores the [OUTLIER_BINS] most
 * extreme bins at each end, so one artifact does not shrink the trace for everyone else. It steps
 * down as soon as the trace would not fit, and steps up only once a larger step has fitted for
 * [RAISE_AFTER_NS], so the trace does not pump with every beat.
 *
 * The step follows from the samples alone, timed by the sensor's clock: the last [LOOKBACK_NS] as
 * they stood at each second of the last [RAISE_AFTER_NS] (see [recentRanges]). So a moment is drawn at
 * the same step whether the screen watched it arrive, played it back at another speed or jumped to
 * it, and a gap, which brings no samples, cannot change it. Timed by the screen's clock, the hold ran
 * on through a gap at live with no samples to judge, so a step that had fitted only the last second
 * before the gap was taken partway through it. The bins are the sensor clock's whole seconds, so a
 * bin once past never changes: measured back from the newest sample instead, every bin moved with
 * each frame, and the step went up and down with them.
 *
 * Only where the band sits keeps a state of its own (see [update]). A fixed gain whose band follows the
 * trace moves its band the same way, at its own step ([follow]). Not thread-safe.
 */
class AutoScale(private val ladder: ScaleLadder, initial: BandScale = BandScale(ladder.standardIndex, centre = 0)) {

    var scale: BandScale = initial
        private set

    /**
     * @param traces the band's traces, all drawn at one scale
     * @param bandMm the band's height on the screen
     */
    fun update(traces: List<TraceSnapshot>, bandMm: Float): BandScale {
        if (bandMm <= 0f) return scale
        val ranges = recentRanges(traces)
        val range = ranges.first() ?: return scale
        // The smallest step any of them needs: a larger one is taken only once it has fitted every one.
        // One with no samples, as in the first seconds of a trace or after a gap of more than
        // LOOKBACK_NS, says nothing about a larger step, so it allows the standard one, as a fixed scale
        // starts at, and no more.
        val index = ranges.minOf { window ->
            window?.let { ladder.largestFitting(maxOf(it.last - it.first, ladder.minSpanSamples), bandMm * FILL) } ?: ladder.standardIndex
        }

        scale = BandScale(index, centred(range, index, bandMm))
        return scale
    }

    /**
     * Moves the band as [update] does, keeping the step it is at: a fixed gain whose band follows the
     * trace (decision `0117`).
     */
    fun follow(traces: List<TraceSnapshot>, bandMm: Float): BandScale {
        if (bandMm <= 0f) return scale
        val range = robustRange(traces) ?: return scale
        scale = scale.copy(centre = centred(range, scale.index, bandMm))
        return scale
    }

    /** Where the band's middle line goes for a trace whose recent [range] is drawn at step [index] of a band [bandMm] tall. */
    private fun centred(range: IntRange, index: Int, bandMm: Float): Int {
        // Moving the band only when the trace has drifted noticeably keeps it still at rest. With
        // the trace filling at most FILL of the band, a drift under RECENTRE_FRACTION cannot clip it.
        val target = range.first + (range.last - range.first) / 2
        val driftMm = abs(target - scale.centre) * ladder.mmPerSample(index)
        return if (driftMm > bandMm * RECENTRE_FRACTION) target else scale.centre
    }

    companion object {
        const val LOOKBACK_NS: Long = 8_000_000_000L
        const val BIN_NS: Long = 1_000_000_000L
        const val OUTLIER_BINS: Int = 2
        const val RAISE_AFTER_NS: Long = 8_000_000_000L

        /** How far back from the newest sample the scale looks: what [recentRanges] reads. */
        const val HISTORY_NS: Long = LOOKBACK_NS + RAISE_AFTER_NS

        /** The share of the band's height the trace may fill. */
        const val FILL: Float = 0.8f

        /** How far, as a share of the band's height, the trace may drift before the band follows. */
        const val RECENTRE_FRACTION: Float = 0.1f

        /**
         * The lowest and highest value of [traces] in the last [LOOKBACK_NS] of whole seconds of the
         * sensor's clock, up to the one their newest sample is in, after setting aside the
         * [OUTLIER_BINS] seconds with the most extreme values at each end. Null if there are no samples.
         */
        fun robustRange(traces: List<TraceSnapshot>): IntRange? = recentRanges(traces).first()

        /**
         * The range [robustRange] gives of [traces] as they stood in the second their newest sample is
         * in and in each of the seconds before it, up to [RAISE_AFTER_NS] before, newest first. Null for
         * one with no samples, as within a gap or before the trace starts; the first is null only where
         * there are no samples at all.
         */
        internal fun recentRanges(traces: List<TraceSnapshot>): List<IntRange?> {
            val bins = (HISTORY_NS / BIN_NS).toInt()
            val window = (LOOKBACK_NS / BIN_NS).toInt()
            val ranges = (RAISE_AFTER_NS / BIN_NS).toInt() + 1
            // The sensor clock's second the newest sample of any trace is in; floorDiv rounds down
            // before the clock's start as well, so every second is a bin of its own.
            val newestSecond = traces.filter { it.size > 0 }.maxOfOrNull { Math.floorDiv(it.tNs[it.size - 1], BIN_NS) }
                ?: return List(ranges) { null }
            // By how many seconds each is before the newest.
            val lows = IntArray(bins) { Int.MAX_VALUE }
            val highs = IntArray(bins) { Int.MIN_VALUE }
            for (trace in traces) {
                for (i in trace.size - 1 downTo 0) {
                    val back = newestSecond - Math.floorDiv(trace.tNs[i], BIN_NS)
                    if (back >= bins) break
                    val bin = back.toInt()
                    val value = trace.values[i]
                    if (value < lows[bin]) lows[bin] = value
                    if (value > highs[bin]) highs[bin] = value
                }
            }
            return (0 until ranges).map { back -> robustRange(lows, highs, back until back + window) }
        }

        /** The range of the bins [window] of [lows] and [highs], as [robustRange] sets outliers aside; null where none holds a sample. */
        private fun robustRange(lows: IntArray, highs: IntArray, window: IntRange): IntRange? {
            val filledLows = window.map { lows[it] }.filter { it != Int.MAX_VALUE }.sorted()
            val filledHighs = window.map { highs[it] }.filter { it != Int.MIN_VALUE }.sortedDescending()
            if (filledLows.isEmpty()) return null
            // Never set aside more than a minority of the bins, as there are few just after a start.
            val skip = minOf(OUTLIER_BINS, (filledLows.size - 1) / 2)
            val low = filledLows[skip]
            val high = filledHighs[skip]
            return minOf(low, high)..maxOf(low, high)
        }
    }
}
