// Every assertion here puts the expected value first. The IDE takes the call under test, given
// literals, for the expected value, and would swap them.
@file:Suppress("KotlinMisorderedAssertEqualsArguments")

package com.benwrk.jabjotjai.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The encoded text is the file format, so these tests assert on exact strings: a renamed field or
 * a changed unit has to fail here, not in a reader months later.
 */
class RawCodecTest {

    @Test
    fun headerIsWrittenWithTypeFirstAndTheDocumentedFieldNames() {
        // Schema 2.0 renamed 1.x's `session` to `segment` and `phone` to `device` (decision 0022,
        // docs/raw-format.md "Schema 2.0"); a fresh recording leaves out `continues`. Written as 2.1
        // since that added the silence events (decision 0028), which change no field here.
        assertEquals(
            """{"type":"header","schema":"2.1","segment":"20261127T091530Z-3f9a","app":"0.1.0 (1000)",""" +
                """"sdk":"9.0.0","device":{"make":"samsung","model":"SM-S931B","android":"16","api":36},""" +
                """"start":{"wall_ms":1795766523219,"mono_ns":81234567890123},""" +
                """"sensor":{"id":"A1B2C3D4","name":"Polar H10 A1B2C3D4","address":"00:11:22:33:44:55"},""" +
                """"sensor_epoch":"2000-01-01"}""",
            RawCodec.encode(Samples.header),
        )
    }

    @Test
    fun aResumedSegmentsHeaderNamesTheSegmentItContinues() {
        val header = Samples.header.copy(continues = "20261127T080000Z-0a1b")
        val text = RawCodec.encode(header)
        assertTrue(text, text.endsWith(""""sensor_epoch":"2000-01-01","continues":"20261127T080000Z-0a1b"}"""))
        assertEquals(RawLine.Record(header), RawCodec.decode(text))
    }

    @Test
    fun anEndingNoteIsWrittenWithTheDocumentedFieldNamesAndReadBack() {
        val note = EndingNote(
            segment = "20261127T091530Z-3f9a",
            notedWallMs = 1795770000000,
            lastLine = Stamp(wallMs = 1795769000000, monoNs = 81300000000000),
            exit = ProcessExit(reason = "LOW_MEMORY", reasonCode = 3, wallMs = 1795769000500),
        )
        val text = RawCodec.encode(note)
        assertEquals(
            """{"type":"ending","schema":"2.1","segment":"20261127T091530Z-3f9a","noted_wall_ms":1795770000000,""" +
                """"last_line":{"wall_ms":1795769000000,"mono_ns":81300000000000},""" +
                """"exit":{"reason":"LOW_MEMORY","reason_code":3,"wall_ms":1795769000500}}""",
            text,
        )
        assertEquals(note, RawCodec.decodeEnding(text))
        assertEquals(null, RawCodec.decodeEnding("""{"type":"header"}"""))
    }

    @Test
    fun aSchema1EndingNoteReadsWithItsSessionAsTheSegment() {
        // A note the app wrote on the test phone in schema 1.2, word for word.
        val schema12 = """{"type":"ending","schema":"1.2","session":"20261127T131351Z-3af1",""" +
            """"noted_wall_ms":1795785263429,"last_line":{"wall_ms":1795785261506,"mono_ns":32038443329713},""" +
            """"exit":{"reason":"PACKAGE_UPDATED","reason_code":16,"wall_ms":1795785261536,""" +
            """"description":"stop com.benwrk.jabjotjai due to killDueToPackageUpdate"}}"""
        val note = requireNotNull(RawCodec.decodeEnding(schema12))
        assertEquals("20261127T131351Z-3af1", note.segment)
        assertEquals("1.2", note.schema)
        assertEquals(16, note.exit?.reasonCode)
    }

    @Test
    fun aSchema10HeaderReadsWithItsNewNamesAndWithoutAnAddress() {
        val schema10 = """{"type":"header","schema":"1.0","session":"s","app":"0.1.0 (1000)","sdk":"9.0.0",""" +
            """"phone":{"make":"samsung","model":"SM-S931B","android":"17","api":37},"start":{"wall_ms":1,"mono_ns":2},""" +
            """"sensor":{"id":"600D732D","name":"Polar H10 600D732D"},"sensor_epoch":"2000-01-01"}"""
        val decode = requireNotNull(RawDecoders.forSchema(RawSchema(1, 0)))
        val header = (decode(schema10) as RawLine.Record).record as HeaderRecord
        assertEquals("s", header.segment)
        assertEquals(Device(make = "samsung", model = "SM-S931B", android = "17", api = 37), header.device)
        assertEquals(Sensor(id = "600D732D", name = "Polar H10 600D732D", address = null), header.sensor)
        // The file keeps the schema it was written in.
        assertEquals("1.0", header.schema)
        // Read as 2.0, the same line lacks the fields 2.0 requires.
        assertTrue(RawCodec.decode(schema10) is RawLine.Malformed)
    }

