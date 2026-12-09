package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.DropoutState
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.FrameHole
import com.benwrk.jabjotjai.raw.FrameHoles
import com.benwrk.jabjotjai.raw.FrameStamps
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.MISSING_AFTER_NS
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RecordType
import com.benwrk.jabjotjai.raw.StreamDropout
import com.benwrk.jabjotjai.raw.frameStampsOf
import com.benwrk.jabjotjai.raw.monoNsOf
import com.benwrk.jabjotjai.recordings.Dropouts
import java.util.Locale

/**
 * One channel's samples, oldest first: sensor timestamps and values as the file holds them, but for a
 * frame after a hole, whose samples are placed as they were taken ([FrameHoles.retimed]).
 */
class TraceSnapshot(val tNs: LongArray, val values: IntArray) {
    val size: Int get() = tNs.size

    companion object {
        val EMPTY = TraceSnapshot(LongArray(0), IntArray(0))
    }
}

/** When the latest frame of a stream was received, and the sensor time of its last sample. */
data class FrameTiming(val lastSampleTNs: Long, val receivedMonoNs: Long)

/** A gap in a waveform stream, a dropout or a hole, from its last sample before to its first after, on the sensor's clock. */
data class SensorGap(val fromTNs: Long, val toTNs: Long)

/**
 * The latest heart-rate record, as the sensor reported it, with the last RR interval reported by
 * then: its own last, or, where it carried none, the last of a record less than [HR_STALE_NS] before
 * it with no heart-rate gap, disconnection or record without skin contact between.
 */
data class HeartRate(val bpm: Int, val lastRrMs: Int?, val contact: Boolean?, val receivedMonoNs: Long) {
    /**
     * The heart rate the readouts show: none while the sensor reports no skin contact, when what it
     * counts as beats is not the heart's (decision `0072`). A sensor that does not report contact
     * shows its own.
     */
    val bpmToShow: Int? get() = bpm.takeUnless { contact == false }

    /** The last RR interval the readouts show, left out as [bpmToShow] is. */
    val lastRrMsToShow: Int? get() = lastRrMs.takeUnless { contact == false }
}

/** An RR interval of [rrMs], the last of a heart-rate record received at [receivedMonoNs]. */
private data class LastRr(val rrMs: Int, val receivedMonoNs: Long)

