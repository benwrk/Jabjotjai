package com.benwrk.jabjotjai.raw

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The time base (decision `0108`, `TimeBase.kt`) on the reference recordings, of every schema the app
 * has written (see their README).
 */
class TimeBaseTest {

    private val root = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    private val recordings = root.walk().filter { it.name.endsWith(".jsonl") }.sortedBy { it.path }.toList()

    /** [file]'s lines that read as records, each with the record it reads as; a retired line is not one. */
    private fun recordLines(file: File): List<Pair<String, RawRecord>> {
        val lines = file.readLines().filter { it.isNotEmpty() }
        val decode = RawDecoders.forHeaderLine(lines.first(), file)
        return lines.mapNotNull { line -> (decode(line) as? RawLine.Record)?.let { line to it.record } }
    }

    private fun recordsOf(path: String): List<RawRecord> = recordLines(File(root, path)).map { it.second }

    /**
     * Every record of every schema is timed as its line says: on the device's monotonic clock by its
     * `mono_ns`, a header by its start's, and received at its `wall_ms` and `mono_ns`, where a header has
     * no receive time, only its start.
     */
    @Test
    fun everyRecordOfEverySchemaIsTimedAsItsLineSays() {
        val schemas = mutableSetOf<String>()
        var records = 0
        for (file in recordings) {
            for ((line, record) in recordLines(file)) {
                val json = Json.parseToJsonElement(line).jsonObject
                val stamped = if (record is HeaderRecord) json.getValue("start").jsonObject else json
                val stamp = Stamp(stamped.getValue("wall_ms").jsonPrimitive.long, stamped.getValue("mono_ns").jsonPrimitive.long)
                assertEquals("${file.name}: $line", stamp.monoNs, record.timeMonoNs())
                assertEquals("${file.name}: $line", stamp.takeUnless { record is HeaderRecord }, record.receivedAt())
                records++
            }
            schemas += file.parentFile!!.name
        }
        assertEquals(setOf("1.0", "1.1", "1.2", "2.0", "2.1", "3.0", "4.0"), schemas)
        assertTrue("$records records", records > 2_000)
    }

    /**
     * The segment an update stopped and the one that resumed it, one start-up of the device: one
     * monotonic clock, so nothing moves the earlier onto the later's. From the last ECG frame of one to the
     * first of the next both device clocks moved 180.668 s (decision `0108`). Had the device restarted
     * between them, the later one's monotonic clock would count from that restart, and the earlier is
     * moved across by the difference in its two clocks' offsets, landing as far before the later one's
     * start as it lay on their one clock, to within the wall clock's millisecond.
     */
    @Test
    fun theSegmentsAnUpdateCutApartShareOneClockAndARestartBetweenThemWouldMoveTheEarlierAcross() {
        val earlier = recordsOf("1.2/20261127T131351Z-3af1.jsonl")
        val later = recordsOf("1.2/20261127T131715Z-5794.jsonl")
        val earlierHeader = earlier.first() as HeaderRecord
        val laterHeader = later.first() as HeaderRecord
        assertEquals("3af1's segment", laterHeader.continues, earlierHeader.segment)
        assertEquals(0L, clockShiftNs(earlierHeader, laterHeader))

        val lastEcg = earlier.last { it is EcgRecord }
        val firstEcg = later.first { it is EcgRecord }
        assertEquals(180.668, (firstEcg.timeMonoNs() - lastEcg.timeMonoNs()) / 1e9, 0.0005)
        assertEquals(180_668L, checkNotNull(firstEcg.receivedAt()).wallMs - checkNotNull(lastEcg.receivedAt()).wallMs)

        // The later segment's header as if the device had started 5 s before it.
        val restarted = laterHeader.copy(start = laterHeader.start.copy(monoNs = 5_000_000_000L))
        val shiftNs = clockShiftNs(earlierHeader, restarted)
        assertNotEquals(0L, shiftNs)
        val moved = lastEcg.shiftedBy(shiftNs)
        val beforeNs = laterHeader.start.monoNs - lastEcg.timeMonoNs()
        assertEquals(beforeNs.toDouble(), (restarted.start.monoNs - moved.timeMonoNs()).toDouble(), 1_000_000.0)
        assertEquals(lastEcg.receivedAt()?.wallMs, moved.receivedAt()?.wallMs)
        assertEquals((lastEcg as EcgRecord).tNs, (moved as EcgRecord).tNs)
    }

    /**
     * A record of every type and schema moved onto another segment's clock moves on the device's
     * monotonic clock alone: its wall-clock time and the sensor's times stay as they were, as does
     * everything else it holds; moved by nothing, it is the record itself, not a copy.
     */
    @Test
    fun aRecordMovedOntoAnotherSegmentsClockMovesOnItsMonotonicClockAlone() {
        val types = mutableSetOf<String>()
        for (file in recordings) {
            for ((_, record) in recordLines(file)) {
                assertSame(record, record.shiftedBy(0))
                val moved = record.shiftedBy(-7)
                assertEquals("${file.name}: $record", record.timeMonoNs() - 7, moved.timeMonoNs())
                assertEquals("${file.name}: $record", withoutMonoNs(record), withoutMonoNs(moved))
                types += record::class.simpleName.orEmpty()
            }
        }
        assertEquals(setOf("HeaderRecord", "EventRecord", "EcgRecord", "AccRecord", "HrRecord", "EndRecord"), types)
    }

