package com.benwrk.jabjotjai.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A reader passes over lines by the type and time [RecordType] and [monoNsOf] find in their text,
 * so each record type is checked against the line [RawCodec.encode] actually writes for it: a
 * change to the order of a record's fields fails here rather than leaving lines silently untold.
 */
class RecordTypeTest {

    private fun assertTold(record: RawRecord, type: RecordType, monoNs: Long?) {
        val line = RawCodec.encode(record)
        assertEquals(line, type, RecordType.of(line))
        assertEquals(line, monoNs, monoNsOf(line))
    }

    @Test
    fun aHeaderIsToldWithItsStart() = assertTold(Samples.header, RecordType.HEADER, Samples.header.start.monoNs)

    @Test
    fun anEcgFrameIsToldWithItsReceiveTime() = assertTold(Samples.ecg, RecordType.ECG, Samples.ecg.monoNs)

    @Test
    fun anAccelerometerFrameIsToldWithItsReceiveTime() = assertTold(Samples.acc.copy(wallMs = 5, monoNs = 6), RecordType.ACC, 6)

    @Test
    fun aHeartRateIsToldWithItsReceiveTime() = assertTold(Samples.hr.copy(wallMs = 5, monoNs = 6), RecordType.HR, 6)

    @Test
    fun anEventIsToldWithItsReceiveTimeNotTheTimeItLooksBackTo() {
        assertTold(Samples.disconnected, RecordType.EVENT, Samples.disconnected.monoNs)
        val silent = EventRecord(wallMs = 5, monoNs = 7_000, event = RawEvents.STREAM_SILENT, stream = RawStreams.ECG, sinceMonoNs = 3_000)
        assertTold(silent, RecordType.EVENT, 7_000)
    }

    /**
     * An older schema's `dropout`, `gap` before 3.0, which no reader reads (decision `0127`), is told as
     * no type, and has no time of its own; lines of the 3.0 and 2.1 reference recordings, word for word.
     */
    @Test
    fun anOlderSchemasDropoutOrGapIsToldAsNoneAndHasNoTime() {
        for (line in listOf(
            """{"type":"dropout","stream":"hr","reason":"disconnected","from_mono_ns":13753160036700,"to_mono_ns":13757190578100}""",
            """{"type":"gap","stream":"hr","reason":"disconnected","from_mono_ns":301367521339193,"to_mono_ns":301379522912730}""",
        )) {
            assertNull(line, RecordType.of(line))
            assertNull(line, monoNsOf(line))
        }
    }

    @Test
    fun anEndIsToldWithItsReceiveTime() = assertTold(Samples.end, RecordType.END, Samples.end.monoNs)

    /** An end of schema 3.0, word for word, is told by its own time, not those of the dropouts it lists. */
    @Test
    fun anOlderEndIsToldWithItsTimeNotItsOpenDropouts() {
        val line = """{"type":"end","wall_ms":1796779749958,"mono_ns":13760627115400,"reason":"user_stop","open_dropouts":[""" +
            """{"stream":"hr","reason":"disconnected","from_mono_ns":13760156534100}]}"""
        assertEquals(RecordType.END, RecordType.of(line))
        assertEquals(13760627115400, monoNsOf(line))
    }

    /** An ending note is a file of its own, never a raw line, but its type starts as an end's does. */
    @Test
    fun anEndingNoteIsNotTakenForAnEnd() {
        val note = RawCodec.encode(EndingNote(segment = Samples.header.segment, notedWallMs = 1, lastLine = Stamp(wallMs = 2, monoNs = 3)))
        assertNull(note, RecordType.of(note))
    }

    @Test
    fun everyTypeTheCodecKnowsCanBeTold() {
        assertEquals(RawCodec.knownTypes, RecordType.entries.map { it.tag }.toSet())
    }

    @Test
    fun aLineThatOpensAnyOtherWayIsToldAsNone() {
        val others =
            listOf(
                "",
                "not json",
                "{ \"type\": \"hr\"}",
                "{\"wall_ms\":1,\"type\":\"hr\"}",
                "{\"type\":\"annotation\"}",
                "{\"type\":\"hrv\"}",
                "{\"type\":\"gaps\"}",
            )
        for (line in others) {
            assertNull(line, RecordType.of(line))
        }
    }

    /** Every line the codec writes is whole, the header's nested objects and an event's text included. */
    @Test
    fun everyLineTheCodecWritesIsOneWholeObject() {
        val noted = EventRecord(wallMs = 5, monoNs = 6, event = RawEvents.DISCONNECTED, reason = "said \"lost\" \\ {here}, [then] gone")
        for (record in listOf(Samples.header, Samples.ecg, Samples.acc, Samples.hr, Samples.disconnected, Samples.end, noted)) {
            val line = RawCodec.encode(record)
            assertTrue(line, isWholeObject(line))
        }
    }

    /** Every line the app's versions have written, so none of them is taken for a damaged one. */
    @Test
    fun everyLineOfTheReferenceRecordingsIsOneWholeObject() {
        val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())
        var lines = 0
        for (file in reference.walk().filter { it.name.endsWith(".jsonl") }) {
            file.forEachLine { line ->
                lines++
                assertTrue("${file.name}: $line", isWholeObject(line))
            }
        }
        // Every one of them read, 1,961 when this was written.
        assertTrue("$lines lines", lines > 1_900)
    }

    /** How storage could damage a line after it was written, which a reader passing over frames undecoded must still notice. */
    @Test
    fun aDamagedLineIsNotWhole() {
        val ecg = RawCodec.encode(Samples.ecg)
        val next = RawCodec.encode(Samples.ecg.copy(monoNs = Samples.ecg.monoNs + 1))
        val damaged = mapOf(
            "zero bytes in the middle" to ecg.substring(0, 40) + "\u0000\u0000\u0000\u0000" + ecg.substring(44),
            "run into the next line" to ecg + next,
            "the start of one and the end of another" to ecg.substring(0, 60) + next.substring(70),
            "cut short" to ecg.dropLast(1),
            "an object closed early" to ecg.replaceFirst("]", "}"),
            "a string left open" to ecg.replaceFirst("\"uV\"", "\"uV"),
            "empty" to "",
        )
        for ((what, line) in damaged) assertFalse("$what: $line", isWholeObject(line))
    }

    @Test
    fun aMonoFieldWithoutDigitsHasNoTime() {
        assertNull(monoNsOf("{\"type\":\"ecg\",\"mono_ns\":\"soon\"}"))
        assertNull(monoNsOf("{\"type\":\"ecg\",\"mono_ns\":"))
    }

    @Test
    fun aMonoFieldTooLargeForALongHasNoTimeRatherThanAWrappedOne() {
        // The largest that fits is read as it is; one digit more, as only a damaged line could hold,
        // would wrap to a negative or smaller time if read on, and place the line wrongly.
        assertEquals(Long.MAX_VALUE, monoNsOf("{\"type\":\"ecg\",\"mono_ns\":9223372036854775807}"))
        assertNull(monoNsOf("{\"type\":\"ecg\",\"mono_ns\":9223372036854775808}"))
        assertNull(monoNsOf("{\"type\":\"ecg\",\"mono_ns\":99999999999999999999}"))
    }
}