/** Everything the monitor screen shows, as of the last line read. */
data class MonitorSnapshot(
    val header: HeaderRecord?,
    val ecg: TraceSnapshot,
    val accX: TraceSnapshot,
    val accY: TraceSnapshot,
    val accZ: TraceSnapshot,
    val ecgTiming: FrameTiming?,
    val accTiming: FrameTiming?,
    /** The gaps that reach into the ECG and accelerometer samples kept (see [SensorGaps]). */
    val ecgGaps: List<SensorGap> = emptyList(),
    val accGaps: List<SensorGap> = emptyList(),
    /**
     * When the latest ECG, accelerometer or heart-rate frame was received, on the device's monotonic
     * clock; null while none has been.
     */
    val lastFrameMonoNs: Long? = null,
    /**
     * When each stream's latest frame was received in the segment being read, on the device's
     * monotonic clock; a stream that has delivered none since its header is not in it.
     */
    val streamFramesMonoNs: Map<String, Long> = emptyMap(),
    val heartRate: HeartRate?,
    /**
     * When the sensor began reporting no skin contact, on the device's monotonic clock: the arrival of
     * the first of the heart-rate records in a row, up to the latest, that report none. Null while the
     * latest reports contact or does not report it at all, and before any has been read. Only
     * heart-rate records carry contact, so a dropout does not end the stretch (decision `0072`).
     * Counted from where reading started.
     */
    val noContactSinceMonoNs: Long? = null,
    val batteryPercentage: Int?,
    /** The last connection event seen: one of [RawEvents.CONNECTING], `CONNECTED`, `DISCONNECTED`. */
    val connection: String?,
    /**
     * The recording's dropouts up to the last line read, one still going on included (decision
     * `0064`): its earlier segments' too, as far as they are known to the reader (see
     * [CaptureStateAt.dropoutCount]).
     */
    val dropouts: Int,
    /** The time lost to the dropouts that have ended, from where reading started (see [dropoutsLostNs]). */
    val dropoutsEndedLostNs: Long = 0,
    /** When the dropout going on began, on the device's monotonic clock; null while none is. */
    val dropoutSinceNs: Long? = null,
    /**
     * Where counting the segment's own dropouts stands as of the last line read, from which a wait for
     * a stream's first frame that has lasted [MISSING_AFTER_NS] since is counted too (see [dropoutsAt]).
     */
    val dropoutState: DropoutState = DropoutState(),
    /**
     * Where the segment being read ends, for one no longer being written: its last line, on the clock its
     * lines were read on. Null for one still being written, as the live reading always is. A wait for a
     * stream's first frame counts no further than this (see [dropoutsAt]): the segment ended there.
     */
    val segmentEndNs: Long? = null,
    /** Whether the device's Bluetooth is off, by the last [RawEvents.BLE_POWER] seen; nothing can be received until it is on. */
    val bluetoothOff: Boolean = false,
    /** When to signal the sensor's recent beats, on the device's monotonic clock, oldest first (see [BeatSchedule]). */
    val beats: List<Long>,
    /** Heart rate as the sensor reported it, the whole recording, for the heart-rate rows. */
    val heartRateTrend: TrendSnapshot,
    /** Each RR interval in ms, at the time it ended (see [rrEndTimes]), for the RR rows. */
    val rrTrend: TrendSnapshot,
    /**
     * The lines read that were not records this build could read, as storage could leave one damaged:
     * reported, as `docs/raw-format.md` asks of a reader, and otherwise passed over. A line of a record
     * type this build does not know is not one, since the format has readers pass over those.
     */
    val malformedLines: Int,
    val ended: Boolean,
) {
    companion object {
        val EMPTY = MonitorSnapshot(
            header = null,
            ecg = TraceSnapshot.EMPTY,
            accX = TraceSnapshot.EMPTY,
            accY = TraceSnapshot.EMPTY,
            accZ = TraceSnapshot.EMPTY,
            ecgTiming = null,
            accTiming = null,
            heartRate = null,
            batteryPercentage = null,
            connection = null,
            dropouts = 0,
            beats = emptyList(),
            heartRateTrend = TrendSnapshot.EMPTY,
            rrTrend = TrendSnapshot.EMPTY,
            malformedLines = 0,
            ended = false,
        )
    }
}

/**
 * Folds the lines of a raw file into what the monitor shows. It keeps only the last [keepNs] of
 * each waveform, by sensor time, and derives nothing from the samples. Beats are the sensor's own,
 * from its heart-rate records.
 *
 * Not thread-safe: one reader feeds it.
 */
class MonitorModel(private val keepNs: Long = DEFAULT_KEEP_NS) {

    private val beats = BeatSchedule()
    private val ecgArrival = ArrivalDelay()
    private val accArrival = ArrivalDelay()
    private val heartRateTrend = TrendSeries()
    private val rrTrend = TrendSeries()
    private val ecg = SampleSeries()
    private val accX = SampleSeries()
    private val accY = SampleSeries()
    private val accZ = SampleSeries()
    private val ecgGaps = SensorGaps()
    private val accGaps = SensorGaps()

    private var header: HeaderRecord? = null
    private var ecgTiming: FrameTiming? = null
    private var accTiming: FrameTiming? = null
    private var lastFrameMonoNs: Long? = null
    private val streamFramesMonoNs = LinkedHashMap<String, Long>()
    private var heartRate: HeartRate? = null
    private var noContactSinceMonoNs: Long? = null
    private var segmentEndNs: Long? = null

    /**
     * The last RR interval the sensor reported, kept for the heart-rate records that bring none. The
     * sensor sends a record about once a second whatever the rhythm, each with the intervals that
     * ended since the one before (decisions `0009` and `0028`), so below 60 bpm some records carry
     * none, though no beat was lost. Forgotten at a heart-rate gap, a disconnection or a record
     * without skin contact, after which an interval from before would not be the last one.
     */
    private var lastRr: LastRr? = null
    private val captureState = CaptureStateTracker(onStreamBack = { streamBack(it) })
    private var malformedLines = 0
    private var ended = false

    /** For a reader that starts near the end of the file, after the header line. */
    fun setHeader(header: HeaderRecord) {
        this.header = header
    }