    /** [record] as written, with its time on the device's monotonic clock left out. */
    private fun withoutMonoNs(record: RawRecord): JsonObject {
        val json = Json.parseToJsonElement(RawCodec.encode(record)).jsonObject
        val start = json["start"]?.jsonObject?.let { JsonObject(it - "mono_ns") }
        return JsonObject(json - "mono_ns" + listOfNotNull(start?.let { "start" to it }))
    }

    /**
     * Each waveform of every recording placed as the monitor places it: by the least delay between a
     * frame's last sample and its arrival over the frames of the last 30 s, counted afresh after each of
     * its stream's dropouts, as the stream comes back (decision `0130`), so never later than a frame
     * arrived. Worked out here again by brute force, over every frame of the stretch so far.
     */
    @Test
    fun eachWaveformIsPlacedByTheLeastDelayOverTheLast30SecondsOfItsStretch() {
        var frames = 0
        var startedAfresh = 0
        for (file in recordings) {
            val records = recordLines(file).map { it.second }
            for (stream in listOf(RawStreams.ECG, RawStreams.ACC)) {
                val map = ArrivalDelay()
                // The stretch's frames so far: when each arrived, and its delay.
                val stretch = mutableListOf<Pair<Long, Long>>()
                val tracker = DropoutTracker(
                    onStreamBack = { dropout ->
                        if (dropout.stream == stream) {
                            map.startAfresh()
                            stretch.clear()
                            startedAfresh++
                        }
                    },
                )
                var newestTNs: Long? = null
                for (record in records) {
                    tracker.accept(record)
                    val (tNs, monoNs) = when {
                        stream == RawStreams.ECG && record is EcgRecord -> record.tNs to record.monoNs
                        stream == RawStreams.ACC && record is AccRecord -> record.tNs to record.monoNs
                        else -> continue
                    }
                    val lastTNs = tNs.lastOrNull() ?: continue
                    if (newestTNs.let { it != null && lastTNs < it }) stretch.clear()
                    newestTNs = lastTNs
                    stretch += monoNs to monoNs - lastTNs
                    val leastNs = stretch.filter { (receivedNs, _) -> receivedNs >= monoNs - WINDOW_NS }.minOf { it.second }
                    assertEquals("${file.name}: $stream frame received at $monoNs", leastNs, map.take(lastTNs, monoNs))
                    assertTrue("${file.name}: $stream frame received at $monoNs placed after it", lastTNs + leastNs <= monoNs)
                    frames++
                }
            }
        }
        assertTrue("$frames frames", frames > 1_500)
        // ECG and motion back from the dropout that ends in each of 1.2's part of `ea1f`, 2.1, 3.0 and 4.0.
        assertEquals(8, startedAfresh)
    }

    /** A frame that came through quickly sets the least delay for 30 s after it arrived, and no longer. */
    @Test
    fun theLeastDelayCountsForThirtySecondsAfterItsFrameArrivedAndThenNoLonger() {
        val second = 1_000_000_000L
        val quick = 10_000_000L
        val usual = 50_000_000L
        val map = ArrivalDelay()
        map.take(lastSampleTNs = 0, receivedMonoNs = quick)
        assertEquals(quick, map.take(lastSampleTNs = 20 * second, receivedMonoNs = 20 * second + usual))

        // Exactly 30 s after the quick frame arrived, it still counts.
        val atThirty = 30 * second + quick
        assertEquals(quick, map.take(lastSampleTNs = atThirty - usual, receivedMonoNs = atThirty))

        // A nanosecond later it has gone, and the frames since, each 50 ms on the way, are all there is.
        val after = atThirty + 1
        assertEquals(usual, map.take(lastSampleTNs = after - usual, receivedMonoNs = after))
    }

    /**
     * Started afresh, or by the sensor's times going back, the map holds only the frames since: a quick
     * frame before is forgotten.
     */
    @Test
    fun startedAfreshOrByTheSensorsTimesGoingBackTheMapHoldsOnlyTheFramesSince() {
        val map = ArrivalDelay()
        map.take(lastSampleTNs = 1_000, receivedMonoNs = 1_010)
        assertEquals(10L, map.take(lastSampleTNs = 2_000, receivedMonoNs = 2_300))
        map.startAfresh()
        assertEquals(400L, map.take(lastSampleTNs = 3_000, receivedMonoNs = 3_400))
        assertEquals(400L, map.take(lastSampleTNs = 4_000, receivedMonoNs = 4_500))
        // The sensor's clock started again from its default, back behind the 4_000 before.
        assertEquals(4_900L, map.take(lastSampleTNs = 100, receivedMonoNs = 5_000))
    }

    private companion object {
        const val WINDOW_NS = 30_000_000_000L
    }
}
