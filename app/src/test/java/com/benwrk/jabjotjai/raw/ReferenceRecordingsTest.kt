package com.benwrk.jabjotjai.raw

import com.benwrk.jabjotjai.capture.NotificationContent
import com.benwrk.jabjotjai.monitor.CaptureStateAt
import com.benwrk.jabjotjai.monitor.EarlierChain
import com.benwrk.jabjotjai.monitor.MonitorModel
import com.benwrk.jabjotjai.monitor.SensorGap
import com.benwrk.jabjotjai.monitor.TrendSnapshot
import com.benwrk.jabjotjai.monitor.assertSameTimeline
import com.benwrk.jabjotjai.monitor.earlierSegments
import com.benwrk.jabjotjai.monitor.lineTimes
import com.benwrk.jabjotjai.monitor.mappedAsRunning
import com.benwrk.jabjotjai.monitor.readEarlierTrends
import com.benwrk.jabjotjai.monitor.readRecordingTrends
import com.benwrk.jabjotjai.raw.DropoutState
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.recordings.dropoutsIn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Reads the real recordings in `src/test/resources/raw-reference` (see its README): every schema
 * the app has written must still read, line for line, as long as raw files are kept.
 */
class ReferenceRecordingsTest {

    private val root = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    private val recordings = root.walk().filter { it.name.endsWith(".jsonl") }.sortedBy { it.name }.toList()

    private val notes = root.walk().filter { it.name.endsWith(".ending.json") }.sortedBy { it.name }.toList()

    /**
     * Every line reads as a record but an older schema's `dropout` record, `gap` before 3.0, which is
     * read as retired (decision `0127`): no other line is, and every such line is.
     */
    @Test
    fun everyLineOfEveryRecordingReadsAsARecordOfTheSchemaItsFolderNames() {
        assertEquals(12, recordings.size)
        var retired = 0
        for (file in recordings) {
            val lines = file.readLines().filter { it.isNotEmpty() }
            val decode = RawDecoders.forHeaderLine(lines.first(), file)
            for (line in lines) {
                val decoded = decode(line)
                val type = Json.parseToJsonElement(line).jsonObject.getValue("type").jsonPrimitive.content
                if (type == "dropout" || type == "gap") {
                    assertEquals("${file.name}: $line", RawLine.Retired(type), decoded)
                    retired++
                } else {
                    assertTrue("${file.name}: $line read as $decoded", decoded is RawLine.Record)
                }
            }
            val header = (decode(lines.first()) as RawLine.Record).record as HeaderRecord
            assertEquals(file.name, file.parentFile!!.name, header.schema)
            assertEquals(file.name, file.nameWithoutExtension, header.segment)
        }
        // The three of 2.1, of 3.0 and of 1.2's part of 20261128T121407Z-ea1f.
        assertEquals(9, retired)
    }

    /**
     * Decoding skips a field the record classes do not have (`ignoreUnknownKeys`), so a field dropped
     * from a class, or renamed, would still decode and would silently go missing from what the app
     * reads. Writing each record back and comparing it with the line it came from finds that. The
     * comparison is of JSON values, not text, because the order of an object's fields means nothing;
     * `RawCodecTest` pins the exact text the current schema writes. A line of an older major is
     * compared as its upgrade renames it ([RawDecoders.upgradeFor]), since that is the record the app
     * reads it as: a field the upgrade should have dropped, such as an end's `open_gaps` that 4.0 does
     * not have, is then one the record written back lacks. A retired line is not read as a record at all.
     */
    @Test
    fun everyLineOfEveryRecordingWritesBackTheFieldsItWasReadFrom() {
        for (file in recordings) {
            val lines = file.readLines().filter { it.isNotEmpty() }
            val decode = RawDecoders.forHeaderLine(lines.first(), file)
            val upgrade = requireNotNull(RawDecoders.schemaOf(lines.first())?.let(RawDecoders::upgradeFor))
            lines.forEachIndexed { index, line ->
                val record = (decode(line) as? RawLine.Record)?.record ?: return@forEachIndexed
                val stored = upgrade(Json.parseToJsonElement(line).jsonObject)
                assertEquals("${file.name} line ${index + 1}", stored, Json.parseToJsonElement(RawCodec.encode(record)))
            }
        }
    }