    /**
     * For a reader that starts part-way through the file: the connection, battery and dropouts
     * as they stood there, from what was read before it (see [CaptureTimeline]).
     */
    fun startFrom(state: CaptureStateAt) {
        captureState.startFrom(state)
    }

    /**
     * For a reader of a segment no longer being written, its last line, [endNs]; null for one still being
     * written. Set for each segment read, as reading crosses from one into the next (see
     * [MonitorSnapshot.segmentEndNs]).
     */
    fun segmentEndsAt(endNs: Long?) {
        segmentEndNs = endNs
    }

    /**
     * Takes [line] in. [shiftNs] is how far its segment's times were moved onto the clock it is read on,
     * as [earlierLines] moves every record's ([clockShiftNs]); a line that does not decode, whose time
     * only its text holds, as written, is moved by it here, so that its frame counts on the clock every
     * other line does. Counted on its own clock, one in a segment moved by an hour was a dropout of an
     * hour (decision `0127`).
     */
    fun accept(line: RawLine, shiftNs: Long = 0L) {
        when (line) {
            is RawLine.Unknown, is RawLine.Retired -> Unit
            is RawLine.Malformed -> {
                malformedLines++
                // A waveform frame that does not decode still counts as its stream's, by what its
                // text tells, as every reader takes it (see [SegmentIndex.accept]); nothing of it is drawn.
                val stream = waveformOf(RecordType.of(line.text))
                val monoNs = monoNsOf(line.text)
                if (stream != null && monoNs != null) captureState.frame(stream, monoNs + shiftNs, frameStampsOf(line.text))
            }
            is RawLine.Record -> accept(line.record)
        }
    }

    private fun accept(record: RawRecord) {
        // Found by the period the count knows before the frame, as the count finds it.
        val hole = holeBefore(record)
        // The state and the history by the rules kept once for this segment's lines and earlier ones'.
        captureState.accept(record)
        acceptTrends(record, shiftNs = 0)
        when (record) {
            is HeaderRecord -> {
                header = record
                streamFramesMonoNs.clear()
                startWavesAfresh()
            }
            is EcgRecord -> {
                received(RawStreams.ECG, record.monoNs)
                hole?.let { ecgGaps.add(SensorGap(it.fromTNs, it.toTNs)) }
                ecg.append(hole?.let { FrameHoles.retimed(record.tNs, it) } ?: record.tNs, record.uV, keepNs)
                record.tNs.lastOrNull()?.let {
                    ecgTiming = ecgArrival.timing(ecgTiming, it, record.monoNs)
                    ecgGaps.trim(it, keepNs)
                }
            }

            is AccRecord -> {
                received(RawStreams.ACC, record.monoNs)
                hole?.let { accGaps.add(SensorGap(it.fromTNs, it.toTNs)) }
                val tNs = hole?.let { FrameHoles.retimed(record.tNs, it) } ?: record.tNs
                accX.append(tNs, record.xMg, keepNs)
                accY.append(tNs, record.yMg, keepNs)
                accZ.append(tNs, record.zMg, keepNs)
                record.tNs.lastOrNull()?.let {
                    accTiming = accArrival.timing(accTiming, it, record.monoNs)
                    accGaps.trim(it, keepNs)
                }
            }

            is HrRecord -> {
                received(RawStreams.HR, record.monoNs)
                noContactSinceMonoNs = if (record.withContact) null else noContactSinceMonoNs ?: record.monoNs
                record.rrMs.lastOrNull()?.let { lastRr = LastRr(it, record.monoNs) }
                heartRate = HeartRate(
                    bpm = record.bpm,
                    lastRrMs = lastRr?.takeIf { record.monoNs - it.receivedMonoNs < HR_STALE_NS }?.rrMs,
                    contact = record.contact.takeIf { record.contactSupported },
                    receivedMonoNs = record.monoNs,
                )
                if (record.withContact) {
                    // The 1/1024 s values as sent, rather than the SDK's rounded milliseconds.
                    if (record.rrAvailable) beats.accept(record.monoNs, record.rr1024.map { it * NS_PER_SECOND / 1024 })
                } else {
                    // What the sensor counts as beats without skin contact is not the heart's
                    // (decision `0072`): no beat is signalled, and the first record with contact
                    // again starts the beats and the last interval afresh, as after a gap.
                    beats.restart()
                    lastRr = null
                }
            }

            is EventRecord -> when (record.event) {
                RawEvents.DISCONNECTED -> {
                    beats.restart()
                    lastRr = null
                }

                else -> Unit
            }

            is EndRecord -> ended = true
        }
    }

