package com.benwrk.jabjotjai.monitor

import kotlin.math.abs

/**
 * Chooses a band's scale from its trace, the way a monitor's auto size does, and moves the band to
 * keep the trace in its middle. It only ever picks a step of the band's [ScaleLadder], so the label
 * can always state the gain in use.
 *
 * Whenever the view's content is replaced all at once, it fits everything the screen shows ([fit]):
 * as a band starts, as the monitor opens or comes back to the front, and as the playhead lands after
 * a drag, a jump or a tap, or goes back to live (decision `0118`, see [ViewReplacements]). Otherwise it
 * follows the live rule from the step it has ([update]), and while the timeline is being dragged it
 * keeps its step ([show]).
 *
 * The live rule looks at the last [LOOKBACK_NS] in one-second bins and ignores the [OUTLIER_BINS] most
 * extreme bins at each end, so one artifact does not shrink the trace for everyone else. It steps down
 * as soon as the trace would not fit, and steps up only once a larger step has fitted for
 * [RAISE_AFTER_NS], so the trace does not pump with every beat.
 *
 * It judges the samples alone, timed by the sensor's clock: the last [LOOKBACK_NS] as they stood at
 * each second of the last [RAISE_AFTER_NS] (see [recentRanges]), so a gap, which brings no samples,
 * cannot change the step. Timed by the screen's clock, the hold ran on through a gap at live with no
 * samples to judge, so a step that had fitted only the last second before the gap was taken partway
 * through it. The bins are the sensor clock's whole seconds, so a bin once past never changes: measured
 * back from the newest sample instead, every bin moved with each frame, and the step went up and down
 * with them.
 *
 * A fixed gain whose band follows the trace moves its band the same way, at its own step ([follow]).
 * Not thread-safe.
 */
class AutoScale(private val ladder: ScaleLadder, initial: BandScale = BandScale(ladder.standardIndex, centre = 0)) {

    var scale: BandScale = initial
        private set

    /** The sensor clock's second the newest sample was in when [fit] last fitted the screen, from which a step up waits; null before. */
    private var fittedSecond: Long? = null

    /** The view [show] was last given; null before it has drawn anything. */
    private var view: Int? = null

    /**
     * The scale to draw [lines] at in a band [bandMm] tall, where the screen shows the moments in
     * [shownNs]: fitted to all they show there the first time, and whenever [view] is another than last
     * time, as the view's content has then been replaced all at once (see [ViewReplacements]);
     * otherwise as the live rule has it ([update]). While [scrubbing], the timeline being dragged, the
     * step stays as it is and only the band moves. With [fixedIndex], the step is that one, and only the
     * band moves and is fitted, a fixed gain whose band follows the trace (decision `0117`).
     */
    fun show(lines: List<TraceSnapshot>, bandMm: Float, shownNs: LongRange?, view: Int, scrubbing: Boolean, fixedIndex: Int? = null): BandScale {
        if (fixedIndex != null) scale = scale.copy(index = fixedIndex)
        if (bandMm <= 0f) return scale
        val replaced = view != this.view
        this.view = view
        // A drag shows another moment at every step; the scale fits once the finger is lifted.
        if (replaced && !scrubbing && shownNs != null) fit(lines, bandMm, shownNs, keepStep = fixedIndex != null)?.let { return it }
        return if (fixedIndex != null || scrubbing) follow(lines, bandMm) else update(lines, bandMm)
    }

    /**
     * Fits the scale to everything [lines] show at the moments in [shownNs], what the screen shows: the
     * largest step at which all of it takes at most [FILL] of a band [bandMm] tall, with the band's
     * middle line in the middle of it. Nothing is set aside as an outlier, since the stretch moved to may
     * be the one most out of the ordinary. As the live rule does, it takes no step larger than the
     * standard one while the trace has less than [LOOKBACK_NS] behind it, too little to judge by. With
     * [keepStep], only the band moves. From here a step up, and a band moving for anything but samples
     * it would leave, wait for [RAISE_AFTER_NS] of trace, so what the screen shows stays in the band.
     * Null, changing nothing, where the screen shows no sample.
     */
    fun fit(lines: List<TraceSnapshot>, bandMm: Float, shownNs: LongRange, keepStep: Boolean = false): BandScale? {
        if (bandMm <= 0f) return null
        var low = Int.MAX_VALUE
        var high = Int.MIN_VALUE
        var oldestNs = Long.MAX_VALUE
        var newestNs = Long.MIN_VALUE
        for (line in lines) {
            if (line.size == 0) continue
            oldestNs = minOf(oldestNs, line.tNs[0])
            newestNs = maxOf(newestNs, line.tNs[line.size - 1])
            for (i in 0 until line.size) {
                if (line.tNs[i] !in shownNs) continue
                val value = line.values[i]
                if (value < low) low = value
                if (value > high) high = value
            }
        }
        if (low > high) return null
        val index = if (keepStep) {
            scale.index
        } else {
            val fitting = ladder.largestFitting(maxOf(high - low, ladder.minSpanSamples), bandMm * FILL)
            if (newestNs - oldestNs < LOOKBACK_NS) minOf(fitting, ladder.standardIndex) else fitting
        }
        fittedSecond = Math.floorDiv(newestNs, BIN_NS)
        scale = BandScale(index, low + (high - low) / 2)
        return scale
    }

