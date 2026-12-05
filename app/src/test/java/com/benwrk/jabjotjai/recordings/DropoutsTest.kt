package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.capture.SegmentCapture
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.GapRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.RawWriter
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** How dropouts are counted, and the time they lost (decision `0064`). */
class DropoutsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    /** Bluetooth switched off for 6 s, then off again at Stop (`raw-reference/README.md`). */
    private val bluetoothOffTwice = File(reference, "2.1/20261130T160236Z-f075.jsonl")

    private val hour = 3_600_000L

    private fun ecgAt(ms: Long) = Samples.ecg.copy(wallMs = ms, monoNs = ms * 1_000_000)
    private fun hrAt(ms: Long) = Samples.hr.copy(wallMs = ms, monoNs = ms * 1_000_000)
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
        assertEquals(DropoutState(count = 1, delivered = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR)), after[290])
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
        segment.frame(ecgAt(0))
        segment.frame(ecgAt(2 * hour))
        segment.disconnected(event(2 * hour, RawEvents.DISCONNECTED))
        segment.event(event(6 * hour, RawEvents.CONNECTED))
        segment.frame(ecgAt(6 * hour))
        segment.frame(ecgAt(8 * hour))
        segment.end(Stamp(8 * hour, 8 * hour * 1_000_000), "user_stop")
        assertEquals(Dropouts(count = 1, lostNs = 4 * hour * 1_000_000), dropoutsIn(file))
    }

    @Test
    fun aStreamThatFailsAloneIsADropoutAndOneThatNeverDeliveredIsNot() {
        val tracker = DropoutTracker()
        tracker.accept(hrAt(0))
        // ECG never delivered in this segment: nothing of it was lost, as no gap opens for it.
        assertFalse(tracker.accept(event(1, RawEvents.STREAM_ERROR, RawStreams.ECG)))
        tracker.accept(ecgAt(2))
        assertTrue(tracker.accept(event(3, RawEvents.STREAM_ERROR, RawStreams.ECG)))
        tracker.accept(hrAt(4))
        tracker.accept(GapRecord(RawStreams.ECG, RawEvents.STREAM_ERROR, fromMonoNs = 2_000_000, toMonoNs = 9_000_000))
        assertEquals(DropoutState(count = 1, delivered = setOf(RawStreams.HR, RawStreams.ECG)), tracker.state)
        assertEquals(7_000_000L, tracker.lostNs(untilNs = 100_000_000))
    }

    @Test
    fun aDisconnectionBeforeAnyFrameIsNoDropout() {
        val tracker = DropoutTracker()
        assertFalse(tracker.accept(event(1, RawEvents.DISCONNECTED)))
        assertEquals(0, tracker.state.count)
    }

    /** A stream comes back with its gap record; a frame without one, as after a gap line that cannot be read, brings it back too. */
    @Test
    fun aFrameBringsItsStreamBackEvenWithoutItsGapRecord() {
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

    /** A gap is a dropout's own record: one whose opening event could not be read is still counted. */
    @Test
    fun aGapWhoseOpeningWasNotSeenIsStillADropout() {
        val tracker = DropoutTracker()
        assertTrue(tracker.accept(GapRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 1_000, toMonoNs = 4_000)))
        assertEquals(1, tracker.state.count)
        assertEquals(3_000L, tracker.lostNs(untilNs = 0))
    }

    @Test
    fun aReaderStartingInsideADropoutCountsOnWithoutCountingItAgain() {
        val tracker = DropoutTracker()
        tracker.startFrom(DropoutState(count = 2, delivered = setOf(RawStreams.HR, RawStreams.ECG), out = setOf(RawStreams.HR, RawStreams.ECG)))
        assertFalse(tracker.accept(event(5, RawEvents.STREAM_ERROR, RawStreams.ECG)))
        tracker.accept(GapRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 1, toMonoNs = 10))
        tracker.accept(GapRecord(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 2, toMonoNs = 11))
        assertEquals(2, tracker.state.count)
        tracker.accept(event(20, RawEvents.DISCONNECTED))
        assertEquals(3, tracker.state.count)
    }

    @Test
    fun aHeaderStartsASegmentWithNoDropouts() {
        val tracker = DropoutTracker()
        tracker.accept(hrAt(0))
        tracker.accept(event(1, RawEvents.DISCONNECTED))
        assertTrue(tracker.accept(Samples.header))
        assertEquals(DropoutState(), tracker.state)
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
}