    /**
     * A stream back from [dropout], as the frame that brings it back is read and before that frame is
     * taken in: a heart-rate dropout restarts the beats and forgets the last RR interval, as a
     * disconnection does, and breaks the history; an ECG or accelerometer dropout is a gap in its
     * waveform, and its frames from here on are placed on the device's clock by their own delays alone
     * (decision `0130`). The sensor may have shut down during the dropout and its clock started again
     * from its default, and a sensor that had been on for less time than it then took to send again
     * starts its new run later than the old one had got to (`docs/raw-format.md`, "Three clocks"): its
     * times run on across the dropout, so nothing else tells the new run, and placed by the old run's
     * least delay the sweep's cursor stood ahead of the newest sample, by as long as the sensor had been
     * on. The old run's samples stay, drawn where their times put them.
     */
    private fun streamBack(dropout: StreamDropout) {
        when (dropout.stream) {
            RawStreams.HR -> {
                beats.restart()
                lastRr = null
            }

            RawStreams.ECG -> {
                ecgGaps.add(dropout)
                ecgArrival.clear()
            }

            RawStreams.ACC -> {
                accGaps.add(dropout)
                accArrival.clear()
            }
        }
        breakTrendsAt(dropout, shiftNs = 0)
    }

    /**
     * At a segment's header: its waveforms, their recorded gaps and their timing start with none, as at
     * live, where the monitor reads only the running segment's file. The past reads on from one segment
     * into the next across an interruption, and the sensor's clock runs on across a short one unless the
     * sensor shut down (`docs/raw-format.md`, "Three clocks"), so the earlier segment's last samples
     * stayed. For up to 16 s after a short interruption the automatic gain then judged samples the live
     * reading never had, and a moment was drawn at another gain at live than played back (decisions
     * `0107` and `0114`).
     */
    private fun startWavesAfresh() {
        for (series in listOf(ecg, accX, accY, accZ)) series.clear()
        ecgGaps.clear()
        accGaps.clear()
        ecgTiming = null
        accTiming = null
        ecgArrival.clear()
        accArrival.clear()
    }

    /**
     * The hole before [record], an ECG or accelerometer frame that follows whole frames its stream lost
     * while connected (decision `0126`), by its stream's period as the count knew it before the frame;
     * null for any other record or a frame that follows none. Its samples are drawn as taken, contiguous
     * up to its own timestamp ([FrameHoles.retimed]), not spread back over the hole as the SDK stamped
     * them, and the hole as a gap, as a dropout's is.
     */
    private fun holeBefore(record: RawRecord): FrameHole? {
        val (stream, tNs) = when (record) {
            is EcgRecord -> RawStreams.ECG to record.tNs
            is AccRecord -> RawStreams.ACC to record.tNs
            else -> return null
        }
        return FrameHoles.holeBefore(FrameStamps.of(tNs), captureState.state.dropouts.periodsNs[stream])
    }

    /** Each stream's frames are written in order, but one stream's can be written after another's later ones. */
    private fun received(stream: String, monoNs: Long) {
        lastFrameMonoNs = maxOf(monoNs, lastFrameMonoNs ?: monoNs)
        streamFramesMonoNs[stream] = monoNs
    }

    /**
     * Takes [line] from a segment this one continues into the heart-rate and RR history only, its
     * times moved by [shiftNs] onto this segment's clock (see [clockShiftNs]): nothing else of an
     * earlier segment is shown. Its disconnections break the history, as this segment's do, and so do
     * its heart-rate dropouts, which its reader finds ([acceptEarlierDropout]).
     */
    fun acceptEarlier(line: RawLine, shiftNs: Long) {
        (line as? RawLine.Record)?.record?.let { acceptTrends(it, shiftNs) }
    }

    /**
     * A stream of a segment this one continues back from [dropout], as that segment's [SegmentIndex] finds
     * it, before the frame that brought it back is taken in ([acceptEarlier]), its times moved by
     * [shiftNs]: a heart-rate dropout breaks the history, as this segment's do.
     */
    fun acceptEarlierDropout(dropout: StreamDropout, shiftNs: Long) = breakTrendsAt(dropout, shiftNs)

