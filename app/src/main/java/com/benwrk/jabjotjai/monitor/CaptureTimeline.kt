package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.GapRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.recordings.DropoutState
import com.benwrk.jabjotjai.recordings.DropoutTracker

/** When a record happened on the device's monotonic clock: its receive time, or a gap's end, else its start. */
fun RawRecord.timeMonoNs(): Long = when (this) {
    is HeaderRecord -> start.monoNs
    is EventRecord -> monoNs
    is EcgRecord -> monoNs
    is AccRecord -> monoNs
    is HrRecord -> monoNs
    is GapRecord -> toMonoNs ?: fromMonoNs
    is EndRecord -> monoNs
}

/**
 * The recording's connection, sensor battery and dropouts as they stood at some moment, and whether
 * the device's Bluetooth was off then.
 */
data class CaptureStateAt(
    val connection: String?,
    val batteryPercentage: Int?,
    /** The segment's own dropouts so far, and what counting on from here needs (see [DropoutTracker]). */
    val dropouts: DropoutState = DropoutState(),
    /** The dropouts of the recording's segments before this one, so the count runs across all of it. */
    val dropoutsBefore: Int = 0,
    val bluetoothOff: Boolean = false,
) {
    /** The recording's dropouts up to this moment, one still going on included (decision `0064`). */
    val dropoutCount: Int get() = dropoutsBefore + dropouts.count

    companion object {
        val INITIAL = CaptureStateAt(connection = null, batteryPercentage = null)
    }
}

/**
 * The recording's connection, sensor battery and dropouts, and whether the device's Bluetooth is
 * off, as its records change them. The one place these rules are kept, so the running segment's
 * model and the reader of earlier segments agree on the state at every moment; the dropouts
 * themselves are counted by [DropoutTracker].
 */
class CaptureStateTracker {

    private val dropouts = DropoutTracker()

    var state: CaptureStateAt = CaptureStateAt.INITIAL
        private set

    /** When the dropout going on began, on the device's monotonic clock, or null (see [DropoutTracker.outSinceNs]). */
    val dropoutSinceNs: Long? get() = dropouts.outSinceNs

    /** The time the segment's dropouts that have ended lost, counted from where reading started (see [DropoutTracker.endedLostNs]). */
    val dropoutsEndedLostNs: Long get() = dropouts.endedLostNs

    /** For a reader that starts part-way through a file: the state as it stood just before. */
    fun startFrom(state: CaptureStateAt) {
        this.state = state
        dropouts.startFrom(state.dropouts)
    }

    /**
     * Takes [record]'s effect: a connection event sets the connection, a battery event the battery,
     * a Bluetooth power event whether Bluetooth is off, and the dropouts are counted on. A header
     * starts a segment, with none of the connection, battery or Bluetooth power the one before it
     * ended in, so reading on from one segment into the next gives the state that starting in the next
     * does; its dropouts are counted on after the last segment's, as the count is the whole
     * recording's. Returns whether the state changed.
     *
     * A segment's first event is normally its Bluetooth power: Polar's SDK reports it as soon as the
     * app gives it a callback, and again whenever it changes (`BDBleApiImpl.setApiCallback` and
     * `stateChanged`, SDK 9.0.0, read from its decompiled bytecode on 2026-12-05).
     */
    fun accept(record: RawRecord): Boolean {
        dropouts.accept(record)
        val next = when (record) {
            is EventRecord -> when (record.event) {
                RawEvents.CONNECTING, RawEvents.CONNECTED, RawEvents.DISCONNECTED -> state.copy(connection = record.event)
                RawEvents.BATTERY -> state.copy(batteryPercentage = record.levelPct)
                RawEvents.BLE_POWER -> state.copy(bluetoothOff = record.value == RawEvents.BLE_POWER_OFF)
                else -> state
            }

            is HeaderRecord -> CaptureStateAt.INITIAL.copy(dropoutsBefore = state.dropoutCount)

            else -> state
        }.copy(dropouts = dropouts.state)
        val changed = next != state
        state = next
        return changed
    }

    /**
     * A frame of [stream] received at [monoNs], for a reader that passes over waveform frames without
     * decoding them, so that their part in counting dropouts is still taken. Returns whether the state
     * changed.
     */
    fun frame(stream: String, monoNs: Long): Boolean {
        if (!dropouts.frame(stream, monoNs)) return false
        state = state.copy(dropouts = dropouts.state)
        return true
    }
}

/**
 * A map of a segment's raw file, built by the one reader that reads it from its first line:
 * where in the file each second of the segment starts, how the connection, battery and dropout
 * count changed, and where its dropouts are ([dropouts]). A reader that jumps to an earlier moment
 * starts at [markAtOrBefore] and takes the state from [stateAt], rather than reading the whole file
 * again, which takes more time the longer the segment runs.
 *
 * Thread-safe: one reader adds to it while others look things up.
 */
class CaptureTimeline(private val stepNs: Long = STEP_NS) {

    private var times = LongArray(1024)
    private var offsets = LongArray(1024)
    private var count = 0

