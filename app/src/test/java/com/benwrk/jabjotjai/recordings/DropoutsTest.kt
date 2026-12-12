package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.capture.SegmentCapture
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.monitor.mergeGaps
import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.DropoutState
import com.benwrk.jabjotjai.raw.DropoutTracker
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HOLES_JOIN_WITHIN_NS
import com.benwrk.jabjotjai.raw.HoleRun
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RECORDED_STREAMS
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.SdkStamps
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.receivedAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/** How dropouts are counted, and the time they lost (decisions `0064` and `0078`). */
class DropoutsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    /** Bluetooth switched off for 6 s, then off again at Stop (`raw-reference/README.md`). */
    private val bluetoothOffTwice = File(reference, "2.1/20261130T160236Z-f075.jsonl")

    private val hour = 3_600_000L

    private val minute = 60_000L

    private fun ecgAt(ms: Long) = Samples.ecg.copy(wallMs = ms, monoNs = ms * 1_000_000)
    private fun accAt(ms: Long) = Samples.acc.copy(wallMs = ms, monoNs = ms * 1_000_000)
    private fun hrAt(ms: Long) = Samples.hr.copy(wallMs = ms, monoNs = ms * 1_000_000)
    private fun headerAt(ms: Long) = Samples.header.copy(start = Stamp(ms, ms * 1_000_000))

    /** A segment started at 0 that wrote [records] after its header, as [dropoutsIn] counts its file. */
    private fun counted(vararg records: RawRecord): Dropouts {
        val file = File(folder.root, "20261127T230000Z-0001.jsonl")
        file.writeText((listOf(headerAt(0)) + records).joinToString("") { RawCodec.encode(it) + "\n" })
        return dropoutsIn(file)
    }
    private fun event(ms: Long, name: String, stream: String? = null) = EventRecord(wallMs = ms, monoNs = ms * 1_000_000, event = name, stream = stream)

    /**
     * Three streams went out together twice, so two dropouts, where the gap records number five. The
     * first lasted from heart rate's last frame before it to ECG's first after it; the second was open
     * at Stop, so lasted to the end record, from ECG's last frame before it, the earliest of the open
     * gaps the end record lists.
     */
    @Test
    fun eachDisconnectionIsOneDropoutHoweverManyStreamsItTook() {
        val dropouts = dropoutsIn(bluetoothOffTwice)
        val first = 301381084278980 - 301367521339193
        val second = 301408637736000 - 301397314265380
        assertEquals(Dropouts(count = 2, lostNs = first + second), dropouts)
    }

    /**
     * Read line by line as the live count reads it: the count moves at the first stream error, 23 ms
     * before the disconnection was reported, and not when the streams resume, and the second
     * dropout, still open when the recording stopped, is counted from its disconnection.
     */
    @Test
    fun theCountMovesWhenADropoutBeginsAndOneStillOpenIsCounted() {
        val tracker = DropoutTracker()
        // The state after each line, the first line's at 0.
        val after = RawReader(bluetoothOffTwice).lines().use { lines ->
            lines.asSequence().map { line ->
                // The file's `gap` records are passed over (decision `0127`).
                (line.decoded as? RawLine.Record)?.record?.let(tracker::accept)
                tracker.state
            }.toList()
        }
        // Line 258 is ECG's stream error and 260 the disconnection; heart rate, motion and ECG come back
        // on lines 285, 288 and 292, each just after its `gap` record; line 433 is the second disconnection.
        assertEquals(0, after[256].count)
        assertEquals(1, after[257].count)
        assertEquals(setOf(RawStreams.ECG), after[257].out)
        assertEquals(setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR), after[259].out)
        assertEquals(setOf(RawStreams.ECG), after[290].out)
        // With the streams' periods as learned from their frames (decision `0126`), which this does not check.
        assertEquals(
            DropoutState(
                count = 1,
                delivered = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR),
                startNs = after[0].startNs,
                periodsNs = after[291].periodsNs,
            ),
            after[291],
        )
        assertEquals(1, after[431].count)
        assertEquals(2, after[432].count)
        assertEquals(2, after.last().count)
        assertEquals(setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR), after.last().out)
    }

    /** As `LostPartsTest` found it: out of range of the sensor for four hours of eight, the app running throughout. */
    @Test
    fun fourHoursOutOfRangeAreOneDropoutOfFourHours() {
        val file = File(folder.root, "20261127T230000Z-0001.jsonl")
        val segment = SegmentCapture(RawWriter.createWithSync(file, monoNs = { 0L }, syncIntervalNs = RawWriter.DEFAULT_SYNC_INTERVAL_NS, sync = {}))
        segment.start(Samples.header.copy(segment = "20261127T230000Z-0001", start = Stamp(0, 0)))
        // Every stream delivers: one that never did would be a dropout of its own (decision `0078`).
        fun framesAt(ms: Long) {
            segment.frame(ecgAt(ms))
            segment.frame(accAt(ms))
            segment.frame(hrAt(ms))
        }
        framesAt(0)
        framesAt(2 * hour)
        segment.disconnected(event(2 * hour, RawEvents.DISCONNECTED))
        segment.event(event(6 * hour, RawEvents.CONNECTED))
        framesAt(6 * hour)
        framesAt(8 * hour)
        segment.end(Stamp(8 * hour, 8 * hour * 1_000_000), "user_stop")
        assertEquals(Dropouts(count = 1, lostNs = 4 * hour * 1_000_000), dropoutsIn(file))
    }

    /**
     * The wait for a stream's first frame counts in full once it has lasted a minute, and not at all
     * under it (decision `0078`). In the recordings kept, a normal start's first ECG came at a median of
     * 6.4 s and at most 25 s. The wait used to count only after a resume, and however short.
     */
    @Test
    fun aWaitForAStreamsFirstFrameIsADropoutFromTheStartOnceItHasLastedAMinute() {
        assertEquals("under a minute", Dropouts.NONE, counted(hrAt(5_000), accAt(6_000), ecgAt(minute - 1), ecgAt(2 * minute)))
        assertEquals(
            "ECG after a minute and 10 s, heart rate and motion within seconds",
            Dropouts(count = 1, lostNs = (minute + 10_000) * 1_000_000),
            counted(hrAt(5_000), accAt(6_000), ecgAt(minute + 10_000), ecgAt(2 * minute)),
        )
    }

    /** A sensor asleep at Start: every stream waited for, together, one dropout as long as the wait. */
    @Test
    fun aSensorThatSendsNothingForTwoMinutesIsOneDropoutOfTwoMinutes() {
        assertEquals(
            Dropouts(count = 1, lostNs = 2 * minute * 1_000_000),
            counted(event(1_000, RawEvents.CONNECTING), hrAt(2 * minute), accAt(2 * minute), ecgAt(2 * minute), ecgAt(3 * minute)),
        )
    }

    /**
     * ECG unavailable from a segment's start while heart rate goes on is a dropout of ECG from the start
     * to the end; it used to be no dropout at all, since no dropout opens for a stream that never delivered.
     * A disconnection while it lasts is part of the same dropout, as streams out together are.
     */
    @Test
    fun aStreamThatNeverDeliversWhileAnotherDoesIsADropoutToTheEnd() {
        val records = (0..10).flatMap { listOf(hrAt(it * minute + 1_000), accAt(it * minute + 1_000)) }
        val endMs = 10 * minute + 2_000
        assertEquals(Dropouts(count = 1, lostNs = endMs * 1_000_000), counted(*records.toTypedArray(), endAt(endMs)))
    }

    private fun endAt(ms: Long) = EndRecord(wallMs = ms, monoNs = ms * 1_000_000, reason = "user_stop")

    /**
     * The count moves at the minute, between two lines as at one, so a screen showing a sensor that has
     * sent nothing counts it then, not at whatever line comes next.
     */
    @Test
    fun aWaitIsCountedAtItsMinuteBeforeTheNextLine() {
        val tracker = DropoutTracker()
        tracker.accept(headerAt(0))
        tracker.accept(event(1_000, RawEvents.CONNECTING))
        assertEquals(0, tracker.state.countAt((minute - 1) * 1_000_000))
        assertEquals(1, tracker.state.countAt(minute * 1_000_000))
        assertEquals(90_000_000_000L, tracker.lostNs(untilNs = 90_000_000_000L))
        assertEquals("not yet counted by a line", 0, tracker.state.count)
        assertTrue(tracker.accept(hrAt(minute + 5_000)))
        assertEquals(1, tracker.state.count)
        // Heart rate is back; ECG and motion are still waited for, in the same dropout.
        assertEquals(setOf(RawStreams.ECG, RawStreams.ACC), tracker.state.out)
        assertEquals(1, tracker.state.countAt(5 * minute * 1_000_000))
    }

    /** A silence that ends by itself is not time not recorded (decisions `0028` and `0078`). */
    @Test
    fun aSilenceThatEndsByItselfIsNoDropout() {
        assertEquals(
            Dropouts.NONE,
            counted(
                hrAt(1_000),
                accAt(1_000),
                ecgAt(1_000),
                EventRecord(wallMs = 11_000, monoNs = 11_000_000_000, event = RawEvents.STREAM_SILENT, stream = RawStreams.ECG, sinceMonoNs = 1_000_000_000),
                hrAt(30_000),
                accAt(30_000),
                EventRecord(wallMs = 31_000, monoNs = 31_000_000_000, event = RawEvents.STREAM_HEARD, stream = RawStreams.ECG),
                ecgAt(31_000),
            ),
        )
    }

    @Test
    fun aStreamThatFailsAloneIsADropoutAndOneThatNeverDeliveredIsNot() {
        val tracker = DropoutTracker()
        tracker.accept(hrAt(0))
        // ECG never delivered in this segment: nothing of it was lost, as no dropout opens for it.
        assertFalse(tracker.accept(event(1, RawEvents.STREAM_ERROR, RawStreams.ECG)))
        tracker.accept(ecgAt(2))
        assertTrue(tracker.accept(event(3, RawEvents.STREAM_ERROR, RawStreams.ECG)))
        tracker.accept(hrAt(4))
        tracker.accept(ecgAt(9))
        // ECG's period, learned from its one frame, by which a hole before its next would be told (decision `0126`).
        assertEquals(DropoutState(count = 1, delivered = setOf(RawStreams.HR, RawStreams.ECG), periodsNs = mapOf(RawStreams.ECG to 7_692_307L)), tracker.state)
        assertEquals(7_000_000L, tracker.lostNs(untilNs = 100_000_000))
    }

    /**
     * A part of a real recording in which ECG lost one frame and the accelerometer 10 and then 1 while
     * the sensor stayed connected, nothing in the file marking it (`raw-reference/README.md`).
     */
    private val lostFrames = File(reference, "lost-frames/1.2/20261128T121407Z-ea1f.jsonl")

    /**
     * The part's three holes lie within 1.61 s of one another on the sensor's clock: one run, one
     * dropout (decision `0126`), from the accelerometer's last sample before its first hole to its first
     * after its last, where the count used to count none. The part also starts 22 minutes after its
     * header, which a reader takes for a wait for the sensor, the other dropout.
     */
    @Test
    fun wholeFramesLostWhileConnectedAreOneDropoutWithTheTimeTheyLost() {
        // Up to the line before the first hole's frame: the wait alone.
        val beforeTheHoles = File(folder.root, lostFrames.name).apply { writeText(lostFrames.readLines().take(45).joinToString("") { it + "\n" }) }
        val waited = dropoutsIn(beforeTheHoles)
        assertEquals(1, waited.count)
        val all = dropoutsIn(lostFrames)
        assertEquals(2, all.count)
        // The accelerometer's last stamp before line 46, 599,623,520,736,411,520 ns, to line 60's first
        // sample placed back from its own timestamp at its period, 599,623,524,329,716,480 ns: worked out
        // from the file's stamps apart from this code, in `double`, so to within a few hundred ns.
        assertEquals(3_593_304_960.0, (all.lostNs - waited.lostNs).toDouble(), 1_000.0)
    }

    /** ECG frames at about 130 Hz, stamped as the SDK stamps them, frame [lost] never reaching it, each received 1 s after its last sample. */
    private fun ecgFrames(
        vararg lost: Int,
    ): List<EcgRecord> = SdkStamps.stream(sensorStart, ecgPeriodNs, count = 73, rateHz = 130, frames = 16, lost = lost.toSet())
        .map { tNs -> EcgRecord(wallMs = 0, monoNs = tNs.last() - sensorStart + 1_000_000_000, tNs = tNs, uV = List(tNs.size) { 0 }) }

    private val sensorStart = 599_623_520_000_000_000L

    private val ecgPeriodNs = 7_689_950L

    /**
     * Holes more than [HOLES_JOIN_WITHIN_NS] apart on the sensor's clock, whose frames came as far apart,
     * are two runs, two dropouts, and closer ones one run: frame 3 lost, then frames 10 and 13, 3.4 s
     * after the first hole and 1.1 s apart, each frame received 1 s after its last sample. Each run lost
     * from its first hole's start to its last one's end: 74 periods, and 5 frames of 73 less 72 periods.
     * Before decision `0126` none was a dropout.
     */
    @Test
    fun holesMoreThanTwoSecondsApartAreTwoDropoutsAndCloserOnesOne() {
        val dropouts = counted(*ecgFrames(3, 10, 13).toTypedArray())
        assertEquals(2, dropouts.count)
        assertEquals((74 + 5 * 73 - 72) * ecgPeriodNs.toDouble(), dropouts.lostNs.toDouble(), 1_000.0)
        assertEquals(Dropouts.NONE, counted(*ecgFrames().toTypedArray()))
    }

    /**
     * One frame whose stamps were drawn together, as a digit changed in its first stamp by damage would
     * leave it, makes no later frame a hole: it taught a period two thirds of ECG's, and every frame after
     * it read as following one, a dropout of 30.0 s in 34.1 s of frames (found in a review of decision
     * `0126`'s counting; decision `0127`).
     */
    @Test
    fun oneFrameWithItsStampsDrawnTogetherMakesNoLaterFrameAHole() {
        val frames = SdkStamps.stream(sensorStart, ecgPeriodNs, count = 73, rateHz = 130, frames = 60)
            .map { tNs -> EcgRecord(wallMs = 0, monoNs = tNs.last() - sensorStart + 1_000_000_000, tNs = tNs, uV = List(tNs.size) { 0 }) }
            .toMutableList()
        val damaged = frames[5]
        val span = damaged.tNs.last() - damaged.tNs.first()
        frames[5] = damaged.copy(tNs = listOf(damaged.tNs.first() + span * 4 / 10) + damaged.tNs.drop(1))
        val tracker = DropoutTracker()
        tracker.accept(headerAt(0))
        frames.forEach { tracker.accept(it) }
        assertEquals(0, tracker.state.count)
        assertEquals(0L, tracker.lostNs(untilNs = frames.last().monoNs))
    }

    /**
     * Holes further apart than [HOLES_JOIN_WITHIN_NS] on the sensor's clock are still one run if the
     * frames after them came within it of each other, as frames catching up after a stall do: frames 3
     * and 10 lost, 3.4 s apart, every frame arriving 0.1 s after the one before. One dropout, from the
     * first hole's start to the second's end: 9 frames of 73 less 72 periods. In a burst of 1 December,
     * the accelerometer's hole that joined two of ECG's was found after the later of them.
     */
    @Test
    fun holesWhoseFramesCameInOneBurstAreOneDropout() {
        val burst = ecgFrames(3, 10).mapIndexed { i, frame -> frame.copy(monoNs = 1_000_000_000L + i * 100_000_000L) }
        val dropouts = counted(*burst.toTypedArray())
        assertEquals(1, dropouts.count)
        assertEquals((9 * 73 - 72) * ecgPeriodNs.toDouble(), dropouts.lostNs.toDouble(), 1_000.0)
    }

    /** A hole while a stream is out, here heart rate, is part of the dropout going on, which the heart rate at 9.5 s ends. */
    @Test
    fun aHoleWhileAStreamIsOutIsPartOfTheDropoutGoingOn() {
        val ecg = ecgFrames(5)
        val dropouts = counted(
            hrAt(500),
            *ecg.take(2).toTypedArray(),
            event(1_800, RawEvents.STREAM_ERROR, RawStreams.HR),
            *ecg.drop(2).toTypedArray(),
            hrAt(9_500),
        )
        assertEquals(1, dropouts.count)
        assertEquals(9_000_000_000L, dropouts.lostNs)
    }

    /**
     * A stream that delivers again on the same connection after its `stream_error` (decision `0080`) can
     * have its first frame spread back over the dropout by the SDK: that hole is the dropout the frame
     * ends, not one of its own.
     */
    @Test
    fun theFrameThatBringsAStreamBackIsNoHoleOfItsOwn() {
        val ecg = ecgFrames(4, 5, 6, 7)
        val (before, after) = ecg.take(4) to ecg[4]
        val dropouts = counted(*before.toTypedArray(), event(4_000, RawEvents.STREAM_ERROR, RawStreams.ECG), after)
        assertEquals(Dropouts(count = 1, lostNs = after.monoNs - before.last().monoNs), dropouts)
    }

    /**
     * A hole that joins a run later can lie before the run's first on the sensor's clock, and reach the
     * run's start back: never past the end of the dropout before it, so the time the two share is lost
     * once, and the time not recorded is as long as the timeline draws. Heart rate is out from 0.5 s to
     * 10 s; ECG's hole, its frame received at 10.54 s, begins a run placed after that; and the
     * accelerometer's, whose late frames all arrive at 10.6 s, joins it from 7.38 s on the sensor's
     * clock. It counted 11.11 s where the timeline drew 10.07 s (found in a review of decision `0126`'s
     * counting; decision `0127`).
     */
    @Test
    fun aRunReachingBackPastTheDropoutBeforeItLosesTheTimeTheyShareOnce() {
        val ecg = SdkStamps.stream(sensorStart, ecgPeriodNs, count = 73, rateHz = 130, frames = 20, lost = setOf(16))
            .map { tNs -> EcgRecord(wallMs = 0, monoNs = tNs.last() - sensorStart + 1_000_000_000, tNs = tNs, uV = List(tNs.size) { 0 }) }
        val acc = SdkStamps.stream(sensorStart, 5_000_000L, count = 36, rateHz = 200, frames = 46, lost = setOf(42, 43, 44)).map { tNs ->
            val late = tNs.last() > sensorStart + 8_000_000_000L
            val monoNs = if (late) 10_600_000_000L else tNs.last() - sensorStart + 1_000_000_000
            AccRecord(wallMs = 0, monoNs = monoNs, tNs = tNs, xMg = List(tNs.size) { 0 }, yMg = List(tNs.size) { 0 }, zMg = List(tNs.size) { 0 })
        }
        val heartRate = listOf(hrAt(500), event(1_800, RawEvents.STREAM_ERROR, RawStreams.HR), hrAt(10_000))
        // In the order received.
        val records = (ecg + acc + heartRate).sortedBy { checkNotNull(it.receivedAt()).monoNs }
        val drawn = mutableListOf<TimelineGap>()
        val tracker = DropoutTracker(onEnded = { fromNs, toNs -> drawn += TimelineGap(fromNs, toNs) })
        tracker.accept(headerAt(0))
        records.forEach { tracker.accept(it) }
        val endNs = records.maxOf { checkNotNull(it.receivedAt()).monoNs }
        assertEquals(2, tracker.state.count)
        assertEquals(mergeGaps(drawn).sumOf { it.toNs - it.fromNs }, tracker.lostNs(endNs))
        // Not vacuous: the run did reach back past heart rate's return, on the sensor's clock.
        assertTrue("${tracker.state.holes}", checkNotNull(tracker.state.holes).let { it.fromTNs + it.offsetNs } < 10_000_000_000L)
    }

    /**
     * A reader starting part-way through a file, from the state noted just before where it starts, as
     * the monitor's past reader does, counts what one reading the whole file counts, at every line of
     * the reference part: the hole is told from its frame and the stream's period in the state, and a
     * hole joins the run counted before it, on the sensor's clock. Only where a run is placed on the
     * device's clock can differ: one starting between a hole and the frame before it has not read that
     * frame, and places the run by the frame after the hole, and one starting after the dropout before
     * the run does not know when that ended ([HoleRun]).
     */
    @Test
    fun aReaderStartingAtAnyLineCountsTheHolesAsOneReadingTheWholeFile() {
        val records = RawReader(lostFrames).lines().use { lines -> lines.asSequence().map { (it.decoded as RawLine.Record).record }.toList() }
        val whole = DropoutTracker()
        val states = records.map { whole.accept(it).let { whole.state } }
        assertEquals(2, whole.state.count)
        fun DropoutState.unplaced() = copy(holes = holes?.copy(offsetNs = 0, notBeforeNs = null))
        for (start in 1 until records.size) {
            val partWay = DropoutTracker().apply { startFrom(states[start - 1]) }
            records.drop(start).forEach(partWay::accept)
            assertEquals("from line ${start + 1}", whole.state.unplaced(), partWay.state.unplaced())
        }
    }

    @Test
    fun aDisconnectionBeforeAnyFrameIsNoDropout() {
        val tracker = DropoutTracker()
        assertFalse(tracker.accept(event(1, RawEvents.DISCONNECTED)))
        assertEquals(0, tracker.state.count)
    }

    /** A stream's next frame brings it back. */
    @Test
    fun aFrameBringsItsStreamBack() {
        val tracker = DropoutTracker()
        tracker.accept(hrAt(0))
        tracker.accept(event(1_000, RawEvents.DISCONNECTED))
        assertEquals(0L, tracker.lostNs(untilNs = 0))
        assertEquals(5_000_000_000L, tracker.lostNs(untilNs = 5_000_000_000L))
        tracker.accept(hrAt(8_000))
        assertEquals(emptySet<String>(), tracker.state.out)
        assertEquals(8_000_000_000L, tracker.lostNs(untilNs = 20_000_000_000L))
        assertEquals(null, tracker.outSinceNs)
    }

    /**
     * The `dropout` records of an older schema are passed over (decision `0127`): only the events and
     * frames say where a dropout was. A record whose opening event was not there, as here, used to count
     * one dropout of its own; nothing in the 203 segments kept outside the repository had one.
     */
    @Test
    fun anOlderSchemasDropoutRecordIsPassedOver() {
        val file = File(folder.root, "20261127T230000Z-0001.jsonl")
        file.writeText(
            listOf(
                RawCodec.encode(headerAt(0)).replace("\"schema\":\"$RAW_SCHEMA\"", "\"schema\":\"3.0\""),
                RawCodec.encode(hrAt(1_000)),
                RawCodec.encode(ecgAt(1_000)),
                RawCodec.encode(accAt(1_000)),
                """{"type":"dropout","stream":"hr","reason":"disconnected","from_mono_ns":1000000000,"to_mono_ns":4000000000}""",
                RawCodec.encode(hrAt(4_000)),
                """{"type":"end","wall_ms":5000,"mono_ns":5000000000,"reason":"user_stop","open_dropouts":[{"stream":"ecg","reason":"disconnected","from_mono_ns":1000000000}]}""",
            ).joinToString("") { it + "\n" },
        )
        assertEquals("3.0", RawReader(file).header()?.schema)
        assertEquals(Dropouts.NONE, dropoutsIn(file))
    }

    @Test
    fun aReaderStartingInsideADropoutCountsOnWithoutCountingItAgain() {
        val tracker = DropoutTracker()
        tracker.startFrom(DropoutState(count = 2, delivered = setOf(RawStreams.HR, RawStreams.ECG), out = setOf(RawStreams.HR, RawStreams.ECG)))
        assertFalse(tracker.accept(event(5, RawEvents.STREAM_ERROR, RawStreams.ECG)))
        tracker.accept(hrAt(10))
        tracker.accept(ecgAt(11))
        assertEquals(2, tracker.state.count)
        assertEquals(emptySet<String>(), tracker.state.out)
        tracker.accept(event(20, RawEvents.DISCONNECTED))
        assertEquals(3, tracker.state.count)
    }

    /** It starts waiting for every stream from the header's start (decision `0078`). */
    @Test
    fun aHeaderStartsASegmentWithNoDropouts() {
        val tracker = DropoutTracker()
        tracker.accept(hrAt(0))
        tracker.accept(event(1, RawEvents.DISCONNECTED))
        assertTrue(tracker.accept(Samples.header))
        assertEquals(DropoutState(startNs = Samples.header.start.monoNs), tracker.state)
        assertEquals(RECORDED_STREAMS, tracker.state.waitingFor)
        assertFalse(tracker.accept(Samples.header))
    }

    /**
     * A segment is read once: its count is kept, and used while its file has the same length. Here the
     * kept count is altered by hand, so that using it shows.
     */
    @Test
    fun aCountIsKeptAndUsedUntilTheFileGrows() {
        val raw = File(folder.root, "20261127T090000Z-0001.jsonl")
        raw.writeText(listOf(Samples.header, hrAt(0), event(1, RawEvents.DISCONNECTED)).joinToString("") { RawCodec.encode(it) + "\n" })
        val cache = File(folder.root, "cache")
        val counts = DropoutCounts(cache)
        assertEquals(1, counts.of(raw).count)
        val kept = File(cache, "20261127T090000Z-0001.dropouts.json")
        assertTrue(kept.isFile)
        kept.writeText(kept.readText().replace("\"count\":1", "\"count\":7"))
        assertEquals(7, counts.of(raw).count)

        // Grown, as only a segment being written does: counted again.
        raw.appendText(RawCodec.encode(EndRecord(wallMs = 9, monoNs = 9_000_000, reason = "user_stop")) + "\n")
        assertEquals(1, counts.of(raw).count)
        // A kept count that cannot be read, or by older rules, is counted again too.
        kept.writeText("not a count\n")
        assertEquals(1, counts.of(raw).count)
        kept.writeText(kept.readText().replace("\"version\":${DropoutCounts.VERSION}", "\"version\":0").replace("\"count\":1", "\"count\":7"))
        assertEquals(1, counts.of(raw).count)
        assertEquals(listOf(kept.name), cache.list()?.toList())
    }

    /**
     * Counting is told to stop as it reads, as when the recording it counts for has ended or a newer
     * listing on Main counts again: it stops part-way through the file at the first look after that,
     * and keeps nothing, so no count of part of a file passes for the whole.
     */
    @Test
    fun aCountToldToStopStopsPartWayThroughItsFileAndKeepsNothing() {
        val raw = File(folder.root, "20261127T090000Z-0001.jsonl")
        // Two thousand frames, then the one dropout, past where the count is told to stop.
        val records = listOf(Samples.header) + List(2_000) { hrAt(it.toLong()) } + event(2_000, RawEvents.DISCONNECTED)
        raw.writeText(records.joinToString("") { RawCodec.encode(it) + "\n" })
        val cache = File(folder.root, "cache")
        val counts = DropoutCounts(cache)

        var looks = 0
        try {
            counts.of(raw) { looks++ < 2 }
            fail("a count told to stop read on to the end of its file")
        } catch (e: CancellationException) {
            // Expected: told no at its third look.
        }
        assertEquals("looks before stopping", 3, looks)
        assertEquals("kept of a count that stopped", emptyList<String>(), cache.list().orEmpty().toList())

        // Never told to stop, it looks more often than that on its way through, and counts the dropout.
        looks = 0
        val counted = counts.of(raw) {
            looks++
            true
        }
        assertEquals(1, counted.count)
        assertTrue("looked $looks times through the whole file", looks > 3)
    }

    /**
     * A count kept in the cache is used again only while [DropoutCounts.VERSION] is the one it was kept
     * under, so a change to how dropouts are counted that leaves the version as it was leaves every count
     * kept by the old rules standing, on Main, on a recording's page and in the bin, until the cache is
     * cleared. This pins the version together with what [dropoutsIn] finds in every reference recording,
     * so that a change to any count fails here, beside the version.
     *
     * If a count below changes because the way dropouts are counted changed on purpose, move
     * [DropoutCounts.VERSION] on, say why in its comment, and write both here. If the version moved
     * without any count here changing, a reference recording that the new rule changes belongs here.
     */
    @Test
    fun theVersionOfTheCountingRulesMovesWithWhatTheyFindInTheReferenceRecordings() {
        val counted = reference.walkTopDown()
            .filter { it.isFile && RawFiles.isRawFile(it) }
            .associate { it.relativeTo(reference).invariantSeparatorsPath to dropoutsIn(it) }
            .toSortedMap()
        assertEquals(
            4 to sortedMapOf(
                "1.0/20261127T100423Z-3cf1.jsonl" to Dropouts(count = 1, lostNs = 179_836_434_098),
                "1.1/20261127T112124Z-4b29.jsonl" to Dropouts.NONE,
                "1.2/20261127T131351Z-3af1.jsonl" to Dropouts.NONE,
                "1.2/20261127T131715Z-5794.jsonl" to Dropouts.NONE,
                "1.2/20261127T152036Z-31fd.jsonl" to Dropouts.NONE,
                "1.2/20261128T121407Z-ea1f.jsonl" to Dropouts(count = 2, lostNs = 569_068_903_377),
                "2.0/20261128T140100Z-abc8.jsonl" to Dropouts.NONE,
                "2.0/20261128T151143Z-88c6.jsonl" to Dropouts(count = 1, lostNs = 3_799_692_934_019),
                "2.1/20261130T160236Z-f075.jsonl" to Dropouts(count = 2, lostNs = 24_886_410_407),
                "3.0/20261209T012900Z-4171.jsonl" to Dropouts(count = 2, lostNs = 4_603_137_400),
                "4.0/20261209T221503Z-9008.jsonl" to Dropouts(count = 2, lostNs = 5_736_087_300),
                "4.0/20261210T092504Z-1ef0.jsonl" to Dropouts.NONE,
                "lost-frames/1.2/20261128T121407Z-ea1f.jsonl" to Dropouts(count = 2, lostNs = 1_360_170_350_662),
            ),
            DropoutCounts.VERSION to counted,
        )
    }
}
