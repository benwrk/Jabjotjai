package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.clockShiftNs
import com.benwrk.jabjotjai.raw.shiftedBy
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingIndex
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class EarlierTrendsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val s = 1_000_000_000L

    private fun header(segment: String, wallMs: Long, monoNs: Long, continues: String? = null) = HeaderRecord(
        schema = RAW_SCHEMA,
        segment = segment,
        app = "0.6.0 (6000)",
        sdk = "9.0.0",
        device = Device(make = "samsung", model = "SM-S931B", android = "17", api = 37),
        start = Stamp(wallMs = wallMs, monoNs = monoNs),
        sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
        sensorEpoch = "2000-01-01",
        continues = continues,
    )

    private fun hr(monoNs: Long, bpm: Int) =
        HrRecord(0, monoNs, bpm, listOf(1024), listOf(1000), rrAvailable = true, contact = true, contactSupported = true, correctedBpm = 0, ppgQuality = 0)

    private fun write(header: HeaderRecord, vararg records: RawRecord): File =
        File(folder.root, "${header.segment}.jsonl").apply { writeText((listOf(header) + records).joinToString("\n", postfix = "\n") { RawCodec.encode(it) }) }

    @Test
    fun withinOneRunOfTheDeviceTheClocksAgree() {
        val earlier = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        val current = header("b", wallMs = 1_300_000, monoNs = 400 * s)
        assertEquals(0L, clockShiftNs(earlier, current))
    }

    @Test
    fun afterARestartTheEarlierTimesAreMovedByTheWallClock() {
        // Started at 1000 s on the wall clock and 100 s of uptime; after a restart, 2000 s and 5 s.
        val earlier = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        val current = header("b", wallMs = 2_000_000, monoNs = 5 * s)
        // 100 s of uptime then was 1000 s on the wall clock, which is 5 - 1000 = -995 s of uptime now,
        // so the earlier times move by -995 - 100 = -1095 s.
        assertEquals(-1095 * s, clockShiftNs(earlier, current))
    }

    /**
     * Two segments are taken for a restart of the device between them only once their clocks are more
     * than 60 s apart (decision `0089`); up to that, the wall clock is taken to have been corrected, and
     * the earlier times stay where they are. Nothing pinned the 60 s before.
     */
    @Test
    fun clocksUpToAMinuteApartAreNotARestart() {
        val earlier = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        // 300 s later on the wall clock and 240 s later on the monotonic one: the wall clock moved by 60 s.
        assertEquals(0L, clockShiftNs(earlier, header("b", wallMs = 1_300_000, monoNs = 340 * s)))
        // A nanosecond more is a restart, and the earlier times move by all of it.
        assertEquals(-60 * s - 1, clockShiftNs(earlier, header("b", wallMs = 1_300_000, monoNs = 340 * s - 1)))
    }

    @Test
    fun theEarlierFilesHeartRateComesFirstWithABreakBeforeThisFilesOwn() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        write(a, hr(101 * s, 61), EcgRecord(0, 102 * s, listOf(1), listOf(5)), hr(103 * s, 63))
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "a")
        write(b)

        val model = MonitorModel()
        readEarlierTrends(model, folder.root, b)
        model.accept(RawLine.Record(hr(111 * s, 70)))

        val trend = model.snapshot().heartRateTrend
        assertEquals(listOf(61, 63, TrendSnapshot.BREAK, 70), trend.values.take(trend.size))
        assertEquals(listOf(101 * s, 103 * s, 103 * s, 111 * s), trend.tNs.take(trend.size))
        // Nothing else of the earlier segment is shown.
        assertEquals(0, model.snapshot().ecg.size)
    }

    /**
     * The chain is followed back from the newest, so it is found newest first and has to be turned
     * round. Three earlier segments put one in the middle, which must be read in its place and ended
     * with a break of its own.
     */
    @Test
    fun threeEarlierSegmentsAreReadOldestFirstEachEndedWithABreak() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        write(a, hr(101 * s, 61))
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "a")
        write(b, hr(111 * s, 62))
        val c = header("c", wallMs = 1_020_000, monoNs = 120 * s, continues = "b")
        write(c, hr(121 * s, 63))
        val d = header("d", wallMs = 1_030_000, monoNs = 130 * s, continues = "c")

        assertEquals(listOf("a", "b", "c"), earlierSegments(folder.root, d).segments.map { it.second.segment })
        val model = MonitorModel()
        val read = readEarlierTrends(model, folder.root, d)
        assertEquals(listOf("a.jsonl", "b.jsonl", "c.jsonl"), read.read.map { it.file.name })
        val trend = model.snapshot().heartRateTrend
        assertEquals(listOf(61, TrendSnapshot.BREAK, 62, TrendSnapshot.BREAK, 63, TrendSnapshot.BREAK), trend.values.take(trend.size))
        assertEquals(listOf(101 * s, 101 * s, 111 * s, 111 * s, 121 * s, 121 * s), trend.tNs.take(trend.size))
    }

    @Test
    fun aMissingEarlierFileBreaksTheChainAndIsCountedAsNotRead() {
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "gone")
        assertEquals(EarlierChain(segments = emptyList(), brokenAt = "gone"), earlierSegments(folder.root, b))
        // Counted, so the trend rows say part of the recording could not be read rather than showing a
        // segment that continues nothing.
        val read = readEarlierTrends(MonitorModel(), folder.root, b)
        assertEquals(EarlierTrendsRead(segments = 1, bytes = 1, unreadable = 1, finished = true), read)
    }

    @Test
    fun anEarlierFileWhoseHeaderCannotBeReadBreaksTheChainThere() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        write(a, hr(101 * s, 61))
        File(folder.root, "b.jsonl").writeText("not a header\n")
        val c = header("c", wallMs = 1_020_000, monoNs = 120 * s, continues = "b")
        assertEquals(EarlierChain(segments = emptyList(), brokenAt = "b"), earlierSegments(folder.root, c))
    }

    /**
     * Which segments form a recording is decided in one place, so the segments a running one continues are
     * those Main lists with it: here a chain, a fork (two segments continuing one), a loop entered from
     * outside it, a loop alone, and a chain whose beginning is not here. Followed back from the running
     * segment alone, the chain took in the segment a fork continues, which Main lists as a recording of its
     * own, and a loop's segments in another order than Main's.
     */
    @Test
    fun theSegmentsARecordingContinuesAreThoseMainListsItWith() {
        val segments = listOf(
            "20261127T010000Z-c001" to null,
            "20261127T011000Z-c002" to "20261127T010000Z-c001",
            "20261127T012000Z-c003" to "20261127T011000Z-c002",
            "20261127T020000Z-f000" to null,
            "20261127T021000Z-f001" to "20261127T020000Z-f000",
            "20261127T022000Z-f002" to "20261127T020000Z-f000",
            "20261127T030000Z-l001" to "20261127T032000Z-l003",
            "20261127T031000Z-l002" to "20261127T030000Z-l001",
            "20261127T032000Z-l003" to "20261127T031000Z-l002",
            "20261127T033000Z-l004" to "20261127T032000Z-l003",
            "20261127T040000Z-p001" to "20261127T041000Z-p002",
            "20261127T041000Z-p002" to "20261127T040000Z-p001",
            "20261127T050000Z-m001" to "20261127T045000Z-gone",
            "20261127T051000Z-m002" to "20261127T050000Z-m001",
        )
        segments.forEachIndexed { index, (id, continues) ->
            write(header(id, wallMs = 1_000_000L + index * 60_000, monoNs = (100L + index * 60) * s, continues = continues), hr((101L + index * 60) * s, 60))
        }

        val listed = RecordingIndex.read(folder.root).recordings
        assertEquals("every segment listed once", segments.map { it.first }.toSet(), listed.flatMap { r -> r.segments.map { it.id } }.toSet())
        for (recording in listed) {
            for ((index, segment) in recording.segments.withIndex()) {
                val chain = earlierSegments(folder.root, segment.header, historyNs = null)
                assertEquals("before ${segment.id}", recording.segments.take(index).map { it.id }, chain.segments.map { it.second.segment })
                val missing = recording.segments.first().header.continues.takeIf { it == "20261127T045000Z-gone" }
                assertEquals("where the chain of ${segment.id} breaks", missing, chain.brokenAt)
            }
        }
    }

    @Test
    fun progressOnlyRisesAndEndsAtOne() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        write(a, *Array(2_000) { hr(101 * s + it * 1_000_000L, 60) })
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "a")
        val progress = mutableListOf<Float>()
        val read = readEarlierTrends(MonitorModel(), folder.root, b, onProgress = { progress += it })
        assertEquals(
            EarlierTrendsRead(segments = 1, bytes = File(folder.root, "a.jsonl").length(), unreadable = 0, finished = true),
            read.copy(read = emptyList()),
        )
        assertEquals(listOf("a.jsonl"), read.read.map { it.file.name })
        assertTrue("several steps reported: $progress", progress.size > 2)
        assertEquals(progress.sorted(), progress)
        assertEquals(1f, progress.last())
    }

    @Test
    fun aLineThatCannotBeReadIsPassedOverAndTheRestKept() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        val file = write(a, hr(101 * s, 61))
        // A heart-rate line cut off part-way, then a whole one after it.
        file.appendText("{\"type\":\"hr\",\"cut off\n" + RawCodec.encode(hr(103 * s, 63)) + "\n")
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "a")
        val model = MonitorModel()
        val read = readEarlierTrends(model, folder.root, b)
        assertEquals(0, read.unreadable)
        val trend = model.snapshot().heartRateTrend
        assertEquals(listOf(61, 63, TrendSnapshot.BREAK), trend.values.take(trend.size))
    }

    /**
     * A segment that stops being readable part-way, as at a read error, keeps what was read, and is passed
     * on as read only to where it stopped, so no interruption is taken to start there (see
     * [interruptionsBetween]). A storage error cannot be made in a test; the report of a damaged line,
     * made inside the same reading, throws the IOException one would.
     */
    @Test
    fun aSegmentThatStopsBeingReadablePartWayIsPassedOnAsNotReadWhole() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        // Its last line, at 103 s, is never reached.
        write(a, hr(101 * s, 61)).appendText("{\"type\":\"hr\",\"cut off\n" + RawCodec.encode(hr(103 * s, 63)) + "\n")
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "a")
        write(b, hr(111 * s, 71))
        val c = header("c", wallMs = 1_020_000, monoNs = 120 * s, continues = "b")

        val read = readEarlierTrends(MonitorModel(), folder.root, c, onMalformed = { _, _ -> throw IOException("read error") })
        assertEquals(1, read.unreadable)
        assertEquals(listOf("a" to false, "b" to true), read.read.map { it.header.segment to it.readWhole })
        assertEquals(101 * s, read.read.first().endNs)
        // Only the interruption after the segment read whole, never one from 101 s, over the unread line at 103 s.
        assertEquals(listOf(TimelineGap(111 * s, 120 * s)), interruptionsBetween(read.read, running = c))
    }

    @Test
    fun readingStopsUnfinishedWhenTold() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        write(a, hr(101 * s, 61))
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "a")
        val read = readEarlierTrends(MonitorModel(), folder.root, b, keepGoing = { false })
        assertEquals(false, read.finished)
    }

    @Test
    fun eachEarlierFileIsMappedForThePastReader() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        val file = write(a, EventRecord(0, 100 * s + 1, RawEvents.CONNECTED), hr(101 * s, 61), hr(103 * s, 63))
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "a")
        val mapped = readEarlierTrends(MonitorModel(), folder.root, b).read.single()
        assertEquals(100 * s, mapped.startNs)
        assertEquals(103 * s, mapped.endNs)
        // The line at 103 s starts after the header, the event and the first heart rate.
        val offsetOf103 = file.readLines().take(3).sumOf { it.length + 1 }.toLong()
        assertEquals(offsetOf103, mapped.timeline.markAtOrBefore(103 * s)?.offset)
        assertEquals(RawEvents.CONNECTED, mapped.timeline.stateAt(102 * s).connection)
    }

    @Test
    fun afterARestartAnEarlierFilesTrendsAndPlacesAreMovedOntoTheCurrentClock() {
        // As in the restart above: the earlier segment's times move by -1095 s.
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        val file = write(a, EventRecord(0, 100 * s + 1, RawEvents.CONNECTED), hr(101 * s, 61), hr(103 * s, 63))
        val b = header("b", wallMs = 2_000_000, monoNs = 5 * s, continues = "a")
        val shift = -1095 * s
        val model = MonitorModel()
        val mapped = readEarlierTrends(model, folder.root, b).read.single()

        val trend = model.snapshot().heartRateTrend
        assertEquals(listOf(101 * s + shift, 103 * s + shift, 103 * s + shift), trend.tNs.take(trend.size))
        assertEquals(100 * s + shift, mapped.startNs)
        assertEquals(103 * s + shift, mapped.endNs)
        val offsetOf103 = file.readLines().take(3).sumOf { it.length + 1 }.toLong()
        assertEquals(offsetOf103, mapped.timeline.markAtOrBefore(103 * s + shift)?.offset)
        assertEquals(RawEvents.CONNECTED, mapped.timeline.stateAt(102 * s + shift).connection)
    }

    @Test
    fun aRecordIsMovedOnlyOnTheDevicesClockAndNotCopiedWhenThereIsNothingToMove() {
        val record = hr(101 * s, 61)
        assertTrue(record.shiftedBy(0) === record)
        assertEquals(record.copy(monoNs = 91 * s), record.shiftedBy(-10 * s))
        val ecg = EcgRecord(0, 102 * s, listOf(7), listOf(5))
        // The sensor's own sample times stay as it sent them.
        assertEquals(EcgRecord(0, 92 * s, listOf(7), listOf(5)), ecg.shiftedBy(-10 * s))
    }

    @Test
    fun anEarlierFileIsReadFromAPlaceInItWithItsTimesMoved() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        val file = write(a, hr(101 * s, 61), hr(103 * s, 63))
        val offsetOfSecond = file.readLines().take(2).sumOf { it.length + 1 }.toLong()
        val lines = runBlocking { earlierLines(file, offsetOfSecond, shiftNs = -100 * s).toList() }
        assertEquals(listOf(hr(3 * s, 63)), lines.map { (it as RawLine.Record).record })
    }

    /**
     * A waveform frame that does not decode, in a segment moved onto another clock as after the device
     * started again, counts as its stream's on the clock every other line of it is read on, as the past
     * reader takes its lines: counted on its own clock, it was one dropout of 3,601 s in a segment moved
     * by an hour (found in a review of decision `0126`'s counting; decision `0127`).
     */
    @Test
    fun aDamagedFrameOfAMovedSegmentCountsOnTheClockTheRestAreReadOn() {
        val start = 1_000 * s
        val header = header("a", wallMs = 1_795_766_523_219, monoNs = start)
        val damaged = RawCodec.encode(Samples.ecg.copy(monoNs = start + s)).replace("\"uV\":[", "\"uV\":[,")
        val lines = listOf(
            RawCodec.encode(header),
            RawCodec.encode(Samples.hr.copy(wallMs = 1, monoNs = start + s / 2)),
            damaged,
            RawCodec.encode(Samples.acc.copy(monoNs = start + 1_200_000_000L)),
            RawCodec.encode(Samples.ecg.copy(monoNs = start + 2 * s)),
        )
        val file = File(folder.root, "a.jsonl").apply { writeText(lines.joinToString("") { it + "\n" }) }
        fun read(shiftNs: Long): MonitorSnapshot {
            val model = MonitorModel(keepNs = 10 * s)
            runBlocking { earlierLines(file, 0, shiftNs).toList() }.forEach { model.accept(it, shiftNs) }
            return model.snapshot()
        }
        val unmoved = read(0)
        val moved = read(-3_600 * s)
        assertEquals(1, unmoved.malformedLines)
        assertEquals(0, unmoved.dropouts)
        assertEquals(listOf(unmoved.dropouts, unmoved.dropoutsEndedLostNs), listOf(moved.dropouts, moved.dropoutsEndedLostNs))
    }

    /**
     * The JSON encoder writes characters outside ASCII as they are, so one in the header takes more
     * bytes than characters, and every place mapped after it must still be where its line starts.
     */
    @Test
    fun placesAreMappedInBytesSoACharacterOutsideAsciiMovesNothing() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s).let { it.copy(device = it.device.copy(model = "Téléphone")) }
        val file = write(a, hr(101 * s, 61), hr(103 * s, 63))
        val headerLine = file.readLines().first()
        assertTrue("the header holds more bytes than characters", headerLine.toByteArray().size > headerLine.length)
        val b = header("b", wallMs = 1_010_000, monoNs = 110 * s, continues = "a")
        val mapped = readEarlierTrends(MonitorModel(), folder.root, b).read.single()
        val mark = requireNotNull(mapped.timeline.markAtOrBefore(103 * s))
        // The line at 103 s starts after the header and the first heart rate, counted in bytes;
        // counted in characters it would be two short, inside the line before.
        assertEquals(file.readLines().take(2).sumOf { it.toByteArray().size + 1 }.toLong(), mark.offset)
        // Read from the place mapped for 103 s, the first line is the heart rate at 103 s itself.
        val lines = runBlocking { earlierLines(file, mark.offset, shiftNs = 0).toList() }
        assertEquals(hr(103 * s, 63), (lines.first() as RawLine.Record).record)
    }

    private val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    /** The reference recordings named, with their ending notes, copied into the folder and listed as recordings. */
    private fun referenceRecordings(vararg segments: String): List<Recording> {
        for (segment in segments) {
            File(reference, "1.2").listFiles { file -> file.name.startsWith(segment) }.orEmpty().forEach { it.copyTo(File(folder.root, it.name)) }
        }
        return RecordingIndex.read(folder.root).recordings
    }

    private fun TrendSnapshot.points() = (0 until size).map { tNs[it] to values[it] }

    /**
     * A finished recording, viewed, has the history the running monitor showed while its last
     * segment ran: its earlier segment's, then its last's own, read here as the capture service's
     * reader reads the running segment, and then a break where it ends.
     */
    @Test
    fun aFinishedRecordingIsReadWholeOnItsLastSegmentsClockAsTheRunningMonitorReadIt() {
        val recording = referenceRecordings("20261127T131351Z-3af1", "20261127T131715Z-5794").single()
        val last = recording.segments.last()
        assertEquals(listOf("20261127T131351Z-3af1", "20261127T131715Z-5794"), recording.segments.map { it.id })

        val viewed = MonitorModel()
        val read = readRecordingTrends(viewed, recording)
        assertEquals(listOf("20261127T131351Z-3af1.jsonl", "20261127T131715Z-5794.jsonl"), read.read.map { it.file.name })
        assertEquals(EarlierTrendsRead(segments = 2, bytes = 264_164L + 371_760L, unreadable = 0, finished = true), read.copy(read = emptyList()))

        val earlier = MonitorModel()
        readEarlierTrends(earlier, folder.root, last.header)
        val running = MonitorModel()
        runBlocking { earlierLines(last.file, 0, shiftNs = 0).toList() }.forEach(running::accept)
        val runningHeartRate = running.snapshot().heartRateTrend.points()
        assertTrue("the last segment holds heart rates: ${runningHeartRate.size}", runningHeartRate.size > 10)
        // Its last line, as its ending note records it.
        val endNs = 32_253_351_971_558L
        assertEquals(
            earlier.snapshot().heartRateTrend.points() + runningHeartRate + (endNs to TrendSnapshot.BREAK),
            viewed.snapshot().heartRateTrend.points(),
        )
        assertEquals(
            earlier.snapshot().rrTrend.points() + running.snapshot().rrTrend.points() + (endNs to TrendSnapshot.BREAK),
            viewed.snapshot().rrTrend.points(),
        )
        // Both segments were made in one run of the device, so neither is moved; each is mapped from
        // its header's start to its last line, as its ending note records it.
        assertEquals(listOf(0L, 0L), read.read.map { it.shiftNs })
        assertEquals(listOf(32_008_070_760_402L to 32_038_443_329_713L, 32_212_382_696_001L to endNs), read.read.map { it.startNs to it.endNs })
    }

    @Test
    fun aFinishedRecordingWhoseBeginningIsNotOnTheDeviceCountsItAsNotRead() {
        // 31fd continues 250d, which is not kept.
        val recording = referenceRecordings("20261127T152036Z-31fd").single()
        assertTrue(recording.beginningMissing)
        val read = readRecordingTrends(MonitorModel(), recording)
        assertEquals(2, read.segments)
        assertEquals(1, read.unreadable)
        assertEquals(listOf("20261127T152036Z-31fd.jsonl"), read.read.map { it.file.name })
    }

    /**
     * A night resumed once in its first hour and again after seven: the running monitor follows the
     * chain back only as far as [TREND_HISTORY_NS], but a finished recording is shown whole.
     */
    @Test
    fun aFinishedRecordingLongerThanTheRunningMonitorsHistoryIsReadWhole() {
        val hour = 3_600 * s
        val starts = listOf(0L, 1 * hour, 7 * hour, 8 * hour + 30 * 60 * s)
        val names = listOf("a", "b", "c", "d")
        names.forEachIndexed { i, name ->
            val start = 1_000 * s + starts[i]
            val header = header(name, wallMs = 5_000_000 + starts[i] / 1_000_000, monoNs = start, continues = names.getOrNull(i - 1))
            write(header, hr(start + s, 60 + i))
        }
        val recording = RecordingIndex.read(folder.root).recordings.single()
        assertEquals(names, recording.segments.map { it.id })

        val model = MonitorModel()
        val read = readRecordingTrends(model, recording)
        assertEquals(listOf("a.jsonl", "b.jsonl", "c.jsonl", "d.jsonl"), read.read.map { it.file.name })
        assertEquals(1_000 * s, read.read.first().startNs)
        val trend = model.snapshot().heartRateTrend
        assertEquals(listOf(60, TrendSnapshot.BREAK, 61, TrendSnapshot.BREAK, 62, TrendSnapshot.BREAK, 63, TrendSnapshot.BREAK), trend.values.take(trend.size))

        // While d ran, the monitor read back to b, the first to start more than six hours before d.
        val running = readEarlierTrends(MonitorModel(), folder.root, recording.segments.last().header)
        assertEquals(listOf("b.jsonl", "c.jsonl"), running.read.map { it.file.name })
    }

    /**
     * Storage could damage a line in the middle of a file. Reading a recording to view it passed over
     * such a line without a word, and a frame of ECG was not even decoded to find out, so the blank it
     * left read as samples the sensor never sent.
     */
    @Test
    fun aLineThatCannotBeReadIsCountedAndToldWhereItIsRatherThanPassedOverInSilence() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        val ecg = EcgRecord(0, 101 * s, listOf(1L, 2L), listOf(10, 20))
        val whole = listOf(
            a,
            ecg,
            hr(102 * s, 61),
            ecg.copy(monoNs = 103 * s),
            hr(104 * s, 62),
            ecg.copy(monoNs = 105 * s),
            hr(106 * s, 63),
        ).map { RawCodec.encode(it) }
        val lines = listOf(
            whole[0],
            whole[1],
            whole[2],
            // The frame at 103 s with zero bytes in it.
            whole[3].replaceRange(40, 44, "\u0000\u0000\u0000\u0000"),
            // The heart rate at 104 s run into the frame after it, as a lost newline would leave them.
            whole[4] + whole[5],
            // A heart rate cut short.
            "{\"type\":\"hr\",\"wall_ms\":0,\"mono_ns\":${105 * s + 1},\"bpm\":",
            // A record type this build does not know, which a reader passes over.
            "{\"type\":\"annotation\",\"mono_ns\":${106 * s - 1}}",
            whole[6],
        )
        val file = File(folder.root, "a.jsonl").apply { writeText(lines.joinToString("\n", postfix = "\n")) }
        val offsets = lines.runningFold(0L) { offset, line -> offset + line.toByteArray().size + 1 }

        val told = mutableListOf<Pair<String, Long>>()
        val model = MonitorModel()
        val recording = RecordingIndex.read(folder.root).recordings.single()
        val read = readRecordingTrends(model, recording, onMalformed = { f, offset -> told += f.name to offset })

        assertEquals(3, read.malformedLines)
        assertEquals(listOf("a.jsonl" to offsets[3], "a.jsonl" to offsets[4], "a.jsonl" to offsets[5]), told)
        // The heart rates either side are read.
        assertEquals(listOf(61, 63), model.snapshot().heartRateTrend.let { trend -> trend.values.take(trend.size).filter { it != TrendSnapshot.BREAK } })
        assertEquals(106 * s, read.read.single().endNs)
    }

    /**
     * The viewer's bar and the heart-rate and RR rows say how many lines could not be read. A line the
     * app wrote taken for a damaged one would have them say so of a whole recording that is not, so
     * every line every version has written is read, as the viewer and the capture service's reader
     * read it, and none is counted.
     */
    @Test
    fun noLineOfTheReferenceRecordingsIsCountedAsOneThatCouldNotBeRead() {
        val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())
        val told = mutableListOf<Pair<String, Long>>()
        var segments = 0
        var heartRates = 0
        // Each folder holding recordings, `lost-frames/1.2` among them, copied to the same place under the copy.
        val folders = reference.walk().filter { it.isDirectory && it.listFiles().orEmpty().any(File::isFile) }.sorted()
        for (schema in folders) {
            val copy = File(folder.root, schema.relativeTo(reference).path).apply { mkdirs() }
            schema.listFiles().orEmpty().filter(File::isFile).forEach { it.copyTo(File(copy, it.name)) }
            for (recording in RecordingIndex.read(copy).recordings) {
                val model = MonitorModel()
                val read = readRecordingTrends(model, recording, onMalformed = { file, offset -> told += file.name to offset })
                assertEquals("${recording.id}: lines counted as not read", 0, read.malformedLines)
                segments += read.read.size
                heartRates += model.snapshot().heartRateTrend.let { trend -> (0 until trend.size).count { trend.values[it] != TrendSnapshot.BREAK } }
            }
            // As the capture service's reader takes the running segment's lines: each decoded.
            for (file in copy.listFiles { file -> file.name.endsWith(".jsonl") }.orEmpty()) {
                val model = MonitorModel()
                RawReader(file).lines().use { lines -> for (line in lines) model.accept(line.decoded) }
                assertEquals("${file.name}: lines counted as not read, decoded", 0, model.snapshot().malformedLines)
            }
        }
        assertEquals(emptyList<Pair<String, Long>>(), told)
        // Every segment was read, both parts of 20261128T121407Z-ea1f and the 3.0 and both 4.0 recordings among them, and
        // with heart rates in it, so a reader that read nothing cannot pass.
        assertEquals(13, segments)
        assertTrue("$heartRates heart rates read", heartRates > 100)
    }

    @Test
    fun anEarlierFileReadFromPartWayThroughALineStartsAtTheNextAndLeavesOutATornLastLine() {
        val a = header("a", wallMs = 1_000_000, monoNs = 100 * s)
        val file = write(a, hr(101 * s, 61), hr(103 * s, 63))
        file.appendText("{\"type\":\"hr\",\"cut off")
        val partWayThroughTheFirstHeartRate = file.readLines().first().length + 5L
        val lines = runBlocking { earlierLines(file, partWayThroughTheFirstHeartRate, shiftNs = 0).toList() }
        assertEquals(listOf(hr(103 * s, 63)), lines.map { (it as RawLine.Record).record })
    }
}
