package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.capture.SegmentCapture
import com.benwrk.jabjotjai.raw.DropoutRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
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
                (line.decoded as RawLine.Record).record.let(tracker::accept)
                tracker.state
            }.toList()
        }
        // Line 258 is ECG's stream error and 260 the disconnection; the gap records are on lines 284,
        // 287 and 291, the last ECG's; line 433 is the second disconnection.
        assertEquals(0, after[256].count)
        assertEquals(1, after[257].count)
        assertEquals(setOf(RawStreams.ECG), after[257].out)
        assertEquals(setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR), after[259].out)
        assertEquals(setOf(RawStreams.ECG), after[289].out)
        assertEquals(DropoutState(count = 1, delivered = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR), startNs = after[0].startNs), after[290])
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
        tracker.accept(DropoutRecord(RawStreams.ECG, RawEvents.STREAM_ERROR, fromMonoNs = 2_000_000, toMonoNs = 9_000_000))
        assertEquals(DropoutState(count = 1, delivered = setOf(RawStreams.HR, RawStreams.ECG)), tracker.state)
        assertEquals(7_000_000L, tracker.lostNs(untilNs = 100_000_000))
    }

    @Test
    fun aDisconnectionBeforeAnyFrameIsNoDropout() {
        val tracker = DropoutTracker()
        assertFalse(tracker.accept(event(1, RawEvents.DISCONNECTED)))
        assertEquals(0, tracker.state.count)
    }

    /** A stream comes back with its `dropout` record; a frame without one, as after a `dropout` line that cannot be read, brings it back too. */
    @Test
    fun aFrameBringsItsStreamBackEvenWithoutItsDropoutRecord() {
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

    /** A `dropout` record whose opening event could not be read is still counted as a dropout. */
    @Test
    fun aDropoutRecordWhoseOpeningWasNotSeenIsStillADropout() {
        val tracker = DropoutTracker()
        assertTrue(tracker.accept(DropoutRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 1_000, toMonoNs = 4_000)))
        assertEquals(1, tracker.state.count)
        assertEquals(3_000L, tracker.lostNs(untilNs = 0))
    }

    @Test
    fun aReaderStartingInsideADropoutCountsOnWithoutCountingItAgain() {
        val tracker = DropoutTracker()
        tracker.startFrom(DropoutState(count = 2, delivered = setOf(RawStreams.HR, RawStreams.ECG), out = setOf(RawStreams.HR, RawStreams.ECG)))
        assertFalse(tracker.accept(event(5, RawEvents.STREAM_ERROR, RawStreams.ECG)))
        tracker.accept(DropoutRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 1, toMonoNs = 10))
        tracker.accept(DropoutRecord(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 2, toMonoNs = 11))
        assertEquals(2, tracker.state.count)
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
}