    /**
     * Readers pass over lines by what [RecordType], [monoNsOf] and [frameStampsOf] tell from their text,
     * in every schema. A retired line is told as none of them.
     */
    @Test
    fun everyLineOfEveryRecordingIsToldItsTypeTimeAndStampsWithoutDecoding() {
        var frames = 0
        for (file in recordings) {
            val lines = file.readLines().filter { it.isNotEmpty() }
            val decode = RawDecoders.forHeaderLine(lines.first(), file)
            lines.forEachIndexed { index, line ->
                val record = (decode(line) as? RawLine.Record)?.record
                if (record == null) {
                    assertEquals("${file.name} line ${index + 1}", Triple(null, null, null), Triple(RecordType.of(line), monoNsOf(line), frameStampsOf(line)))
                    return@forEachIndexed
                }
                val type = when (record) {
                    is HeaderRecord -> RecordType.HEADER
                    is EventRecord -> RecordType.EVENT
                    is EcgRecord -> RecordType.ECG
                    is AccRecord -> RecordType.ACC
                    is HrRecord -> RecordType.HR
                    is EndRecord -> RecordType.END
                }
                val monoNs = if (record is HeaderRecord) record.start.monoNs else record.receivedAt()?.monoNs
                val stamps = when (record) {
                    is EcgRecord -> FrameStamps.of(record.tNs)
                    is AccRecord -> FrameStamps.of(record.tNs)
                    else -> null
                }
                if (stamps != null) frames++
                assertEquals("${file.name} line ${index + 1}", Triple(type, monoNs, stamps), Triple(RecordType.of(line), monoNsOf(line), frameStampsOf(line)))
            }
        }
        // Not none: thousands of frames, so a reader that told none would fail.
        assertTrue("$frames frames", frames > 1_000)
    }

    @Test
    fun everyEndingNoteReadsAndNamesItsSegment() {
        assertEquals(4, notes.size)
        for (file in notes) {
            val note = requireNotNull(RawCodec.decodeEnding(file.readText().trim())) { "${file.name} did not read" }
            assertEquals(file.name, file.name.removeSuffix(".ending.json"), note.segment)
        }
    }

    /** As [everyLineOfEveryRecordingWritesBackTheFieldsItWasReadFrom], for the notes beside them. */
    @Test
    fun everyEndingNoteWritesBackTheFieldsItWasReadFrom() {
        for (file in notes) {
            val text = file.readText().trim()
            val note = requireNotNull(RawCodec.decodeEnding(text)) { "${file.name} did not read" }
            val stored = Json.parseToJsonElement(text).jsonObject
            val schema = requireNotNull(RawSchema.parse(stored.getValue("schema").jsonPrimitive.content))
            val expected = if (schema.major == 1) Schema1.upgradeEnding(stored) else stored
            assertEquals(file.name, expected, Json.parseToJsonElement(RawCodec.encode(note)))
        }
    }

    @Test
    fun aResumedRecordingsTrendsReachBackThroughTheSegmentItContinues() {
        val directory = File(root, "1.2")
        val current = requireNotNull(RawReader(File(directory, "20261127T131715Z-5794.jsonl")).header())
        assertEquals(listOf("20261127T131351Z-3af1.jsonl"), earlierSegments(directory, current).segments.map { it.first.name })

        val model = MonitorModel()
        readEarlierTrends(model, directory, current)
        val trend = model.snapshot().heartRateTrend
        val values = trend.values.take(trend.size)
        // Heart rates from the earlier segment, then the break that keeps them from this segment's own.
        assertTrue("earlier heart rates read: ${values.size}", values.count { it != TrendSnapshot.BREAK } > 10)
        assertEquals(TrendSnapshot.BREAK, values.last())
    }

    @Test
    fun aSegmentWhoseEarlierSegmentIsNotKeptHasNothingToReachBackTo() {
        val directory = File(root, "1.2")
        val current = requireNotNull(RawReader(File(directory, "20261127T152036Z-31fd.jsonl")).header())
        // The segment it continues is not among the reference recordings, so the chain breaks there.
        assertEquals(EarlierChain(segments = emptyList(), brokenAt = current.continues), earlierSegments(directory, current))
    }

    /** The recording made with the device's Bluetooth switched off twice (see the README). */
    private val bluetoothOff = File(root, "2.1/20261130T160236Z-f075.jsonl")