    /**
     * The live rule, from the step the scale has: down at once to the step the last [LOOKBACK_NS] need
     * where they would not fit it; up only to the step every one of the last [LOOKBACK_NS] as they stood
     * at each of the last [RAISE_AFTER_NS] of seconds allows, and only once [RAISE_AFTER_NS] of trace
     * has come since the screen was last fitted ([fit]). A window with no samples, as in the first
     * seconds of a trace or after a gap of more than [LOOKBACK_NS], says nothing about a larger step, so
     * it allows the standard one, as a fixed scale starts at, and no more.
     *
     * Updated as the samples arrive, this is the step decision `0107` worked out from them alone: a step
     * up waits until every window allows it, and a step down comes as soon as the newest does not.
     *
     * @param traces the band's traces, all drawn at one scale
     * @param bandMm the band's height on the screen
     */
    fun update(traces: List<TraceSnapshot>, bandMm: Float): BandScale {
        if (bandMm <= 0f) return scale
        val ranges = recentRanges(traces)
        val newest = ranges.first() ?: return scale
        val newestSecond = newestSecond(traces) ?: return scale
        val needs = ranges.map { window -> window?.let { stepFitting(it, bandMm) } ?: ladder.standardIndex }
        val held = scale.index
        val index = when {
            needs.first() < held -> needs.first()
            needs.min() > held && !holding(newestSecond) -> needs.min()
            else -> held
        }
        scale = BandScale(index, centred(newest, index, bandMm, newestSecond))
        return scale
    }

    /**
     * Moves the band as [update] does, keeping the step it is at: a fixed gain whose band follows the
     * trace (decision `0117`), and any band while the timeline is being dragged.
     */
    fun follow(traces: List<TraceSnapshot>, bandMm: Float): BandScale {
        if (bandMm <= 0f) return scale
        val range = robustRange(traces) ?: return scale
        val newestSecond = newestSecond(traces) ?: return scale
        scale = scale.copy(centre = centred(range, scale.index, bandMm, newestSecond))
        return scale
    }

    /** The largest step at which [range] fills at most [FILL] of a band [bandMm] tall. */
    private fun stepFitting(range: IntRange, bandMm: Float): Int = ladder.largestFitting(maxOf(range.last - range.first, ladder.minSpanSamples), bandMm * FILL)

    /** Whether less than [RAISE_AFTER_NS] of trace has come since the screen was fitted, the newest sample being in [newestSecond]. */
    private fun holding(newestSecond: Long): Boolean = fittedSecond?.let { newestSecond - it in 0 until RAISE_AFTER_NS / BIN_NS } ?: false

    /**
     * Where the band's middle line goes for a trace whose recent [range] is drawn at step [index] of a
     * band [bandMm] tall, its newest sample in [newestSecond].
     */
    private fun centred(range: IntRange, index: Int, bandMm: Float, newestSecond: Long): Int {
        // Moving the band only when the trace has drifted noticeably keeps it still at rest. With
        // the trace filling at most FILL of the band, a drift under RECENTRE_FRACTION cannot clip it.
        val target = range.first + (range.last - range.first) / 2
        val mmPerSample = ladder.mmPerSample(index)
        if (abs(target - scale.centre) * mmPerSample <= bandMm * RECENTRE_FRACTION) return scale.centre
        // Just after the screen was fitted, the band stays where that put it, so all the screen showed
        // stays in it, unless the newest samples would leave it there or the step has changed.
        val half = bandMm / 2
        val inBand = (range.last - scale.centre) * mmPerSample <= half && (scale.centre - range.first) * mmPerSample <= half
        return if (holding(newestSecond) && inBand && index == scale.index) scale.centre else target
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
         * The sensor clock's second the newest sample of any of [traces] is in; null if there are none.
         * floorDiv rounds down before the clock's start as well, so every second is a bin of its own.
         */
        private fun newestSecond(traces: List<TraceSnapshot>): Long? =
            traces.filter { it.size > 0 }.maxOfOrNull { Math.floorDiv(it.tNs[it.size - 1], BIN_NS) }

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
            val newestSecond = newestSecond(traces) ?: return List(ranges) { null }
            // By how many seconds each is before the newest.
            val lows = IntArray(bins) { Int.MAX_VALUE }
            val highs = IntArray(bins) { Int.MIN_VALUE }
            for (trace in traces) {
                for (i in trace.size - 1 downTo 0) {
                    val back = newestSecond - Math.floorDiv(trace.tNs[i], BIN_NS)
                    // Later than the newest second, as a sample after its trace's last would be, it has no
                    // bin, and indexing one before the first would end the app, and the recording with it.
                    if (back < 0) continue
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
