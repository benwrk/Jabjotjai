package com.benwrk.jabjotjai.raw

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The dropouts the app finds from a segment's events and frames ([streamDropoutsIn], [DropoutTracker])
 * are the ones capture wrote as `dropout` records, `gap` before schema 3.0, until 4.0 stopped writing
 * them (decision `0127`), every field and in the same order, and those an `end` record listed as open.
 */
class DerivedDropoutsTest {

    private val root = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    /** A `dropout` or `gap` record's fields, or one of an `end`'s open ones, read from the line's own text, as no reader reads them. */
    private fun JsonObject.asDropout() = StreamDropout(
        stream = getValue("stream").jsonPrimitive.content,
        reason = getValue("reason").jsonPrimitive.content,
        fromMonoNs = getValue("from_mono_ns").jsonPrimitive.long,
        toMonoNs = get("to_mono_ns")?.jsonPrimitive?.longOrNull,
        fromTNs = get("from_t_ns")?.jsonPrimitive?.longOrNull,
        toTNs = get("to_t_ns")?.jsonPrimitive?.longOrNull,
    )

    /** The dropouts [file] holds as records, and those its `end` lists as open; null for a file with no `end`. */
    private fun written(file: File): Pair<List<StreamDropout>, List<StreamDropout>?> {
        val objects = file.readLines().filter { it.isNotEmpty() }.map { Json.parseToJsonElement(it).jsonObject }
        val records = objects.filter { it.getValue("type").jsonPrimitive.content in setOf("dropout", "gap") }.map { it.asDropout() }
        val end = objects.last().takeIf { it.getValue("type").jsonPrimitive.content == "end" }
        val open = end?.let { (it["open_dropouts"] ?: it["open_gaps"])?.jsonArray?.map { item -> item.jsonObject.asDropout() } ?: emptyList() }
        return records to open
    }

    /**
     * In every reference recording, 3.0's written by app 0.13 on an emulator among them, the dropouts
     * found are what its records and its `end` record's open ones say, every field and in the same
     * order. Over the 203 segments kept outside the repository, schemas 1.0 to 2.1, the same held for all
     * 45 records, written by apps 0.7.0 to 0.12.0, and the open ones of all 84 `end` records (decision
     * `0126`, Open). A 4.0 file holds neither; the instrumented `RecordingWithFakeSensorTest` checks the
     * dropouts found in one the app writes against what a 3.0 build wrote.
     */
    @Test
    fun theDropoutsFoundInEveryReferenceRecordingAreTheRecordsItHolds() {
        var compared = 0
        var openCompared = 0
        for (file in root.walk().filter { it.name.endsWith(".jsonl") }.sortedBy { it.path }) {
            val records = RawReader(file).lines().use { lines -> lines.asSequence().mapNotNull { (it.decoded as? RawLine.Record)?.record }.toList() }
            val found = streamDropoutsIn(records.asSequence())
            val (writtenRecords, writtenOpen) = written(file)
            assertEquals(file.path, writtenRecords, found.ended)
            compared += writtenRecords.size
            writtenOpen?.let {
                assertEquals(file.path, it, found.open)
                openCompared += it.size
            }
        }
        // Not vacuous: the three of 2.1, of 3.0 and of 1.2's part of 20261128T121407Z-ea1f, and the three
        // open at the end of 2.1 and of 3.0.
        assertEquals(9, compared)
        assertEquals(6, openCompared)
    }

    /** A rule that differed from capture's would not pass: a `stream_error` taking out every stream, as a disconnection does. */
    @Test
    fun aStreamErrorTakesOutOnlyItsOwnStream() {
        val found = streamDropoutsIn(
            sequenceOf(
                Samples.hr.copy(monoNs = 1),
                Samples.ecg.copy(monoNs = 2),
                EventRecord(wallMs = 0, monoNs = 3, event = RawEvents.STREAM_ERROR, stream = RawStreams.ECG),
                Samples.hr.copy(monoNs = 4),
                Samples.ecg.copy(monoNs = 5),
            ),
        )
        val ecg = Samples.ecg.tNs
        assertEquals(
            listOf(StreamDropout(RawStreams.ECG, RawEvents.STREAM_ERROR, fromMonoNs = 2, toMonoNs = 5, fromTNs = ecg.last(), toTNs = ecg.first())),
            found.ended,
        )
        assertTrue(found.open.isEmpty())
    }
}
