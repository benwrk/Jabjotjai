package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.Stamp
import kotlin.math.abs

/** A sample read off a waveform trace: [value] at [tNs] on the sensor's clock. */
data class WavePoint(val tNs: Long, val value: Int)

/**
 * The sample of [trace] nearest [tNs], no further from it than [withinNs], among those later than
 * [fromNs] up to [toNs], the stretch the trace shows; null if there is none. The samples are oldest
 * first, so the nearest is found by halving rather than by reading them all at every frame.
 */
fun nearestSample(trace: TraceSnapshot, tNs: Long, fromNs: Long, toNs: Long, withinNs: Long): WavePoint? {
    val times = trace.tNs
    val first = firstAfter(times, fromNs)
    val last = firstAfter(times, toNs) - 1
    if (first > last) return null
    // The shown samples either side of tNs; where tNs is beyond the shown stretch, its nearest end.
    val after = firstAfter(times, tNs - 1)
    var nearest: WavePoint? = null
    var nearestDistance = Long.MAX_VALUE
    for (i in intArrayOf(after - 1, after)) {
        val index = i.coerceIn(first, last)
        val distance = abs(times[index] - tNs)
        if (distance <= withinNs && distance < nearestDistance) {
            nearest = WavePoint(times[index], trace.values[index])
            nearestDistance = distance
        }
    }
    return nearest
}

/** The index of the first of [times], oldest first, later than [tNs]; their count if none is. */
private fun firstAfter(times: LongArray, tNs: Long): Int {
    var low = 0
    var high = times.size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (times[middle] <= tNs) low = middle + 1 else high = middle
    }
    return low
}

/** Whether [tNs] falls inside one of [gaps]: after the last sample before it and before the first after. */
fun inGap(gaps: List<SensorGap>, tNs: Long): Boolean = gaps.any { tNs > it.fromTNs && tNs < it.toTNs }

/**
 * The device's wall-clock time, in milliseconds, of [tNs] on the sensor's clock, for a segment whose
 * header was stamped at [start]: the sensor's clock is placed on the device's as [timing] places it
 * for the sweep, by the frame that arrived soonest after its last sample (see [com.benwrk.jabjotjai.raw.ArrivalDelay]), and
 * the device's monotonic clock on its wall clock as the header's stamp places it.
 */
fun sensorWallMs(tNs: Long, timing: FrameTiming, start: Stamp): Long = start.wallMs + Math.floorDiv(sensorMonoNs(tNs, timing) - start.monoNs, 1_000_000L)

/**
 * [tNs] on the sensor's clock placed on the device's monotonic clock as [timing] places it for the sweep,
 * by the frame that arrived soonest after its last sample: where the timeline's gaps and interruptions are.
 */
fun sensorMonoNs(tNs: Long, timing: FrameTiming): Long = tNs + (timing.receivedMonoNs - timing.lastSampleTNs)