    /** [bluetoothOff] read line by line, as the capture service's reader reads the running segment. */
    private fun readLive(): MonitorModel {
        val lines = bluetoothOff.readLines().filter { it.isNotEmpty() }
        val decode = RawDecoders.forHeaderLine(lines.first(), bluetoothOff)
        return MonitorModel().apply { lines.forEach { accept(decode(it)) } }
    }

    /** The times of a trend's breaks, where no line is drawn across. */
    private fun TrendSnapshot.breaks(): List<Long> = (0 until size).filter { values[it] == TrendSnapshot.BREAK }.map { tNs[it] }

    /** [file]'s records as the app reads them, its retired lines passed over. */
    private fun recordsOf(file: File): List<RawRecord> =
        RawReader(file).lines().use { lines -> lines.asSequence().mapNotNull { (it.decoded as? RawLine.Record)?.record }.toList() }

    /**
     * A 2.x file's `gap` records, and its `end`'s `open_gaps`, are passed over (decision `0127`), and the
     * dropouts found from its events and frames are what they said, while the file on disk keeps them.
     */
    @Test
    fun aSchema2RecordingsDropoutsAreFoundAsItsGapRecordsSay() {
        val found = streamDropoutsIn(recordsOf(bluetoothOff).asSequence())
        assertEquals(
            listOf(
                StreamDropout(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 301367521339193, toMonoNs = 301379522912730),
                StreamDropout(RawStreams.ACC, RawEvents.STREAM_ERROR, 301367907046537, 301380668103824, 599618666361901980, 599618678997717504),
                StreamDropout(RawStreams.ECG, RawEvents.STREAM_ERROR, 301367907781380, 301381084278980, 599618666366266076, 599618679007121408),
            ),
            found.ended,
        )
        assertEquals(
            listOf(
                StreamDropout(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 301397520279807),
                StreamDropout(RawStreams.ACC, RawEvents.DISCONNECTED, fromMonoNs = 301397777519442, fromTNs = 599618696230356880),
                StreamDropout(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 301397314265380, fromTNs = 599618695839207684),
            ),
            found.open,
        )
        val text = bluetoothOff.readText()
        assertEquals(3, Regex("\\{\"type\":\"gap\"").findAll(text).count())
        assertTrue("\"open_gaps\":[{" in text)
    }

    /** As [aSchema2RecordingsDropoutsAreFoundAsItsGapRecordsSay], for a 1.x file. */
    @Test
    fun aSchema1RecordingsDropoutsAreFoundAsItsGapRecordsSay() {
        val file = File(root, "1.2/20261128T121407Z-ea1f.jsonl")
        val records = recordsOf(file)
        assertEquals(
            listOf(
                StreamDropout(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 115381415381057, toMonoNs = 115393401211574),
                StreamDropout(RawStreams.ACC, RawEvents.STREAM_ERROR, 115381971088297, 115394307044073, 599622726645966372, 599622738806647040),
                StreamDropout(RawStreams.ECG, RawEvents.STREAM_ERROR, 115381971246734, 115394757789698, 599622726585906960, 599622738818950272),
            ),
            streamDropoutsIn(records.asSequence()).ended,
        )
        assertEquals("1.2", (records.first() as HeaderRecord).schema)
        assertEquals(3, Regex("\\{\"type\":\"gap\"").findAll(file.readText()).count())
    }

