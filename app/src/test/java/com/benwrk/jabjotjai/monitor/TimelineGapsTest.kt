package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.clockShiftNs
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TimelineGapsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val s = 1_000_000_000L

    private fun segment(from: Long, to: Long, vararg dropouts: TimelineGap) = TimelineSegment(from * s, to * s, dropouts.toList())

    private fun gap(from: Long, to: Long) = TimelineGap(from * s, to * s)

    @Test
    fun theTimeBetweenTwoSegmentsIsAGapAndNothingElseIs() {
        assertEquals(listOf(gap(40, 100)), timelineGaps(0, 160 * s, listOf(segment(0, 40), segment(100, 160))))
    }

    /** A night interrupted twice, with its segments given in any order. */
    @Test
    fun eachInterruptionIsAGapOfItsOwn() {
        val segments = listOf(segment(200, 300), segment(0, 100), segment(130, 180))
        assertEquals(listOf(gap(100, 130), gap(180, 200)), timelineGaps(0, 300 * s, segments))
    }

    /**
     * A segment that could not be read is not among those read, and plays as nothing, so its time
     * joins the interruptions either side of it in one gap.
     */
    @Test
    fun aSegmentThatCouldNotBeReadIsPartOfTheGapItStandsIn() {
        assertEquals(listOf(gap(40, 200)), timelineGaps(0, 300 * s, listOf(segment(0, 40), segment(200, 300))))
    }

    /** A finished recording's timeline starts at its first segment, which may be one that could not be read. */
    @Test
    fun aTimelineThatStartsBeforeItsFirstSegmentReadStartsWithAGap() {
        assertEquals(listOf(gap(0, 50)), timelineGaps(0, 100 * s, listOf(segment(50, 100))))
    }

    @Test
    fun aLastSegmentThatCouldNotBeReadLeavesTheEndAGap() {
        assertEquals(listOf(gap(60, 100)), timelineGaps(0, 100 * s, listOf(segment(0, 60))))
    }

    @Test
    fun nothingReadIsOneGapAcrossTheWholeTimeline() {
        assertEquals(listOf(gap(0, 100)), timelineGaps(0, 100 * s, emptyList()))
    }

    @Test
    fun dropoutsAreGapsWithinTheirSegments() {
        val segments = listOf(segment(0, 100, gap(10, 12), gap(50, 70)), segment(130, 200, gap(150, 151)))
        assertEquals(listOf(gap(10, 12), gap(50, 70), gap(100, 130), gap(150, 151)), timelineGaps(0, 200 * s, segments))
    }

    /** A dropout open when its segment ended runs into the interruption after it, which is the same gap. */
    @Test
    fun aDropoutThatMeetsAnInterruptionIsOneGapWithIt() {
        val segments = listOf(segment(0, 100, gap(90, 100)), segment(130, 200))
        assertEquals(listOf(gap(90, 130)), timelineGaps(0, 200 * s, segments))
    }

    /** The running recording's earlier segments may be read only as far back as the timeline goes, or past it. */
    @Test
    fun gapsAreClippedToTheTimeline() {
        val segments = listOf(segment(0, 100, gap(5, 20)), segment(150, 300, gap(280, 320)))
        assertEquals(listOf(gap(10, 20), gap(100, 150), gap(280, 290)), timelineGaps(10 * s, 290 * s, segments))
    }

    @Test
    fun aRecordingWithNoGapsHasNone() {
        assertEquals(emptyList<TimelineGap>(), timelineGaps(0, 100 * s, listOf(segment(0, 100))))
        assertEquals(emptyList<TimelineGap>(), timelineGaps(0, 0, emptyList()))
    }

    /**
     * A finished recording's timeline runs a second past its last line, so the waveforms draw its last
     * samples ([finishedEndNs]). Gaps worked out to that end took the second for one, so every
     * recording's line ended in a break at least 3 dp wide and a screen reader heard "in a gap" there.
     * Each reference recording is opened as the viewer opens it, and its gaps are those it holds.
     */
    @Test
    fun aFinishedRecordingsGapsAreThoseItHoldsAndNotTheSecondItPlaysOnFor() {
        val found = sortedMapOf<String, List<TimelineGap>>()
        val starts = mutableMapOf<String, Long>()
        for (viewing in referenceViewings()) {
            val recording = viewing.recording
            val gaps = viewing.timelineGaps()
            for (gap in gaps) assertTrue("${recording.id}: $gap reaches past the last line, ${viewing.endNs}", gap.toNs <= viewing.endNs)
            assertTrue(viewing.timelineEndNs > viewing.endNs)
            found[recording.id] = gaps
            starts[recording.id] = viewing.startNs
        }
        val counts = found.mapValues { it.value.size }
        // 2.1, 3.0 and 4.0: Bluetooth switched off twice, the second time until Stop, which ends that gap at the
        // last line.
        val bluetoothOffTwice = listOf("20261130T160236Z-f075", "20261209T012900Z-4171", "20261209T221503Z-9008")
        for (id in bluetoothOffTwice) assertEquals("gaps in $found", 2, counts[id])
        val bluetoothOff = requireNotNull(found["20261130T160236Z-f075"])
        // The 1.2 pair's interruption.
        assertEquals("gaps in $found", 1, counts["20261127T131351Z-3af1"])
        // A wait for the first frames of over a minute is a dropout from the segment's start (decision
        // `0078`): 1.0's sensor never connected in its 3 minutes, and 2.0's part of a run is cut from its
        // header to lines 63 minutes later, so it reads as a sensor that sent nothing for that long.
        val waitedFor = listOf("20261127T100423Z-3cf1", "20261128T151143Z-88c6")
        for (id in waitedFor) assertEquals("gaps in $found", starts[id], found[id]?.singleOrNull()?.fromNs)
        // 1.2's part of 20261128T121407Z-ea1f is cut from its header to lines 9 minutes later, a wait as 2.0's
        // part is, and then holds Bluetooth switched off, from heart rate's last frame to ECG's first after.
        val cutThenOff = requireNotNull(found["20261128T121407Z-ea1f"])
        assertEquals("gaps in $found", listOf(starts["20261128T121407Z-ea1f"], 115_381_415_381_057), cutThenOff.map { it.fromNs })
        assertEquals("gaps in $found", 115_394_757_789_698, cutThenOff.last().toNs)
        // Every other reference recording holds no gap that the timeline marks.
        val explained = bluetoothOffTwice + waitedFor + listOf("20261127T131351Z-3af1", "20261128T121407Z-ea1f")
        assertEquals("gaps in $found", 0, counts.filterKeys { it !in explained }.values.sum())
        assertTrue(bluetoothOff.last().toNs > bluetoothOff.last().fromNs)
    }

    /**
     * Of the reference recordings, only the 1.2 pair was resumed, and its one interruption is the stretch
     * its timeline marks between its two segments (decision `0086`). 31fd continues a segment that is not
     * kept, so it starts with no interruption before it.
     */
    @Test
    fun aFinishedRecordingsInterruptionsAreThoseBetweenItsSegments() {
        val viewings = referenceViewings().associateBy { it.recording.id }
        val pair = requireNotNull(viewings["20261127T131351Z-3af1"])
        assertEquals(2, pair.recording.segments.size)
        val segments = (pair.read as EarlierTrends.Read).segments
        assertEquals(listOf(TimelineGap(segments[0].endNs, segments[1].startNs)), pair.interruptions())
        assertEquals(pair.timelineGaps(), pair.interruptions())
        val others = viewings.filterKeys { it != pair.recording.id }.mapValues { it.value.interruptions() }
        assertEquals("interruptions in $others", emptyList<TimelineGap>(), others.values.flatten())
        assertTrue("31fd is among them", "20261127T152036Z-31fd" in others)
    }

    @Test
    fun anInterruptionRunsFromASegmentsLastLineToTheStartOfTheOneThatContinuesIt() {
        // Given in any order.
        val segments = listOf(earlier("b", continues = "a", 130, 180), earlier("a", continues = null, 0, 100))
        assertEquals(listOf(gap(100, 130)), interruptionsBetween(segments))
        // The running recording's: the segment being written continues the last of those read.
        assertEquals(listOf(gap(100, 130), gap(180, 200)), interruptionsBetween(segments, running = header("c", continues = "b", 200)))
    }

    /** Between two segments with one that could not be read between them is a part not read, not an interruption. */
    @Test
    fun besideASegmentThatCouldNotBeReadThereIsNoInterruption() {
        val segments = listOf(earlier("a", continues = null, 0, 100), earlier("c", continues = "b", 200, 300))
        assertEquals(emptyList<TimelineGap>(), interruptionsBetween(segments))
        assertEquals(emptyList<TimelineGap>(), interruptionsBetween(segments.take(1), running = header("c", continues = "b", 200)))
    }

    /**
     * After a segment that stopped being readable part-way, what follows up to the next segment is
     * recorded data that could not be read and then the interruption, whose start is not known: it is a
     * part not read, as beside a segment not read at all, and still a gap on the timeline. Taken from
     * where reading stopped, it said "Interrupted" over recorded data, where Main counts the interruption
     * from the segment's last line.
     */
    @Test
    fun afterASegmentThatStoppedBeingReadablePartWayThereIsNoInterruption() {
        val segments = listOf(earlier("a", continues = null, 0, 60, readWhole = false), earlier("b", continues = "a", 130, 180))
        assertEquals(emptyList<TimelineGap>(), interruptionsBetween(segments))
        assertEquals(emptyList<TimelineGap>(), interruptionsBetween(segments.take(1), running = header("b", continues = "a", 130)))
        // The one after a segment read whole is still an interruption.
        assertEquals(listOf(gap(180, 200)), interruptionsBetween(segments, running = header("c", continues = "b", 200)))
        assertEquals(listOf(gap(60, 130)), timelineGaps(0, 180 * s, segments.map { it.onTimeline() }))
    }

    /** A gap ends where recording resumes, so its last moment is not in it, as the playback bar has it. */
    @Test
    fun aGapHoldsItsStartButNotItsEnd() {
        assertEquals(listOf(false, true, true, false), listOf(5 * s - 1, 5 * s, 10 * s - 1, 10 * s).map { it in gap(5, 10) })
    }

    private fun header(segment: String, continues: String?, startSeconds: Long) = HeaderRecord(
        schema = RAW_SCHEMA,
        segment = segment,
        app = "test",
        sdk = "9.0.0",
        device = Device(make = "samsung", model = "SM-S931B", android = "17", api = 37),
        start = Stamp(wallMs = startSeconds * 1_000, monoNs = startSeconds * s),
        sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
        sensorEpoch = "2000-01-01",
        continues = continues,
    )

    /**
     * A segment read from [from] to [to] seconds on the timeline's clock, which continues [continues]; to
     * its last line, or with [readWhole] false only so far, where it stopped being readable.
     */
    private fun earlier(segment: String, continues: String?, from: Long, to: Long, readWhole: Boolean = true) =
        EarlierSegment(
            File(folder.root, "$segment.jsonl"),
            header(segment, continues, from),
            shiftNs = 0,
            startNs = from * s,
            endNs = to * s,
            timeline = CaptureTimeline(),
            readWhole = readWhole,
        )

    /**
     * Every reference recording in a folder named for its schema as the viewer has it once its segments
     * are read, each copied out first. The part in `lost-frames/1.2` is left out: it is a recording of the
     * same id as 1.2's other part of it, and `SegmentIndexTest` checks the dropouts its timeline draws.
     */
    private fun referenceViewings(): List<Viewing> {
        val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())
        return reference.listFiles { file -> file.isDirectory && file.name.first().isDigit() }.orEmpty().sorted().flatMap { schema ->
            val copy = File(folder.root, schema.name).apply { mkdirs() }
            schema.listFiles().orEmpty().forEach { it.copyTo(File(copy, it.name)) }
            RecordingIndex.read(copy).recordings.map(::viewed)
        }
    }

    /** [recording] as the viewer has it once its segments are read (see [MonitorViewModel.view]). */
    private fun viewed(recording: Recording): Viewing {
        val first = recording.segments.first().header
        val last = recording.segments.last()
        val read = readRecordingTrends(MonitorModel(keepNs = 0), recording)
        val listedEndNs = last.last?.monoNs ?: last.header.start.monoNs
        val trends = EarlierTrends.Read(last.id, TrendSnapshot.EMPTY, TrendSnapshot.EMPTY, read.unreadable, read.read)
        return Viewing(
            recording,
            startNs = first.start.monoNs + clockShiftNs(first, last.header),
            endNs = maxOf(listedEndNs, read.read.maxOfOrNull { it.endNs } ?: listedEndNs),
            read = trends,
        )
    }
}