    /**
     * Takes [record]'s effect on the heart-rate and RR history, its times moved by [shiftNs]: a heart
     * rate adds to it, and a disconnection breaks it, as a heart-rate dropout does ([breakTrendsAt]). The
     * one place these rules are kept, for this segment's lines and for those of the segments it continues.
     */
    private fun acceptTrends(record: RawRecord, shiftNs: Long) {
        when (record) {
            is HrRecord -> appendTrends(record, shiftNs)
            is EventRecord -> if (record.event == RawEvents.DISCONNECTED) breakTrends(record.monoNs + shiftNs)
            else -> Unit
        }
    }

    /** Breaks the heart-rate and RR history where heart rate went out in [dropout], its times moved by [shiftNs]. */
    private fun breakTrendsAt(dropout: StreamDropout, shiftNs: Long) {
        if (dropout.stream == RawStreams.HR) breakTrends(dropout.fromMonoNs + shiftNs)
    }

    /** Ends an earlier segment at [atNs]: the interruption until the next one is a break, never joined. */
    fun endEarlier(atNs: Long) = breakTrends(atNs)

    private fun appendTrends(record: HrRecord, shiftNs: Long) {
        if (record.bpm > 0) heartRateTrend.append(record.monoNs + shiftNs, record.bpm, record.withContact)
        if (record.rrAvailable) {
            val ends = rrEndTimes(record.monoNs + shiftNs, record.rrMs)
            record.rrMs.forEachIndexed { i, rr -> rrTrend.append(ends[i], rr, record.withContact) }
        }
    }

    private fun breakTrends(atNs: Long) {
        heartRateTrend.breakAt(atNs)
        rrTrend.breakAt(atNs)
    }

    fun snapshot(): MonitorSnapshot = MonitorSnapshot(
        header = header,
        ecg = ecg.snapshot(),
        accX = accX.snapshot(),
        accY = accY.snapshot(),
        accZ = accZ.snapshot(),
        ecgTiming = ecgTiming,
        accTiming = accTiming,
        ecgGaps = ecgGaps.snapshot(),
        accGaps = accGaps.snapshot(),
        lastFrameMonoNs = lastFrameMonoNs,
        streamFramesMonoNs = streamFramesMonoNs.toMap(),
        heartRate = heartRate,
        noContactSinceMonoNs = noContactSinceMonoNs,
        batteryPercentage = captureState.state.batteryPercentage,
        connection = captureState.state.connection,
        dropouts = captureState.state.dropoutCount,
        dropoutsEndedLostNs = captureState.dropoutsEndedLostNs,
        dropoutSinceNs = captureState.dropoutSinceNs,
        dropoutState = captureState.state.dropouts,
        segmentEndNs = segmentEndNs,
        bluetoothOff = captureState.state.bluetoothOff,
        beats = beats.recent().asList(),
        heartRateTrend = heartRateTrend.snapshot(),
        rrTrend = rrTrend.snapshot(),
        malformedLines = malformedLines,
        ended = ended,
    )

    companion object {
        /** Forty seconds: a sweep 250 mm wide, a large tablet's, at the slowest speed, 6.25 mm/s. */
        const val DEFAULT_KEEP_NS: Long = 40_000_000_000L

        private const val NS_PER_SECOND = 1_000_000_000L
    }
}

/**
 * Whether the sensor had skin contact when it sent this record. One that does not report contact at
 * all is taken to have it, so its values are shown and drawn as before (decision `0072`).
 */
private val HrRecord.withContact: Boolean get() = contact || !contactSupported

/** A heart rate older than this is shown as no value rather than as a current reading. */
const val HR_STALE_NS: Long = 5_000_000_000L

/** The heart rate to show at [nowMonoNs]: the latest report, or null once it is [HR_STALE_NS] old. */
fun MonitorSnapshot.currentHeartRate(nowMonoNs: Long): HeartRate? =
    heartRate?.takeIf { nowMonoNs - it.receivedMonoNs < HR_STALE_NS }