    @Test
    fun aSchema1DeviceInfoEventReadsAsSensorInfoAndOtherEventsAsTheyAre() {
        val decode = requireNotNull(RawDecoders.forSchema(RawSchema(1, 2)))
        // Lines from the reference recordings of schemas 1.1 and 1.0, word for word.
        val info = """{"type":"event","wall_ms":1795778487984,"mono_ns":25264921463860,"event":"device_info",""" +
            """"key":"SYSTEM_ID_HEX","value":"001122FFFE334455"}"""
        assertEquals(
            EventRecord(wallMs = 1795778487984, monoNs = 25264921463860, event = RawEvents.SENSOR_INFO, key = "SYSTEM_ID_HEX", value = "001122FFFE334455"),
            (decode(info) as RawLine.Record).record,
        )
        val power = """{"type":"event","wall_ms":1795773863640,"mono_ns":20640577592290,"event":"ble_power","value":"on"}"""
        assertEquals(RawCodec.decode(power), decode(power))
        assertEquals(RawLine.Record(Samples.ecg), decode(RawCodec.encode(Samples.ecg)))
    }

    @Test
    fun sensorInfoIsWrittenUnderItsSchema2Name() {
        assertEquals(
            """{"type":"event","wall_ms":1,"mono_ns":2,"event":"sensor_info","key":"SYSTEM_ID_HEX","value":"001122FFFE334455"}""",
            RawCodec.encode(EventRecord(wallMs = 1, monoNs = 2, event = RawEvents.SENSOR_INFO, key = "SYSTEM_ID_HEX", value = "001122FFFE334455")),
        )
    }

    @Test
    fun ecgKeepsNanosecondTimestampsThatADoubleCannotHold() {
        // 849043934117459201 is odd and above 2^59, so a reader that goes through a double rounds
        // it to a multiple of 128. The file and this codec must keep it exactly.
        val text = RawCodec.encode(Samples.ecg)
        assertEquals(
            """{"type":"ecg","wall_ms":1795766523300,"mono_ns":81234647890123,""" +
                """"t_ns":[849043934117459201,849043934125151508],"uV":[-120,1543]}""",
            text,
        )
        assertEquals(RawLine.Record(Samples.ecg), RawCodec.decode(text))
    }

    @Test
    fun accWritesEachAxisInMilliG() {
        assertEquals(
            """{"type":"acc","wall_ms":1,"mono_ns":2,"t_ns":[10,15],""" +
                """"x_mG":[-12,-10],"y_mG":[998,1001],"z_mG":[40,38]}""",
            RawCodec.encode(Samples.acc),
        )
    }

    @Test
    fun hrKeepsBothTheRawAndTheConvertedIntervals() {
        assertEquals(
            """{"type":"hr","wall_ms":1,"mono_ns":2,"bpm":62,"rr_1024":[991,1003],"rr_ms":[968,979],""" +
                """"rr_available":true,"contact":true,"contact_supported":true,"corrected_bpm":0,"ppg_quality":0}""",
            RawCodec.encode(Samples.hr),
        )
    }

    @Test
    fun eventLeavesOutTheFieldsThatDoNotApply() {
        assertEquals(
            """{"type":"event","wall_ms":1,"mono_ns":2,"event":"disconnected",""" +
                """"reason":"CONNECTION_LOST","recovery":"RETRY_CONNECTION","gatt_status":8}""",
            RawCodec.encode(Samples.disconnected),
        )
    }

    @Test
    fun settingsEventListsWhatWasOfferedAndWhatWasRequested() {
        assertEquals(
            """{"type":"event","wall_ms":1,"mono_ns":2,"event":"settings","stream":"acc",""" +
                """"available":{"rate_hz":[25,50,100,200],"range_g":[2,4,8]},"selected":{"rate_hz":200,"range_g":8}}""",
            RawCodec.encode(Samples.settings),
        )
    }

    /** Schema 2.1 (decision `0028`, docs/raw-format.md "Schema 2.1"). */
    @Test
    fun aSilentStreamAndItsReturnAreWrittenAsEvents() {
        assertEquals(
            """{"type":"event","wall_ms":1,"mono_ns":2,"event":"stream_silent","stream":"hr","since_mono_ns":3}""",
            RawCodec.encode(EventRecord(wallMs = 1, monoNs = 2, event = RawEvents.STREAM_SILENT, stream = RawStreams.HR, sinceMonoNs = 3)),
        )
        assertEquals(
            """{"type":"event","wall_ms":1,"mono_ns":2,"event":"stream_heard","stream":"hr"}""",
            RawCodec.encode(EventRecord(wallMs = 1, monoNs = 2, event = RawEvents.STREAM_HEARD, stream = RawStreams.HR)),
        )
    }

