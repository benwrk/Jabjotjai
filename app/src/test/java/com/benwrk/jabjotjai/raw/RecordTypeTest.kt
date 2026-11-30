package com.benwrk.jabjotjai.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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

    @Test
    fun aGapIsToldButHasNoMonoField() = assertTold(Samples.gap, RecordType.GAP, null)

    @Test
    fun anEndIsToldWithItsReceiveTimeNotItsOpenGaps() = assertTold(Samples.end, RecordType.END, Samples.end.monoNs)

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
        for (line in listOf("", "not json", "{ \"type\": \"hr\"}", "{\"wall_ms\":1,\"type\":\"hr\"}", "{\"type\":\"annotation\"}", "{\"type\":\"hrv\"}")) {
            assertNull(line, RecordType.of(line))
        }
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
