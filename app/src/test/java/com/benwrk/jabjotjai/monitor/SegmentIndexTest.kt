package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.DropoutRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.DropoutState
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.dropoutsIn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * [file] read to its `end` record by the capture service's own reader of the running segment,
 * which follows it as it grows and decodes every line.
 */
internal fun mappedAsRunning(file: File): RunningSegmentReader = runBlocking {
    val reader = RunningSegmentReader(file, pollIntervalMs = 5)
    withTimeout(5.seconds) { reader.read {} }
    reader
}

/**
 * Asserts that [actual] finds the same places and states as [expected] at every one of [times] and
 * just before each. Both change only at a line's time, so that is everywhere they could differ.
 */
internal fun assertSameTimeline(times: List<Long>, expected: CaptureTimeline, actual: CaptureTimeline) {
    for (time in times.flatMap { listOf(it - 1, it) }) {
        assertEquals("place at $time", expected.markAtOrBefore(time), actual.markAtOrBefore(time))
        assertEquals("state at $time", expected.stateAt(time), actual.stateAt(time))
    }
}

/** The time of each line of [file], decoded where it decodes and read from its text where not. */
internal fun lineTimes(file: File): List<Long> = RawReader(file).lines().use { lines ->
    lines.asSequence().mapNotNull { line -> (line.decoded as? RawLine.Record)?.record?.timeMonoNs() ?: line.monoNs }.toList()
}

class SegmentIndexTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val s = 1_000_000_000L

    private val header = HeaderRecord(
        schema = RAW_SCHEMA,
        segment = "a",
        app = "0.6.0 (6000)",
        sdk = "9.0.0",
        device = Device(make = "samsung", model = "SM-S931B", android = "17", api = 37),
        start = Stamp(wallMs = 1_000_000, monoNs = 100 * s),
        sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
        sensorEpoch = "2000-01-01",
    )

    private fun hr(monoNs: Long, bpm: Int = 60) =
        HrRecord(0, monoNs, bpm, listOf(1024), listOf(1000), rrAvailable = true, contact = true, contactSupported = true, correctedBpm = 0, ppgQuality = 0)

    private fun event(monoNs: Long, name: String, levelPct: Int? = null) = EventRecord(0, monoNs, name, levelPct = levelPct)

    private fun write(lines: List<String>): File = File(folder.root, "${header.segment}.jsonl").apply { writeText(lines.joinToString("") { it + "\n" }) }

    private fun encode(vararg records: RawRecord): List<String> = records.map(RawCodec::encode)

    /** [file]'s one segment, mapped as a finished recording's are, by [readRecordingTrends]. */
    private fun mappedAsFinished(): EarlierSegment = readRecordingTrends(MonitorModel(), RecordingIndex.read(folder.root).recordings.single()).read.single()

    /**
     * The running segment and the others are mapped by the same code, but read differently: the
     * running one has every line decoded, the others pass over waveform frames undecoded. Lines that
     * do not decode, and lines of a type this build does not know, are mapped by their text either way.
     */
    @Test
    fun theSameLinesGiveTheSameTimelineWhicheverPathReadsThem() {
        val lines = mutableListOf<String>()
        lines +=
            encode(
                header,
                event(100 * s + 1, RawEvents.CONNECTING),
                event(100 * s + 2, RawEvents.CONNECTED),
                event(100 * s + 3, RawEvents.BATTERY, levelPct = 80),
            )
        for (i in 0 until 40) {
            val at = 101 * s + i * 250_000_000L
            // A dropout from 104 s to 106 s: nothing arrives, then the `dropout` records and the reconnection.
            if (at in 104 * s until 106 * s) continue
            if (at == 106 * s) {
                lines += encode(
                    event(at - 2, RawEvents.CONNECTED),
                    DropoutRecord(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 104 * s - 250_000_000L, toMonoNs = at, fromTNs = 1, toTNs = 2),
                    DropoutRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 103 * s, toMonoNs = at),
                )
            }
            lines += encode(EcgRecord(0, at, listOf(at), listOf(i)), AccRecord(0, at + 1, listOf(at), listOf(1), listOf(2), listOf(3)))
            if (i % 4 == 0) lines += encode(hr(at + 2))
            if (at == 103 * s + 750_000_000L) lines += encode(event(at + 3, RawEvents.DISCONNECTED))
        }
        // A frame whose lists differ in length, which only the running segment's reader decodes; a
        // heart rate that does not decode; and a record of a newer minor: all three placed by their text.
        // The frame, its stamps two periods apart, is ECG's first of two samples, so the period is learned
        // from it, by its text, whichever path reads it (decision `0126`).
        lines += "{\"type\":\"ecg\",\"wall_ms\":0,\"mono_ns\":${111 * s},\"t_ns\":[1,2],\"uV\":[3]}"
        lines += "{\"type\":\"hr\",\"wall_ms\":0,\"mono_ns\":${112 * s},\"bpm\":\"fast\"}"
        lines += "{\"type\":\"annotation\",\"wall_ms\":0,\"mono_ns\":${113 * s},\"text\":\"x\"}"
        lines += encode(event(114 * s, RawEvents.BATTERY, levelPct = 75), EndRecord(0, 115 * s, "user_stop"))
        val file = write(lines)

        val running = mappedAsRunning(file)
        val finished = mappedAsFinished()

        val times = lineTimes(file)
        assertEquals(lines.size, times.size)
        assertSameTimeline(times, running.timeline, finished.timeline)
        assertEquals(115 * s, running.endNs)
        assertEquals(running.endNs, finished.endNs)
        // Not two empty maps: a place for most seconds, and the dropout's state.
        assertTrue(times.map { finished.timeline.markAtOrBefore(it) }.distinct().size >= 10)
        // The dropout is counted from the disconnection, while every stream is out, and once: the `dropout`
        // records used to be counted as they came, 0 during the dropout and 2 after it.
        val streams = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR)
        val during = DropoutState(count = 1, delivered = streams, out = streams, startNs = header.start.monoNs)
        assertEquals(CaptureStateAt(RawEvents.DISCONNECTED, batteryPercentage = 80, dropouts = during), finished.timeline.stateAt(105 * s))
        // ECG's period by then learned from the frame at 111 s, its first of two samples.
        assertEquals(
            CaptureStateAt(RawEvents.CONNECTED, batteryPercentage = 75, dropouts = during.copy(out = emptySet(), periodsNs = mapOf(RawStreams.ECG to 1L))),
            finished.timeline.stateAt(115 * s),
        )
    }

    /**
     * A dropout's line holds no `mono_ns`, and the frame after it was received when the dropout ended.
     * Were the dropout's line not a place of its own, the frame's would be the place for that moment, and a
     * reader starting there, from the state just before it, would never read the dropout and count
     * one too few.
     */
    @Test
    fun aDropoutIsAPlaceToStartFromSoAReaderStartingThereCountsIt() {
        val lines = encode(
            header,
            hr(101 * s),
            DropoutRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 101 * s, toMonoNs = 105 * s),
            hr(105 * s),
            EndRecord(0, 106 * s, "user_stop"),
        )
        val file = write(lines)
        val dropoutOffset = lines.take(2).sumOf { it.length + 1 }.toLong()
        assertDropoutsAfterRewind(file, toNs = 105 * s, expectedMark = CaptureTimeline.Mark(105 * s, dropoutOffset), expectedDropouts = 1)
    }

    /**
     * Each stream's frames wait in a buffer of their own before they are written, so an
     * accelerometer dropout that ended at 100.990 s can be written after an ECG frame received at
     * 101.000 s, which is a place to start. A reader starting there counts the dropout once: it is not
     * in the state just before the place, and the reader then reads its line.
     */
    @Test
    fun aDropoutWrittenAfterALaterPlaceIsCountedOnceByAReaderStartingThere() {
        val lines = encode(
            header,
            EcgRecord(0, 100 * s + 500_000_000L, listOf(1), listOf(10)),
            EcgRecord(0, 101 * s, listOf(2), listOf(20)),
            DropoutRecord(
                RawStreams.ACC,
                RawEvents.DISCONNECTED,
                fromMonoNs = 100 * s + 200_000_000L,
                toMonoNs = 100 * s + 990_000_000L,
                fromTNs = 1,
                toTNs = 2,
            ),
            AccRecord(0, 100 * s + 990_000_000L, listOf(3), listOf(1), listOf(2), listOf(3)),
            EcgRecord(0, 101 * s + 500_000_000L, listOf(4), listOf(40)),
            EndRecord(0, 102 * s, "user_stop"),
        )
        val file = write(lines)
        val ecgAt101 = lines.take(2).sumOf { it.length + 1 }.toLong()
        assertDropoutsAfterRewind(file, toNs = 101 * s, expectedMark = CaptureTimeline.Mark(101 * s, ecgAt101), expectedDropouts = 1)
    }

    /**
     * Rewinds [file], mapped as the running segment and as a finished one, to [toNs] as the past
     * reader does: from the place at or before it, starting from the state just before that place.
     */
    private fun assertDropoutsAfterRewind(file: File, toNs: Long, expectedMark: CaptureTimeline.Mark, expectedDropouts: Int) {
        for ((path, timeline) in listOf("running" to mappedAsRunning(file).timeline, "finished" to mappedAsFinished().timeline)) {
            val mark = requireNotNull(timeline.markAtOrBefore(toNs)) { path }
            assertEquals(path, expectedMark, mark)
            val model = MonitorModel().apply { startFrom(timeline.stateAt(mark.monoNs - 1)) }
            runBlocking { earlierLines(file, mark.offset, shiftNs = 0).toList() }.forEach(model::accept)
            assertEquals(path, expectedDropouts, model.snapshot().dropouts)
        }
    }

    @Test
    fun anEarlierSegmentsPlacesStatesAndEndAreMovedOntoTheClockItIsReadOn() {
        val lines = encode(header, event(100 * s + 1, RawEvents.CONNECTED), hr(101 * s), hr(103 * s))
        val file = write(lines)
        val shift = -1_095 * s
        val index = SegmentIndex(shiftNs = shift)
        RawReader(file).lines().use { read -> read.forEach { index.accept(it, it.decoded) } }

        assertEquals(103 * s + shift, index.endNs)
        val offsetOf103 = lines.take(3).sumOf { it.length + 1 }.toLong()
        assertEquals(CaptureTimeline.Mark(103 * s + shift, offsetOf103), index.timeline.markAtOrBefore(103 * s + shift))
        assertEquals(RawEvents.CONNECTED, index.timeline.stateAt(100 * s + 1 + shift).connection)
        assertNull(index.timeline.stateAt(100 * s + shift).connection)
        // So is the start the streams are waited for from, as a reader starting there plays the lines moved.
        assertEquals(100 * s + shift, index.timeline.stateAt(103 * s + shift).dropouts.startNs)
        assertEquals(100 * s, index.state.dropouts.startNs)
    }

    /**
     * With no step between places, every line with a time is one, so a line with none would show as
     * a place of its own wherever it were put: at the time of the line before it, at the next, or
     * at any other. Neither does it move the segment's end, even as its last line.
     */
    @Test
    fun aLineWithNoTimeIsNotAPlaceAndDoesNotMoveTheEnd() {
        val file = write(encode(header, hr(101 * s)) + "not json" + encode(hr(102 * s)) + "{\"type\":\"hr\",\"bpm\":\"fast\"}")
        val index = SegmentIndex(stepNs = 0)
        val lines = RawReader(file).lines().use { it.asSequence().toList() }
        lines.forEach { index.accept(it, it.decoded) }

        assertEquals(CaptureTimeline.Mark(100 * s, 0), index.timeline.markAtOrBefore(101 * s - 1))
        assertEquals(CaptureTimeline.Mark(101 * s, lines[1].offset), index.timeline.markAtOrBefore(102 * s - 1))
        assertEquals(CaptureTimeline.Mark(102 * s, lines[3].offset), index.timeline.markAtOrBefore(Long.MAX_VALUE))
        assertEquals(102 * s, index.endNs)
    }

    /** [file] mapped line by line as far as it goes, as a reader does that has not yet reached an `end` record. */
    private fun mappedSoFar(file: File, shiftNs: Long = 0L): SegmentIndex {
        val index = SegmentIndex(shiftNs = shiftNs)
        RawReader(file).lines().use { lines -> lines.forEach { index.accept(it, it.decoded) } }
        return index
    }

    private fun ecg(monoNs: Long) = EcgRecord(0, monoNs, listOf(monoNs), listOf(1))

    private fun acc(monoNs: Long) = AccRecord(0, monoNs, listOf(monoNs), listOf(1), listOf(2), listOf(3))

    private val ms = 1_000_000L

    /**
     * A disconnection writes one `dropout` record for each stream as it resumes, each from that stream's last frame
     * to its first after. They overlap, so the timeline marks them as one dropout, from the earliest
     * last frame to the latest first, whichever path reads the segment.
     */
    @Test
    fun aDisconnectionsDropoutRecordsAreOneDropoutWhicheverPathReadsThem() {
        val file = write(
            encode(
                header,
                event(100 * s + 1, RawEvents.CONNECTED),
                ecg(101 * s),
                acc(101 * s + 200 * ms),
                hr(101 * s + 500 * ms),
                ecg(102 * s),
                event(103 * s, RawEvents.DISCONNECTED),
                event(106 * s, RawEvents.CONNECTED),
                DropoutRecord(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 102 * s, toMonoNs = 107 * s, fromTNs = 1, toTNs = 2),
                ecg(107 * s),
                DropoutRecord(RawStreams.ACC, RawEvents.DISCONNECTED, fromMonoNs = 101 * s + 200 * ms, toMonoNs = 107 * s + 100 * ms, fromTNs = 1, toTNs = 2),
                acc(107 * s + 100 * ms),
                DropoutRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 101 * s + 500 * ms, toMonoNs = 108 * s),
                hr(108 * s),
                ecg(109 * s),
                EndRecord(0, 110 * s, "user_stop"),
            ),
        )

        val expected = listOf(TimelineGap(101 * s + 200 * ms, 108 * s))
        assertEquals("running", expected, mappedAsRunning(file).timeline.dropouts(openUntilNs = 200 * s))
        assertEquals("finished", expected, mappedAsFinished().timeline.dropouts(openUntilNs = 200 * s))
    }

    /**
     * A `dropout` record is written only once its stream resumes, so a disconnection under way has none
     * yet. It is read as the writer opens one: every stream that has delivered is lost from its last
     * frame, to now for the running segment.
     */
    @Test
    fun aDisconnectionUnderWayRunsFromTheLastFrameToNow() {
        val file = write(
            encode(header, ecg(101 * s), hr(101 * s + 500 * ms), ecg(102 * s), event(103 * s, RawEvents.DISCONNECTED), event(104 * s, RawEvents.CONNECTING)),
        )

        assertEquals(listOf(TimelineGap(101 * s + 500 * ms, 120 * s)), mappedSoFar(file).timeline.dropouts(openUntilNs = 120 * s))
    }

    /** A stream error loses its own stream alone, while the others go on, until its `dropout` record is written. */
    @Test
    fun aStreamErrorIsADropoutOfItsStreamUntilItsDropoutRecordIsWritten() {
        val lines = encode(
            header,
            ecg(101 * s),
            hr(101 * s + 500 * ms),
            EventRecord(0, 102 * s, RawEvents.STREAM_ERROR, stream = RawStreams.ECG),
            hr(102 * s + 500 * ms),
            hr(103 * s + 500 * ms),
        )
        val underWay = mappedSoFar(write(lines)).timeline.dropouts(openUntilNs = 120 * s)
        assertEquals(listOf(TimelineGap(101 * s, 120 * s)), underWay)

        val resumed =
            lines +
                encode(DropoutRecord(RawStreams.ECG, RawEvents.STREAM_ERROR, fromMonoNs = 101 * s, toMonoNs = 110 * s, fromTNs = 1, toTNs = 2), ecg(110 * s))
        assertEquals(listOf(TimelineGap(101 * s, 110 * s)), mappedSoFar(write(resumed)).timeline.dropouts(openUntilNs = 120 * s))
    }

    /** A segment stopped during a dropout lists it in its `end` record, which ends it there, not at whatever time is asked about. */
    @Test
    fun aDropoutOpenAtTheEndRunsToTheEnd() {
        val file = write(
            encode(
                header,
                ecg(101 * s),
                event(103 * s, RawEvents.DISCONNECTED),
                EndRecord(
                    0,
                    105 * s,
                    "user_stop",
                    openDropouts = listOf(DropoutRecord(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 101 * s, fromTNs = 1)),
                ),
            ),
        )

        assertEquals(listOf(TimelineGap(101 * s, 105 * s)), mappedSoFar(file).timeline.dropouts(openUntilNs = 200 * s))
        assertEquals(listOf(TimelineGap(101 * s, 105 * s)), mappedAsFinished().timeline.dropouts(openUntilNs = 200 * s))
    }

    /**
     * A wait for the streams' first frames is drawn on the timeline as it is counted, from the segment's
     * start once it has lasted a minute (decision `0078`): while it goes on, as far as the timeline is
     * drawn, though no line has been written since; and once the streams come, to their first frames. A
     * shorter wait is not drawn. The timeline used to draw neither.
     */
    @Test
    fun aWaitForTheFirstFramesIsDrawnOnceItHasLastedAMinute() {
        val waiting = mappedSoFar(write(encode(header, event(101 * s, RawEvents.CONNECTING)))).timeline
        assertEquals(emptyList<TimelineGap>(), waiting.dropouts(openUntilNs = 159 * s))
        assertEquals(listOf(TimelineGap(100 * s, 170 * s)), waiting.dropouts(openUntilNs = 170 * s))

        val came = encode(header, event(101 * s, RawEvents.CONNECTING), hr(190 * s), ecg(190 * s), acc(190 * s), hr(200 * s))
        assertEquals(listOf(TimelineGap(100 * s, 190 * s)), mappedSoFar(write(came)).timeline.dropouts(openUntilNs = 300 * s))

        val soon = encode(header, hr(105 * s), ecg(106 * s), acc(106 * s), hr(300 * s))
        assertEquals(emptyList<TimelineGap>(), mappedSoFar(write(soon)).timeline.dropouts(openUntilNs = 300 * s))
    }

    /**
     * The timeline draws the dropouts the count counts (decisions `0077` and `0078`): in every reference
     * recording, as many stretches as dropouts, as long in all as the time they lost. Until decision
     * `0078` the timeline followed the `dropout` records by a copy of the count's rules, which nothing checked.
     */
    @Test
    fun theTimelineDrawsTheDropoutsTheCountCountsInEveryReferenceRecording() {
        val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())
        val files = reference.walk().filter { it.name.endsWith(".jsonl") }.toList()
        var dropouts = 0
        for (file in files) {
            val index = mappedSoFar(file)
            val drawn = index.timeline.dropouts(openUntilNs = requireNotNull(index.endNs))
            val counted = dropoutsIn(file)
            assertEquals(file.name, counted.count, drawn.size)
            assertEquals(file.name, counted.lostNs, drawn.sumOf { it.toNs - it.fromNs })
            dropouts += counted.count
        }
        // Not a vacuous agreement: the two Bluetooth dropouts of 2.1 and of 3.0, the one of 1.2's part of
        // 20261128T121407Z-ea1f, the run of frames lost while connected in its other part (decision
        // `0126`), and the waits of 1.0 and of the three parts, each cut from its header to lines minutes
        // later.
        assertEquals(11, files.size)
        assertEquals(10, dropouts)
    }

    /**
     * Rewound to any place in the part of a real recording where frames were lost while connected, the
     * past reader counts on from the state noted just before that place and counts what reading the
     * whole file counts (decision `0126`): the hole is told from its frame by the stream's period in that
     * state, and a hole joins the run counted before it.
     */
    @Test
    fun aReaderRewoundAnywhereInAPartWithLostFramesCountsTheirRunOnce() {
        val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())
        val file = File(folder.root, "20261128T121407Z-ea1f.jsonl")
        File(reference, "lost-frames/1.2/${file.name}").copyTo(file)
        val whole = MonitorModel()
        runBlocking { earlierLines(file, 0, shiftNs = 0).toList() }.forEach(whole::accept)
        assertEquals(2, whole.snapshot().dropouts)
        // The part has no `end` record, so it is mapped as far as it goes, every line decoded, as the
        // running segment's reader maps it, and with its frames passed over undecoded as any other's.
        for ((path, timeline) in listOf("decoded" to mappedSoFar(file).timeline, "finished" to mappedAsFinished().timeline)) {
            val marks = lineTimes(file).mapNotNull { timeline.markAtOrBefore(it) }.distinct()
            assertTrue("$path: ${marks.size} places", marks.size >= 5)
            for (mark in marks) {
                val model = MonitorModel().apply { startFrom(timeline.stateAt(mark.monoNs - 1)) }
                runBlocking { earlierLines(file, mark.offset, shiftNs = 0).toList() }.forEach(model::accept)
                assertEquals("$path, from $mark", 2, model.snapshot().dropouts)
            }
        }
    }

    /** An earlier segment's dropouts are moved onto the clock it is read on, as its places are. */
    @Test
    fun anEarlierSegmentsDropoutsAreMovedOntoTheClockItIsReadOn() {
        val shift = -1_095 * s
        val file = write(
            encode(
                header,
                hr(101 * s),
                DropoutRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 101 * s, toMonoNs = 105 * s),
                hr(105 * s),
                hr(106 * s),
                event(107 * s, RawEvents.DISCONNECTED),
            ),
        )

        assertEquals(
            listOf(TimelineGap(101 * s + shift, 105 * s + shift), TimelineGap(106 * s + shift, 120 * s + shift)),
            mappedSoFar(file, shiftNs = shift).timeline.dropouts(openUntilNs = 120 * s + shift),
        )
    }
}