/**
 * The recording's dropouts by [nowMonoNs]: [MonitorSnapshot.dropouts], as of the last line read, and
 * one more if a wait for a stream's first frame has lasted [MISSING_AFTER_NS] since, which the next
 * line read would count (decision `0078`). So the count moves at the minute even while the sensor sends
 * nothing and nothing is written, and the past reads the same at a moment between two lines.
 *
 * A segment no longer being written counts only to its last line ([MonitorSnapshot.segmentEndNs]), so
 * that in the past, over the interruption after a segment that ended within a minute of its start, a
 * wait it never finished is not counted; the running segment counts to [nowMonoNs].
 */
fun MonitorSnapshot.dropoutsAt(nowMonoNs: Long): Int = dropouts + (dropoutState.countAt(withinSegment(nowMonoNs)) - dropoutState.count)

/**
 * The time the dropouts read so far lost by [nowMonoNs], one still going on counted up to then, as is
 * a wait for a stream's first frame that has lasted [MISSING_AFTER_NS] by then, from the segment's start;
 * to the last line of a segment no longer being written, as [dropoutsAt] counts.
 */
fun MonitorSnapshot.dropoutsLostNs(nowMonoNs: Long): Long {
    val atNs = withinSegment(nowMonoNs)
    return dropoutsEndedLostNs + (dropoutGoingOnSince(atNs)?.let { (atNs - it).coerceAtLeast(0L) } ?: 0L)
}

/** Whether a dropout is going on at [nowMonoNs], so that the time [dropoutsLostNs] gives counts up as it is watched. */
fun MonitorSnapshot.dropoutGoingOnAt(nowMonoNs: Long): Boolean = dropoutGoingOnSince(withinSegment(nowMonoNs)) != null

/** When the dropout going on at [atNs] began, one recorded or a wait for a stream's first frame that has lasted [MISSING_AFTER_NS]; null while none is. */
private fun MonitorSnapshot.dropoutGoingOnSince(atNs: Long): Long? {
    val waitedSince = dropoutState.startNs?.takeIf { dropoutState.waitedOutAt(atNs).isNotEmpty() }
    return listOfNotNull(dropoutSinceNs, waitedSince).minOrNull()
}

/** [atNs], or the segment's last line if it is no longer being written and ended before then. */
private fun MonitorSnapshot.withinSegment(atNs: Long): Long = segmentEndNs?.let { minOf(atNs, it) } ?: atNs

/**
 * This reading of a segment with [earlier], what the recording's segments before it lost to
 * dropouts, added in, so its count is the whole recording's (decision `0064`); as it is while
 * [earlier] is not yet known.
 */
fun MonitorSnapshot.after(earlier: Dropouts?): MonitorSnapshot =
    if (earlier == null) this else copy(dropouts = dropouts + earlier.count, dropoutsEndedLostNs = dropoutsEndedLostNs + earlier.lostNs)

/**
 * Whether the segment still waits for its sensor: no ECG, accelerometer or heart-rate frame has been
 * received since it started. Told by the frames rather than the connection, so a sensor that is
 * connected and sends nothing is not taken for one that is recorded (decision `0052`).
 */
val MonitorSnapshot.waitingForSensor: Boolean get() = lastFrameMonoNs == null

/** A growable window of samples, oldest first, trimmed by sensor time. */
internal class SampleSeries(initialCapacity: Int = 1024) {

    private var tNs = LongArray(initialCapacity)
    private var values = IntArray(initialCapacity)
    private var start = 0
    private var end = 0

    val size: Int get() = end - start

    /**
     * Appends a frame and drops samples more than [keepNs] older than the newest. A frame that
     * starts before the newest sample already held means the sensor clock went back, so the old
     * samples are dropped rather than drawn out of order.
     */
    fun append(frameTNs: List<Long>, frameValues: List<Int>, keepNs: Long) {
        if (frameTNs.isEmpty()) return
        if (size > 0 && frameTNs.first() < tNs[end - 1]) clear()
        ensureRoom(frameTNs.size)
        for (i in frameTNs.indices) {
            tNs[end] = frameTNs[i]
            values[end] = frameValues[i]
            end++
        }
        val oldest = tNs[end - 1] - keepNs
        while (start < end && tNs[start] < oldest) start++
    }

    /** Drops every sample. */
    fun clear() {
        start = 0
        end = 0
    }

