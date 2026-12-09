package com.benwrk.jabjotjai.raw

import kotlin.math.abs

// The time base (decision `0108`): the mappings from what a raw file holds to a time, kept here once, so
// every reader, and a detector when there is one, places a record the same way. A record onto the
// device's clocks (`timeMonoNs`, `receivedAt`); a segment's times onto another's clock (`clockShiftNs`,
// `shiftedBy`); and the sensor's clock onto the device's monotonic clock (`ArrivalDelay`). None of the
// clocks runs unbroken through a recording (`docs/raw-format.md`, "Three clocks"), and each mapping
// says where it stops.

/** When this record happened on the device's monotonic clock: its receive time, or a header's start. */
fun RawRecord.timeMonoNs(): Long = when (this) {
    is HeaderRecord -> start.monoNs
    is EventRecord -> monoNs
    is EcgRecord -> monoNs
    is AccRecord -> monoNs
    is HrRecord -> monoNs
    is EndRecord -> monoNs
}

/** When the device received this record, on both its clocks, or wrote it, for an end; null for a header, whose time is its `start`. */
fun RawRecord.receivedAt(): Stamp? = when (this) {
    is EventRecord -> Stamp(wallMs, monoNs)
    is EcgRecord -> Stamp(wallMs, monoNs)
    is AccRecord -> Stamp(wallMs, monoNs)
    is HrRecord -> Stamp(wallMs, monoNs)
    is EndRecord -> Stamp(wallMs, monoNs)
    is HeaderRecord -> null
}

/**
 * What to add to [earlier]'s monotonic times to place them on [current]'s clock. Within one run of
 * the device both segments share one monotonic clock, so nothing; a restart in between starts it
 * again from zero, which shows as the gap between wall-clock and monotonic time at each segment's
 * start differing, and that difference moves the earlier times across. Network time corrections
 * are assumed to move the wall clock by far less than [RESTART_THRESHOLD_NS], and so are not taken
 * for a restart; how far they move it has not been measured. Decision `0089` keeps the guess and its
 * 60 s, which `EarlierTrendsTest` pins.
 */
fun clockShiftNs(earlier: HeaderRecord, current: HeaderRecord): Long {
    val shift = (earlier.start.wallMs * 1_000_000 - earlier.start.monoNs) - (current.start.wallMs * 1_000_000 - current.start.monoNs)
    return if (abs(shift) > RESTART_THRESHOLD_NS) shift else 0L
}

private const val RESTART_THRESHOLD_NS = 60_000_000_000L

/**
 * [this] with its times on the device's monotonic clock moved by [ns], placing a record of an
 * earlier segment on the current segment's clock (see [clockShiftNs]); the sensor's own sample
 * times stay as it sent them. Nothing is copied when there is nothing to move, the usual case.
 */
fun RawRecord.shiftedBy(ns: Long): RawRecord = if (ns == 0L) {
    this
} else {
    when (this) {
        is HeaderRecord -> copy(start = start.copy(monoNs = start.monoNs + ns))
        is EventRecord -> copy(monoNs = monoNs + ns)
        is EcgRecord -> copy(monoNs = monoNs + ns)
        is AccRecord -> copy(monoNs = monoNs + ns)
        is HrRecord -> copy(monoNs = monoNs + ns)
        is EndRecord -> copy(monoNs = monoNs + ns)
    }
}

/**
 * The map from one waveform stream's sensor clock onto the device's monotonic clock: a sample's
 * sensor time plus the least delay seen, over the last [WINDOW_NS] of frames, between a frame's last
 * sample being taken and the frame arriving. Frames are only ever delayed on the way, by amounts that
 * vary from frame to frame, so the least delay is the steadiest map. The monitor's sweep places its
 * samples by it, so its cursor moves at an even pace where, anchored to each frame's own arrival, it
 * jumped by that variation at every frame (decision `0034`).
 *
 * It holds within one run of the sensor's clock, which starts again from its default whenever the
 * sensor shuts down (`docs/raw-format.md`, "Three clocks"). It starts afresh by itself when the sensor's
 * times go back. Its reader starts it afresh ([startAfresh]) at a segment's start and at each dropout of
 * its stream, across which the sensor's times can run on after a restart all the same (decision
 * `0130`); not at a run of frames lost while connected, through which the sensor stays connected, so it
 * does not shut down and its clock runs on.
 *
 * Not thread-safe: one reader feeds it.
 */
class ArrivalDelay {
    private val received = ArrayDeque<Long>()
    private val delays = ArrayDeque<Long>()

    /** The last sample's sensor time of the frame taken in last since it started afresh; null for none. */
    private var lastSampleTNs: Long? = null

    /**
     * Takes in a frame whose last sample, taken at [lastSampleTNs] on the sensor's clock, arrived at
     * [receivedMonoNs] on the device's monotonic clock. Returns the least delay with it taken in: what
     * to add to a sensor time to place it on the device's monotonic clock.
     */
    fun take(lastSampleTNs: Long, receivedMonoNs: Long): Long {
        // The sensor's clock went back, as it does when the sensor shuts down: delays measured against
        // the run before no longer hold.
        if (this.lastSampleTNs.let { it != null && lastSampleTNs < it }) startAfresh()
        this.lastSampleTNs = lastSampleTNs
        received.addLast(receivedMonoNs)
        delays.addLast(receivedMonoNs - lastSampleTNs)
        while (received.first() < receivedMonoNs - WINDOW_NS) {
            received.removeFirst()
            delays.removeFirst()
        }
        return delays.min()
    }

    /** Forgets every delay seen, so the frames from here on are placed by their own. */
    fun startAfresh() {
        received.clear()
        delays.clear()
        lastSampleTNs = null
    }

    private companion object {
        /** Long enough to see a frame that came through quickly, short enough to follow clock drift. */
        const val WINDOW_NS = 30_000_000_000L
    }
}