    @Test
    fun gapWithoutSensorTimeLeavesItOut() {
        assertEquals(
            """{"type":"gap","stream":"hr","reason":"disconnected","from_mono_ns":100,"to_mono_ns":900}""",
            RawCodec.encode(GapRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 100, toMonoNs = 900)),
        )
    }

    @Test
    fun endWritesAnEmptyGapListRatherThanLeavingItOut() {
        assertEquals(
            """{"type":"end","wall_ms":1,"mono_ns":2,"reason":"user_stop","open_gaps":[]}""",
            RawCodec.encode(EndRecord(wallMs = 1, monoNs = 2, reason = "user_stop")),
        )
    }

    @Test
    fun everyRecordTypeSurvivesARoundTrip() {
        for (record in Samples.oneOfEach) {
            assertEquals(RawLine.Record(record), RawCodec.decode(RawCodec.encode(record)))
        }
    }

    @Test
    fun knownTypesAreExactlyTheRecordSubtypes() {
        val subtypes = RawRecord.serializer().descriptor.getElementDescriptor(1)
        val names = (0 until subtypes.elementsCount).map(subtypes::getElementName).toSet()
        assertEquals(names, RawCodec.knownTypes)
        assertEquals(setOf("header", "event", "ecg", "acc", "hr", "gap", "end"), names)
        assertEquals(names, Samples.oneOfEach.map { typeOf(RawCodec.encode(it)) }.toSet())
    }

    @Test
    fun aTypeFromANewerSchemaIsReportedAsUnknown() {
        assertEquals(RawLine.Unknown("annotation"), RawCodec.decode("""{"type":"annotation","text":"x"}"""))
    }

    @Test
    fun aFieldFromANewerSchemaIsSkipped() {
        assertEquals(
            RawLine.Record(EndRecord(wallMs = 1, monoNs = 2, reason = "user_stop")),
            RawCodec.decode("""{"type":"end","wall_ms":1,"mono_ns":2,"reason":"user_stop","open_gaps":[],"added_later":true}"""),
        )
    }

    @Test
    fun brokenLinesAreReportedAsMalformedNotDropped() {
        val broken = listOf(
            "",
            """{"type":"ecg",""",
            "[1,2]",
            """{"wall_ms":1}""",
            """{"type":7}""",
            """{"type":"hr","wall_ms":1}""",
            // Two timestamps but one sample: refused by the record's own check.
            """{"type":"ecg","wall_ms":1,"mono_ns":2,"t_ns":[1,2],"uV":[5]}""",
        )
        for (line in broken) {
            val decoded = RawCodec.decode(line)
            assertTrue("expected Malformed for <$line> but got $decoded", decoded is RawLine.Malformed)
            assertEquals(line, (decoded as RawLine.Malformed).text)
        }
    }

    private fun typeOf(line: String): String = Regex("^\\{\"type\":\"([a-z]+)\"").find(line)!!.groupValues[1]
}

/** One realistic instance of each record type, shared by the raw tests. */
internal object Samples {
    val header = HeaderRecord(
        schema = RAW_SCHEMA,
        segment = "20261127T091530Z-3f9a",
        app = "0.1.0 (1000)",
        sdk = "9.0.0",
        device = Device(make = "samsung", model = "SM-S931B", android = "16", api = 36),
        start = Stamp(wallMs = 1795766523219, monoNs = 81234567890123),
        sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
        sensorEpoch = "2000-01-01",
    )
    val ecg = EcgRecord(
        wallMs = 1795766523300,
        monoNs = 81234647890123,
        tNs = listOf(849043934117459201, 849043934125151508),
        uV = listOf(-120, 1543),
    )
    val acc = AccRecord(
        wallMs = 1,
        monoNs = 2,
        tNs = listOf(10, 15),
        xMg = listOf(-12, -10),
        yMg = listOf(998, 1001),
        zMg = listOf(40, 38),
    )
    val hr = HrRecord(
        wallMs = 1,
        monoNs = 2,
        bpm = 62,
        rr1024 = listOf(991, 1003),
        rrMs = listOf(968, 979),
        rrAvailable = true,
        contact = true,
        contactSupported = true,
        correctedBpm = 0,
        ppgQuality = 0,
    )
    val disconnected = EventRecord(
        wallMs = 1,
        monoNs = 2,
        event = RawEvents.DISCONNECTED,
        reason = "CONNECTION_LOST",
        recovery = "RETRY_CONNECTION",
        gattStatus = 8,
    )
    val settings = EventRecord(
        wallMs = 1,
        monoNs = 2,
        event = RawEvents.SETTINGS,
        stream = RawStreams.ACC,
        available = linkedMapOf("rate_hz" to listOf(25, 50, 100, 200), "range_g" to listOf(2, 4, 8)),
        selected = linkedMapOf("rate_hz" to 200, "range_g" to 8),
    )
    val gap = GapRecord(
        stream = RawStreams.ECG,
        reason = RawEvents.DISCONNECTED,
        fromMonoNs = 100,
        toMonoNs = 900,
        fromTNs = 849043934117459201,
        toTNs = 849043934917459201,
    )
    val end = EndRecord(
        wallMs = 3,
        monoNs = 4,
        reason = "user_stop",
        openGaps = listOf(GapRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 100)),
    )
    val oneOfEach: List<RawRecord> = listOf(header, disconnected, ecg, acc, hr, gap, end)
}
