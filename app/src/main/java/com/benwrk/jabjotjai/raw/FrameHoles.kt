package com.benwrk.jabjotjai.raw

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * What finding a hole before a waveform frame needs of its sensor timestamps: the first, the last,
 * which is the sensor's own timestamp of the frame, and how many there are.
 */
data class FrameStamps(val firstTNs: Long, val lastTNs: Long, val count: Int) {

    /** The step between the frame's samples as the SDK stamped them, evenly spread from its first to its last. */
    val stepNs: Double get() = (lastTNs - firstTNs).toDouble() / (count - 1)

    companion object {
        /** An `ecg` or `acc` frame's [tNs] as such; null for a frame with none. */
        fun of(tNs: List<Long>): FrameStamps? = if (tNs.isEmpty()) null else FrameStamps(tNs.first(), tNs.last(), tNs.size)
    }
}

/**
 * A raw line's `"t_ns":` array as [FrameStamps], found as text rather than by decoding the line, for a
 * reader that passes over waveform frames undecoded ([monoNsOf] is the same for the receive time).
 * Null for a line without one, or with a value that is not a whole number a [Long] holds, as only a
 * damaged line could have.
 */
fun frameStampsOf(line: String): FrameStamps? {
    val at = line.indexOf(T_NS_FIELD)
    if (at < 0) return null
    var i = at + T_NS_FIELD.length
    var first = 0L
    var last = 0L
    var count = 0
    while (true) {
        val start = i
        var value = 0L
        while (i < line.length && line[i] in '0'..'9') {
            val digit = line[i] - '0'
            if (value > (Long.MAX_VALUE - digit) / 10) return null
            value = value * 10 + digit
            i++
        }
        if (i == start || i >= line.length) return null
        if (count == 0) first = value
        last = value
        count++
        when (line[i]) {
            ',' -> i++
            ']' -> return FrameStamps(first, last, count)
            else -> return null
        }
    }
}

private const val T_NS_FIELD = "\"t_ns\":["

/**
 * Whole frames a waveform stream lost while it stayed connected, found before the frame that came
 * after them. The SDK stamps each frame's samples by spreading them evenly back from the frame's own
 * timestamp, its last sample's, to that of the last frame of the stream it parsed, so the frame after
 * a hole is stamped across it: its samples, in fact contiguous at the stream's rate, read as steps
 * of as many periods as frames were spread over, the hole's and its own (`docs/raw-format.md`, notes
 * for a reader; `docs/observations/the-h10s-ecg-loses-whole-frames-while-connected.md`). Nothing in the
 * file marks such a hole: every reader that stops at a dropout finds it here (decision `0126`).
 *
 * @property fromTNs the last sample before the hole: the timestamp the SDK spread the frame back to,
 *   its first stamp less one step, which in every hole in the recordings kept was the last stamp of
 *   the frame before it in the file, to within 128 ns
 * @property toTNs the frame's first sample, placed back from its own timestamp at [periodNs]
 * @property framesLost how many frames the hole held: the frames the SDK spread this one over, less
 *   itself. Taken from the stream's period, which may be slightly off the sensor's own, so one or two
 *   frames out in a hole of a hundred or more
 * @property periodNs the step between the frame's samples once the hole is taken out of it
 */
data class FrameHole(val fromTNs: Long, val toTNs: Long, val framesLost: Int, val periodNs: Double)

/** Finds [FrameHole]s: the one place it is worked out, for the count and the waveforms alike. */
object FrameHoles {

    /**
     * A frame whose step is at least this many times its stream's period follows a hole. In the
     * recordings kept, 572,061 of 572,108 ECG frames stamped from the frame before them stepped by 0.95
     * to 1.05 periods and the other 47 by 2 to 10, none between; the accelerometer's alike, the other
     * 95 by 2 to 154.
     */
    const val HOLE_RATIO = 1.5

    /**
     * How far the stamp a frame was spread back to may be from the last stamp of the frame before it,
     * for the SDK to have spread it from that frame: the SDK rounds each stamp but a frame's last to
     * the 128 ns a `double` holds near 6 × 10^17, and in every hole in the recordings kept the two were
     * within that ([FrameHole.fromTNs]). A thousandth of the accelerometer's period, the shorter.
     */
    const val SPREAD_WITHIN_NS = 1_000L

    /**
     * A stream's sample period once [stamps]' frame has been read, from [periodNs] before it, or null
     * for one with none yet: learned from the stream's first frame of two samples or more, which the
     * SDK stamps back from its own timestamp at the rate the stream was started with, and learned again
     * from a frame whose step is below [periodNs] by [HOLE_RATIO] or more, as one learned from a frame
     * after a hole would be, but only if the SDK spread that frame back to [lastTNs], the last stamp of
     * the stream's frame before it ([spreadFrom]). A frame whose stamps were drawn together otherwise,
     * as a digit changed in one of them by damage would leave them, teaches nothing: learned from it,
     * the period would make every frame after it read as following a hole. Otherwise the period stays,
     * so it changes only at those frames. A stream started again at a lower rate in the same segment
     * would read as a hole before every frame; the app asks for the same settings at every start
     * (`StreamSettings`).
     */
    fun periodAfter(periodNs: Long?, stamps: FrameStamps?, lastTNs: Long?): Long? {
        if (stamps == null || stamps.count < 2) return periodNs
        val step = stamps.stepNs
        if (step <= 0.0) return periodNs
        if (periodNs == null) return step.roundToLong()
        return if (step * HOLE_RATIO <= periodNs && spreadFrom(stamps, lastTNs)) step.roundToLong() else periodNs
    }

    /**
     * Whether the SDK spread the frame of [stamps] back to [lastTNs], as it stamps every frame but the
     * first on a connection from the frame of its stream before it: its first stamp less one step is
     * that stamp, to within [SPREAD_WITHIN_NS]. Not known, and so not, without [lastTNs].
     */
    fun spreadFrom(stamps: FrameStamps, lastTNs: Long?): Boolean =
        lastTNs != null && abs(stamps.firstTNs - stamps.stepNs - lastTNs) <= SPREAD_WITHIN_NS

    /**
     * The hole before the frame of [stamps], if its step is [HOLE_RATIO] or more of [periodNs], its
     * stream's period before it ([periodAfter]); null if it follows none, or if either is not known.
     * Told from the frame alone, so a reader starting part-way through a file finds the same holes as
     * one reading it from its start.
     */
    fun holeBefore(stamps: FrameStamps?, periodNs: Long?): FrameHole? {
        if (stamps == null || periodNs == null || periodNs <= 0L || stamps.count < 2) return null
        val step = stamps.stepNs
        if (step < HOLE_RATIO * periodNs) return null
        val spreadOver = (step / periodNs).roundToInt()
        val period = step / spreadOver
        return FrameHole(
            fromTNs = stamps.firstTNs - step.roundToLong(),
            toTNs = stamps.lastTNs - ((stamps.count - 1) * period).roundToLong(),
            framesLost = spreadOver - 1,
            periodNs = period,
        )
    }

    /**
     * [tNs], the stamps of the frame after [hole], as its samples were taken: contiguous at the hole's
     * [FrameHole.periodNs], ending at the frame's own timestamp, its last, which stays as delivered.
     * The file keeps the SDK's stamps; this is how a reader draws them.
     */
    fun retimed(tNs: List<Long>, hole: FrameHole): List<Long> {
        val last = tNs.lastOrNull() ?: return tNs
        return List(tNs.size) { j -> last - ((tNs.size - 1 - j) * hole.periodNs).roundToLong() }
    }
}