    /**
     * The recording of schema 3.0, made on an emulator with the fake sensor (see the README): its header
     * names the zone and the build, and its dropouts, written by their 3.0 names, are found from its
     * events and frames.
     */
    @Test
    fun theSchema3RecordingNamesItsZoneAndBuildAndItsDropoutsAreFound() {
        val file = File(root, "3.0/20261209T012900Z-4171.jsonl")
        val records = recordsOf(file)
        val header = records.first() as HeaderRecord
        assertEquals("Asia/Bangkok", header.timeZone)
        assertEquals(AppBuild(commit = "762c3d1637f107c70bdab1cbd62f291f97cb3336", uncommittedChanges = false), header.build)
        val streams = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR)
        val found = streamDropoutsIn(records.asSequence())
        assertEquals(streams, found.ended.map { it.stream }.toSet())
        assertEquals(streams, found.open.map { it.stream }.toSet())
        val text = file.readText()
        assertEquals(3, Regex("\\{\"type\":\"dropout\"").findAll(text).count())
        assertTrue("\"open_dropouts\":[{" in text)
    }

    /**
     * The recording of schema 4.0, made on an emulator with the fake sensor as 3.0's was (see the
     * README): no record of a dropout, open or not, and its dropouts, Bluetooth switched off and on and
     * off again at Stop, found from its events and frames, a stream each time (decision `0127`).
     */
    @Test
    fun theSchema4RecordingHoldsNoRecordOfItsDropoutsAndTheyAreFound() {
        val file = File(root, "4.0/20261209T221503Z-9008.jsonl")
        val records = recordsOf(file)
        val header = records.first() as HeaderRecord
        assertEquals("4.0", header.schema)
        assertEquals("Asia/Bangkok", header.timeZone)
        assertEquals(AppBuild(commit = "38a525d631394543712a1f32176eb3f5b2037e16", uncommittedChanges = false), header.build)
        val text = file.readText()
        assertTrue("dropout" !in text)
        assertEquals(EndRecord(wallMs = 1796854513544, monoNs = 97869466800, reason = "user_stop"), records.last())
        val found = streamDropoutsIn(records.asSequence())
        val streams = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR)
        assertEquals(listOf(streams, streams), listOf(found.ended, found.open).map { dropouts -> dropouts.map { it.stream }.toSet() })
        assertTrue("${found.ended + found.open}", (found.ended + found.open).all { it.reason == RawEvents.DISCONNECTED })
        assertEquals(2, dropoutsIn(file).count)
    }

    @Test
    fun aRealDropoutIsShownWhereItsEventsAndFramesPutIt() {
        val shown = readLive().snapshot()

        // Two dropouts, the second still open at Stop, where the three gap records each used to count one.
        assertEquals(2, shown.dropouts)
        assertEquals(RawEvents.DISCONNECTED, shown.connection)
        assertTrue(shown.ended)
        // Each waveform's gap, from its last sample before to its first after, on the sensor's clock.
        assertEquals(listOf(SensorGap(599_618_666_366_266_076, 599_618_679_007_121_408)), shown.ecgGaps)
        assertEquals(listOf(SensorGap(599_618_666_361_901_980, 599_618_678_997_717_504)), shown.accGaps)
        // Heart rate breaks at each disconnection, so no line joins the values either side. The first
        // disconnection is read before heart rate's dropout ends, which then adds no second break.
        assertEquals(listOf(301_367_966_930_808, 301_397_817_789_390), shown.heartRateTrend.breaks())
        assertTrue("heart rates read: ${shown.heartRateTrend.size}", shown.heartRateTrend.size > 40)
    }

    /**
     * The part in which ECG lost one frame and the accelerometer 11 while connected (see the README),
     * read as the monitor reads it (decision `0126`): each hole is a gap, from the last sample before it,
     * and the frame after it is drawn as its samples were taken, a period apart up to its own timestamp,
     * where they were drawn spread back over the hole two periods apart with no gap, and the holes are one
     * dropout, beside the wait for the sensor the part starts with.
     */
    @Test
    fun framesLostWhileConnectedAreShownAsAGapAndTheFrameAfterThemAsTaken() {
        val file = File(root, "lost-frames/1.2/20261128T121407Z-ea1f.jsonl")
        val lines = file.readLines()
        val decode = RawDecoders.forHeaderLine(lines.first(), file)
        val model = MonitorModel(keepNs = 60_000_000_000L)
        lines.forEach { model.accept(decode(it)) }
        val shown = model.snapshot()

        assertEquals(2, shown.dropouts)
        val ecg = shown.ecg.tNs
        val steps = ecg.toList().zipWithNext { a, b -> b - a }
        val period = 1e9 / 130
        // One step is the hole, its gap's, and every other one ECG's period, the frame after the hole's too.
        val hole = steps.indexOfFirst { it > 2 * period }
        assertTrue("no hole in ${steps.size} steps", hole >= 0)
        // The gap starts where the SDK spread the frame back to, the last sample before it to within the
        // 128 ns a `double` rounds the SDK's stamps to, and ends at the frame's first sample as taken.
        val gap = shown.ecgGaps.single()
        assertEquals(ecg[hole].toDouble(), gap.fromTNs.toDouble(), 256.0)
        assertEquals(ecg[hole + 1], gap.toTNs)
        assertEquals(74 * period, steps[hole].toDouble(), 74 * period * 0.001)
        steps.filterIndexed { i, _ -> i != hole }.forEach { assertEquals(period, it.toDouble(), period * 0.002) }
        assertEquals(2, shown.accGaps.size)
    }

    /**
     * Whether the device's Bluetooth is off is read from the file, line by line as the running segment
     * is read, so Main's card, the monitor and the notification say so while it is (decision `0061`),
     * even after frames were received, as here, where nothing more can be until it is on again.
     */
    @Test
    fun theDevicesBluetoothSwitchedOffIsReadWhereTheFileSaysSoAndSaidInPlaceOfTheReadings() {
        val lines = bluetoothOff.readLines().filter { it.isNotEmpty() }
        val decode = RawDecoders.forHeaderLine(lines.first(), bluetoothOff)
        val model = MonitorModel()
        var off = false
        val switches = mutableListOf<Pair<Int, Boolean>>()
        lines.forEachIndexed { index, line ->
            model.accept(decode(line))
            val snapshot = model.snapshot()
            if (snapshot.bluetoothOff != off) {
                off = snapshot.bluetoothOff
                switches += index + 1 to off
                val content = NotificationContent.of(snapshot, snapshot.lastFrameMonoNs ?: 0, readFailed = false, screenOn = true)
                assertEquals("line ${index + 1}", off, content.readingsGiveWay)
                assertFalse("frames came before line ${index + 1}", content.waiting)
            }
        }
        // Off, on six seconds later, and off again until Stop (see the README).
        assertEquals(listOf(257 to true, 261 to false, 432 to true), switches)
    }

    /**
     * A finished recording, and a running one's earlier segments, are read by other code than the
     * running segment (`readSegments`), which passes over waveform frames undecoded, though with the
     * same rules for connection, battery and dropouts and the same indexer; on the same file the two
     * must agree.
     */
    @Test
    fun aFinishedRecordingReadsARealDropoutAsTheLiveReaderDoes() {
        val live = readLive().snapshot()
        val recording = RecordingIndex.read(bluetoothOff.parentFile!!).recordings.single()
        assertEquals(SegmentEnding.Ended("user_stop"), recording.ending)

        val model = MonitorModel()
        val read = readRecordingTrends(model, recording)
        val earlier = model.snapshot()

        assertEquals(0, read.unreadable)
        val segment = read.read.single()
        val streams = setOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR)
        // Bluetooth was off at Stop, which the file's last ble_power says. ECG's and motion's periods are
        // learned from their first frames, stamped at 130 and 200 Hz, by which holes are told (decision `0126`).
        assertEquals(
            CaptureStateAt(
                RawEvents.DISCONNECTED,
                batteryPercentage = 100,
                dropouts = DropoutState(
                    count = 2,
                    delivered = streams,
                    out = streams,
                    startNs = recording.segments.single().header.start.monoNs,
                    periodsNs = mapOf(RawStreams.ECG to 7_692_307L, RawStreams.ACC to 5_000_002L),
                    // Each stream out at the end from where it went out, as the end's `open_gaps` lists it.
                    open = listOf(
                        StreamDropout(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 301397520279807),
                        StreamDropout(RawStreams.ACC, RawEvents.DISCONNECTED, fromMonoNs = 301397777519442, fromTNs = 599618696230356880),
                        StreamDropout(RawStreams.ECG, RawEvents.DISCONNECTED, fromMonoNs = 301397314265380, fromTNs = 599618695839207684),
                    ).associateBy { it.stream },
                ),
                bluetoothOff = true,
            ),
            segment.timeline.stateAt(segment.endNs),
        )
        val running = mappedAsRunning(bluetoothOff)
        assertSameTimeline(lineTimes(bluetoothOff), running.timeline, segment.timeline)
        assertEquals(running.endNs, segment.endNs)
        assertEquals(live.heartRateTrend.breaks(), earlier.heartRateTrend.breaks())
        for ((name, ofLive, ofEarlier) in listOf(
            Triple("heart rate", live.heartRateTrend, earlier.heartRateTrend),
            Triple("RR", live.rrTrend, earlier.rrTrend),
        )) {
            assertEquals(name, ofLive.size, ofEarlier.size)
            assertEquals(name, ofLive.tNs.take(ofLive.size), ofEarlier.tNs.take(ofEarlier.size))
            assertEquals(name, ofLive.values.take(ofLive.size), ofEarlier.values.take(ofEarlier.size))
        }
    }
}