    fun snapshot(): TraceSnapshot = TraceSnapshot(tNs.copyOfRange(start, end), values.copyOfRange(start, end))

    private fun ensureRoom(extra: Int) {
        if (end + extra <= tNs.size) return
        val count = end - start
        val capacity = maxOf(tNs.size, (count + extra) * 2)
        val newTNs = LongArray(capacity)
        val newValues = IntArray(capacity)
        tNs.copyInto(newTNs, 0, start, end)
        values.copyInto(newValues, 0, start, end)
        tNs = newTNs
        values = newValues
        start = 0
        end = count
    }
}

/**
 * The gaps of one waveform stream that reach into the samples kept: each the stream's dropout, or a
 * hole where it lost whole frames while connected, found from the frame after it (decision `0126`). A
 * dropout is placed once its stream is back, as the first frame after it is read, so one still under way
 * is not here.
 */
internal class SensorGaps {
    private val gaps = ArrayList<SensorGap>()

    /**
     * Keeps [dropout]'s span, if both its ends have a sensor time: not one begun before reading started,
     * after its last frame. A sensor whose clock went back, having shut down during a dropout
     * (`docs/raw-format.md`, "Three clocks"), gives a gap that ends before it starts, on two different
     * runs of its clock, which places nothing, so it is not kept.
     */
    fun add(dropout: StreamDropout) {
        val from = dropout.fromTNs ?: return
        val to = dropout.toTNs ?: return
        add(SensorGap(from, to))
    }

    /** Keeps [gap], unless it ends before it starts, which places nothing. */
    fun add(gap: SensorGap) {
        if (gap.toTNs > gap.fromTNs) gaps += gap
    }

    /**
     * After a frame whose last sample is at [newestTNs]: drops the gaps that ended more than [keepNs]
     * before it, as the samples are, and any that end after it. On one run of the sensor's clock a gap
     * ends at a sample already received, so a gap ending later is from a run before the clock went
     * back, and would otherwise be read against the new run's times.
     */
    fun trim(newestTNs: Long, keepNs: Long) {
        gaps.removeAll { it.toTNs < newestTNs - keepNs || it.toTNs > newestTNs }
    }

    fun clear() = gaps.clear()

    fun snapshot(): List<SensorGap> = gaps.toList()
}

/** [seconds] as `h:mm:ss`, in the digits 0 to 9 whatever the device's language. */
fun elapsedText(seconds: Long): String = "%d:%02d:%02d".format(Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60)

/**
 * The least delay seen, over the last [WINDOW_NS] of frames, between a stream's last sample being
 * taken and its frame arriving. Frames are only ever delayed on the way, by amounts that vary from
 * frame to frame, so the least delay is the steadiest map from the sensor's clock to the device's.
 * The sweep's cursor, anchored to each frame's own arrival, jumped by that variation at every
 * frame; anchored to this, it moves at an even pace (decision `0034`). Its reader starts it afresh at
 * each dropout of its stream (decision `0130`) and at a segment's start; not at a run of frames lost
 * while connected, through which the sensor stays connected, so it does not shut down and its clock
 * runs on (`docs/raw-format.md`, "Three clocks").
 */
internal class ArrivalDelay {
    private val received = ArrayDeque<Long>()
    private val delays = ArrayDeque<Long>()

    /** The timing to draw [lastSampleTNs] with, its frame having arrived at [receivedMonoNs]. */
    fun timing(previous: FrameTiming?, lastSampleTNs: Long, receivedMonoNs: Long): FrameTiming {
        // The sensor's clock went back, as it does when the sensor shuts down (`docs/raw-format.md`,
        // "Three clocks"): delays measured against it no longer hold.
        if (previous != null && lastSampleTNs < previous.lastSampleTNs) clear()
        received.addLast(receivedMonoNs)
        delays.addLast(receivedMonoNs - lastSampleTNs)
        while (received.first() < receivedMonoNs - WINDOW_NS) {
            received.removeFirst()
            delays.removeFirst()
        }
        return FrameTiming(lastSampleTNs, lastSampleTNs + delays.min())
    }

    /** Forgets every delay seen. */
    fun clear() {
        received.clear()
        delays.clear()
    }

    private companion object {
        /** Long enough to see a frame that came through quickly, short enough to follow clock drift. */
        const val WINDOW_NS = 30_000_000_000L
    }
}
