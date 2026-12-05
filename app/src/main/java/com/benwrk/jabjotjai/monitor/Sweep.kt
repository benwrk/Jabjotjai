package com.benwrk.jabjotjai.monitor

/**
 * The geometry of a bedside-monitor sweep. Each sample is placed by its sensor time modulo the
 * sweep window, so the trace writes left to right and wraps; a blank stretch just ahead of the
 * cursor erases the previous pass. Pure, so it can be tested without a screen.
 */
object Sweep {

    /**
     * How far behind the newest sample the cursor runs. Frames arrive in bursts, so drawing each
     * burst at its arrival would jump; running a little behind lets samples be revealed at the pace
     * they were measured.
     */
    const val DISPLAY_LATENCY_NS: Long = 1_000_000_000L

    /** Consecutive samples further apart than this are not joined: a gap is drawn as a break. */
    const val MAX_JOIN_NS: Long = 100_000_000L

    /** The blank stretch ahead of a sweep's cursor, as a fraction of one row: one fortieth. */
    const val ERASE_FRACTION = 40L

    /** How long a sweep across [widthMm] lasts at [mmPerSecond]. */
    fun windowNs(widthMm: Float, mmPerSecond: Float): Long = (widthMm.toDouble() / mmPerSecond * 1e9).toLong()

    /**
     * The sensor time the cursor is at: the newest sample's time plus the time elapsed since its
     * frame arrived, less [latencyNs]. While nothing arrives it goes on past the newest sample, so a
     * gap is drawn as blank as it is long, rather than the last sweep standing there as if it were
     * current (decision `0053`).
     */
    fun cursorNs(timing: FrameTiming, nowMonoNs: Long, latencyNs: Long = DISPLAY_LATENCY_NS): Long =
        timing.lastSampleTNs + (nowMonoNs - timing.receivedMonoNs) - latencyNs

    /** Where a sample at [tNs] falls across the window, from 0 (left edge) to just under 1. */
    fun xFraction(tNs: Long, windowNs: Long): Float = Math.floorMod(tNs, windowNs).toFloat() / windowNs

    /**
     * Where a sample at [tNs] falls in a cascade of [rows] rows, each [rowWindowNs] wide: one sweep
     * [rows] times as long, folded into rows top to bottom, as a bedside monitor cascades its ECG.
     * How far along the cascade it is, in rows, from 0 to just under [rows]: its whole part is the
     * row, from 0 at the top, and the rest how far across that row. A single number, so drawing
     * thousands of samples a frame allocates nothing.
     */
    fun cascadeAcross(tNs: Long, rowWindowNs: Long, rows: Int): Float = xFraction(tNs, rowWindowNs * rows) * rows

    /**
     * The index ranges of [tNs] (oldest first) to draw as connected lines: samples after the
     * cursor's erase gap and up to the cursor, split wherever consecutive samples are more than
     * [maxJoinNs] apart and, if the trace [wraps], wherever the sweep wraps to the left edge.
     */
    fun runs(tNs: LongArray, cursorNs: Long, windowNs: Long, eraseNs: Long, maxJoinNs: Long = MAX_JOIN_NS, wraps: Boolean = true): List<IntRange> {
        val earliest = cursorNs - windowNs + eraseNs
        val runs = ArrayList<IntRange>()
        var runStart = -1
        var previous = -1
        for (i in tNs.indices) {
            val t = tNs[i]
            if (t !in (earliest + 1)..cursorNs) continue
            val breaks = previous < 0 ||
                previous != i - 1 ||
                t - tNs[previous] > maxJoinNs ||
                (wraps && Math.floorMod(t, windowNs) < Math.floorMod(tNs[previous], windowNs))
            if (breaks) {
                if (runStart >= 0) runs.add(runStart..previous)
                runStart = i
            }
            previous = i
        }
        if (runStart >= 0) runs.add(runStart..previous)
        return runs
    }
}

/**
 * Where one trace draws each moment: its time laid out as one strip folded across its [rows] rows,
 * each [rowNs] wide, top to bottom, when the newest moment it shows is [newestNs], the cursor of a
 * waveform or the playhead of heart rate and RR. The one rule for where a moment is drawn and which
 * moment is under a place on the glass, for every signal.
 *
 * Sweeping, a moment is drawn where its time falls in the strip, as [Sweep.cascadeAcross] places it,
 * and stays there while the cursor writes over the strip before; scrolling, the strip ends at the
 * newest moment, at the right edge of the last row, and everything moves left as time passes.
 */
class TraceStrip(val newestNs: Long, val rowNs: Long, val rows: Int, val display: TraceDisplay) {

    private val stripNs = rowNs * rows

    /** How long the blank stretch ahead of a sweep's cursor lasts; a scroll has none. */
    private val eraseNs = if (display == TraceDisplay.SWEEP) rowNs / Sweep.ERASE_FRACTION else 0L

    /** The latest moment not shown: a whole strip back from the newest, less a sweep's blank stretch. */
    val fromNs: Long = newestNs - stripNs + eraseNs

    /**
     * How far along the strip [tNs] is drawn, in rows: its whole part is the row, from 0 at the top,
     * and the rest how far across that row. A single number, so drawing thousands of samples a frame
     * allocates nothing. The newest moment of a scroll is drawn at [rows], the right edge of the last row.
     */
    fun along(tNs: Long): Float = when (display) {
        TraceDisplay.SWEEP -> Sweep.cascadeAcross(tNs, rowNs, rows)
        TraceDisplay.SCROLL -> (tNs - (newestNs - stripNs)).toFloat() / rowNs
    }

    /**
     * The moment drawn [fraction] of the way across row [row]: the inverse of [along]. Sweeping, the
     * part of the strip ahead of the cursor shows the sweep before, so its moments are older.
     */
    fun timeAt(row: Int, fraction: Float): Long {
        val alongNs = ((row + fraction.coerceIn(0f, 1f)).toDouble() * rowNs).toLong()
        return when (display) {
            TraceDisplay.SWEEP -> newestNs - Math.floorMod(Math.floorMod(newestNs, stripNs) - alongNs, stripNs)
            TraceDisplay.SCROLL -> newestNs - stripNs + alongNs
        }
    }

    /**
     * The index ranges of [tNs] (oldest first) to draw as connected lines: the moments shown, split
     * wherever consecutive ones are more than [maxJoinNs] apart and, sweeping, wherever the sweep
     * wraps to the left edge (see [Sweep.runs]).
     */
    fun runs(tNs: LongArray, maxJoinNs: Long = Sweep.MAX_JOIN_NS): List<IntRange> =
        Sweep.runs(tNs, newestNs, stripNs, eraseNs, maxJoinNs, wraps = display == TraceDisplay.SWEEP)
}