    private var stateTimes = LongArray(64)
    private val states = ArrayList<CaptureStateAt>()

    /** The dropouts whose both ends are in the file, one for each stream's gap, in the order read. */
    private val closedDropouts = ArrayList<TimelineGap>()

    /** Each stream lost and not yet recorded as a gap, with the receive time of its last frame. */
    private val openDropouts = LinkedHashMap<String, Long>()

    /** Notes a stream's dropout from [fromNs] to [toNs], as its gap record, or an `end` record's open gap, gives it. */
    @Synchronized
    fun addDropout(fromNs: Long, toNs: Long) {
        closedDropouts += TimelineGap(fromNs, maxOf(fromNs, toNs))
    }

    /** Notes that [stream] has delivered nothing since [fromNs], its last frame, and is not yet recorded as a gap. */
    @Synchronized
    fun openDropout(stream: String, fromNs: Long) {
        openDropouts.putIfAbsent(stream, fromNs)
    }

    /** Notes that [stream]'s dropout, if it had one open, has been recorded as a gap, which says where it is. */
    @Synchronized
    fun closeDropout(stream: String) {
        openDropouts.remove(stream)
    }

    /** Notes that [stream], if it had a dropout open, delivered again at [atNs], which ends it there. */
    @Synchronized
    fun endDropout(stream: String, atNs: Long) {
        openDropouts.remove(stream)?.let { closedDropouts += TimelineGap(it, maxOf(it, atNs)) }
    }

    /** Notes that no stream is in a dropout still open: the segment has ended, or started. */
    @Synchronized
    fun closeAllDropouts() {
        openDropouts.clear()
    }

    /**
     * The stretches in which some stream delivered nothing because the connection or the stream was
     * lost, oldest first and merged where they overlap, as a disconnection opens one for each stream at
     * once. A dropout not yet recorded as a gap, which is recorded only when its stream resumes, is
     * taken to run to [openUntilNs]: now, for the running segment, or its last line for any other.
     */
    @Synchronized
    fun dropouts(openUntilNs: Long): List<TimelineGap> =
        mergeGaps(closedDropouts + openDropouts.values.map { TimelineGap(it, maxOf(it, openUntilNs)) })

    /** Notes where a line received at [monoNs] starts, if a step has passed since the last note. */
    @Synchronized
    fun addLine(offset: Long, monoNs: Long) {
        if (count > 0 && monoNs < times[count - 1] + stepNs) return
        if (count == times.size) {
            times = times.copyOf(count * 2)
            offsets = offsets.copyOf(count * 2)
        }
        times[count] = monoNs
        offsets[count] = offset
        count++
    }

    /**
     * Notes the state as of [monoNs], the time of the line that changed it, if it differs from the
     * last one noted; lines and states are noted in the order of the file. Each stream's frames are
     * stamped on arrival and wait in a buffer of their own before they are written
     * ([com.benwrk.jabjotjai.capture.PolarH10Link]), so a line can follow a mark stamped later than
     * itself. Its state is then noted at the mark rather than before it: a reader starting at the
     * mark, from the state just before it, would otherwise count the line twice, once in that state
     * and again when it reads the line.
     */
    @Synchronized
    fun addState(monoNs: Long, state: CaptureStateAt) {
        if (states.lastOrNull() == state) return
        if (states.size == stateTimes.size) stateTimes = stateTimes.copyOf(states.size * 2)
        var at = monoNs
        // Never before a mark the line comes after in the file.
        if (count > 0) at = maxOf(at, times[count - 1])
        // Kept in order for the search, even if a line's receive time is a little before the last.
        if (states.isNotEmpty()) at = maxOf(at, stateTimes[states.size - 1])
        stateTimes[states.size] = at
        states.add(state)
    }

    /** A noted line: when it was received, and where it starts in the file. */
    data class Mark(val monoNs: Long, val offset: Long)

    /**
     * The last noted line received at or before [monoNs], so reading from it covers [monoNs]; null
     * if there is none, in which case read from the start of the file. To start a model there, give
     * it the state from just before the mark, `stateAt(mark.monoNs - 1)`: the mark's own line, and
     * everything after it, is read again.
     */
    @Synchronized
    fun markAtOrBefore(monoNs: Long): Mark? {
        val i = lastAtOrBefore(times, count, monoNs)
        return if (i < 0) null else Mark(times[i], offsets[i])
    }

    /** The state as it stood at [monoNs]: the last one noted at or before it. */
    @Synchronized
    fun stateAt(monoNs: Long): CaptureStateAt {
        val i = lastAtOrBefore(stateTimes, states.size, monoNs)
        return if (i < 0) CaptureStateAt.INITIAL else states[i]
    }

    private fun lastAtOrBefore(sorted: LongArray, size: Int, value: Long): Int {
        var low = 0
        var high = size - 1
        var found = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (sorted[middle] <= value) {
                found = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return found
    }

    companion object {
        /** One noted line a second: about 30,000 for an 8-hour segment. */
        const val STEP_NS: Long = 1_000_000_000L
    }
}
