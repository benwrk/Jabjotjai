package com.benwrk.jabjotjai.raw

import com.benwrk.jabjotjai.monitor.EarlierChain
import com.benwrk.jabjotjai.monitor.MonitorModel
import com.benwrk.jabjotjai.monitor.TrendSnapshot
import com.benwrk.jabjotjai.monitor.earlierSegments
import com.benwrk.jabjotjai.monitor.readEarlierTrends
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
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

    @Test
    fun everyLineOfEveryRecordingReadsAsARecordOfTheSchemaItsFolderNames() {
        assertEquals(7, recordings.size)
        for (file in recordings) {
            val lines = file.readLines().filter { it.isNotEmpty() }
            val decode = RawDecoders.forHeaderLine(lines.first(), file)
            val decoded = lines.map(decode)
            assertEquals("${file.name}: lines that did not read as records", emptyList<RawLine>(), decoded.filterNot { it is RawLine.Record })
            val header = (decoded.first() as RawLine.Record).record as HeaderRecord
            assertEquals(file.name, file.parentFile!!.name, header.schema)
            assertEquals(file.name, file.nameWithoutExtension, header.segment)
        }
    }

    /**
     * Decoding skips a field the record classes do not have (`ignoreUnknownKeys`), so a field dropped
     * from a class, or renamed, would still decode and would silently go missing from what the app
     * reads. Writing each record back and comparing it with the line it came from finds that. The
     * comparison is of JSON values, not text, because the order of an object's fields means nothing;
     * `RawCodecTest` pins the exact text the current schema writes. A 1.x line is compared as
     * [Schema1] renames it, since that is the record the app reads it as.
     */
    @Test
    fun everyLineOfEveryRecordingWritesBackTheFieldsItWasReadFrom() {
        for (file in recordings) {
            val lines = file.readLines().filter { it.isNotEmpty() }
            val decode = RawDecoders.forHeaderLine(lines.first(), file)
            val renamed = requireNotNull(RawDecoders.schemaOf(lines.first())).major == 1
            lines.forEachIndexed { index, line ->
                val record = (decode(line) as RawLine.Record).record
                val stored = Json.parseToJsonElement(line).jsonObject.let { if (renamed) Schema1.upgrade(it) else it }
                assertEquals("${file.name} line ${index + 1}", stored, Json.parseToJsonElement(RawCodec.encode(record)))
            }
        }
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
        val dir = File(root, "1.2")
        val current = requireNotNull(RawTail.readHeader(File(dir, "20261127T131715Z-5794.jsonl")))
        assertEquals(listOf("20261127T131351Z-3af1.jsonl"), earlierSegments(dir, current).segments.map { it.first.name })

        val model = MonitorModel()
        readEarlierTrends(model, dir, current)
        val trend = model.snapshot().heartRateTrend
        val values = trend.values.take(trend.size)
        // Heart rates from the earlier segment, then the break that keeps them from this segment's own.
        assertTrue("earlier heart rates read: ${values.size}", values.count { it != TrendSnapshot.BREAK } > 10)
        assertEquals(TrendSnapshot.BREAK, values.last())
    }

    @Test
    fun aSegmentWhoseEarlierSegmentIsNotKeptHasNothingToReachBackTo() {
        val dir = File(root, "1.2")
        val current = requireNotNull(RawTail.readHeader(File(dir, "20261127T152036Z-31fd.jsonl")))
        // The segment it continues is not among the reference recordings, so the chain breaks there.
        assertEquals(EarlierChain(segments = emptyList(), brokenAt = current.continues), earlierSegments(dir, current))
    }
}
