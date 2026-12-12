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
        // docs/raw-format.md "Schema 2.0"); a fresh recording leaves out `continues`. Schema 3.0 added
        // `build` after `app` and `time_zone` after `start` (decisions 0079 and 0103); 4.0 and 4.1 left it as
        // it was, but for the version it names.
        assertEquals(
            """{"type":"header","schema":"4.1","segment":"20261127T091530Z-3f9a","app":"0.1.0 (1000)",""" +
                """"build":{"commit":"0123456789abcdef0123456789abcdef01234567","uncommitted_changes":false},""" +
                """"sdk":"9.0.0","device":{"make":"samsung","model":"SM-S931B","android":"16","api":36},""" +
                """"start":{"wall_ms":1795766523219,"mono_ns":81234567890123},"time_zone":"Asia/Bangkok",""" +
                """"sensor":{"id":"A1B2C3D4","name":"Polar H10 A1B2C3D4","address":"00:11:22:33:44:55"},""" +
                """"sensor_epoch":"2000-01-01"}""",
            RawCodec.encode(Samples.header),
        )
    }

    /** A build from a tree with changes not committed says so; one made outside a git checkout names no build at all. */
    @Test
    fun aHeadersBuildSaysWhetherTheTreeHadChangesAndIsLeftOutWithoutACheckout() {
        val changed = RawCodec.encode(Samples.header.copy(build = AppBuild(Samples.header.build!!.commit, uncommittedChanges = true)))
        assertTrue(changed, changed.contains(""""build":{"commit":"0123456789abcdef0123456789abcdef01234567","uncommitted_changes":true},"sdk""""))
        val outside = RawCodec.encode(Samples.header.copy(build = null))
        assertTrue(outside, outside.contains(""""app":"0.1.0 (1000)","sdk":"9.0.0""""))
        assertTrue(outside, "build" !in outside)
    }

    /** `BuildConfig` gives an empty commit for a build made outside a git checkout (decision `0104`). */
    @Test
    fun theBuildConfigsCommitAndChangesMakeTheHeadersBuild() {
        val commit = "0123456789abcdef0123456789abcdef01234567"
        assertEquals(AppBuild(commit, uncommittedChanges = true), AppBuild.of(commit, uncommittedChanges = true))
        assertEquals(AppBuild(commit, uncommittedChanges = false), AppBuild.of(commit, uncommittedChanges = false))
        assertEquals(null, AppBuild.of("", uncommittedChanges = false))
    }

    /**
     * A 2.x header has no `build` or `time_zone`, so either in one is a field 2.x did not have, skipped
     * as any other it did not know rather than read as 3.0's (decision `0006`); a 1.x header likewise.
     */
    @Test
    fun anOlderHeadersBuildAndTimeZoneAreSkippedAsFieldsItDidNotHave() {
        val stray = RawCodec.encode(Samples.header.copy(schema = "2.1"))
        val strayInOne = stray.replace("\"segment\"", "\"session\"").replace("\"device\"", "\"phone\"").replace("\"2.1\"", "\"1.2\"")
        for ((schema, line) in listOf(RawSchema(2, 1) to stray, RawSchema(1, 2) to strayInOne)) {
            val header = (requireNotNull(RawDecoders.forSchema(schema))(line) as RawLine.Record).record as HeaderRecord
            assertEquals("$schema", Samples.header.copy(schema = "$schema", build = null, timeZone = null), header)
        }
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
            """{"type":"ending","schema":"4.1","segment":"20261127T091530Z-3f9a","noted_wall_ms":1795770000000,""" +
                """"last_line":{"wall_ms":1795769000000,"mono_ns":81300000000000},""" +
                """"exit":{"reason":"LOW_MEMORY","reason_code":3,"wall_ms":1795769000500}}""",
            text,
        )
        assertEquals(note, RawCodec.decodeEnding(text))
        assertEquals(null, RawCodec.decodeEnding("""{"type":"header"}"""))
    }

    /** Why the app ended a segment whose `end` it could not write, beside the segment from schema 4.1 (decision `0140`). */
    @Test
    fun anUnwrittenEndIsWrittenWithTheDocumentedFieldNamesAndReadBack() {
        val end = UnwrittenEnd(
            segment = "20261127T091530Z-3f9a",
            reason = "error",
            ended = Stamp(wallMs = 1795769000000, monoNs = 81300000000000),
            notedWallMs = 1795769000100,
        )
        val text = RawCodec.encode(end)
        assertEquals(
            """{"type":"unwritten_end","schema":"4.1","segment":"20261127T091530Z-3f9a","reason":"error",""" +
                """"ended":{"wall_ms":1795769000000,"mono_ns":81300000000000},"noted_wall_ms":1795769000100}""",
            text,
        )
        assertEquals(end, RawCodec.decodeUnwrittenEnd(text))
        // One moved from the app's preferences, kept there by 0.13.0 or earlier, has no time of its end.
        val moved = """{"type":"unwritten_end","schema":"4.1","segment":"20261127T091530Z-3f9a","reason":"error","noted_wall_ms":5}"""
        assertEquals(end.copy(ended = null, notedWallMs = 5), RawCodec.decodeUnwrittenEnd(moved))
        assertEquals(null, RawCodec.decodeUnwrittenEnd(RawCodec.encode(EndingNote(segment = "20261127T091530Z-3f9a", notedWallMs = 5))))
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
            """"sensor":{"id":"A1B2C3D4","name":"Polar H10 A1B2C3D4"},"sensor_epoch":"2000-01-01"}"""
        val decode = requireNotNull(RawDecoders.forSchema(RawSchema(1, 0)))
        val header = (decode(schema10) as RawLine.Record).record as HeaderRecord
        assertEquals("s", header.segment)
        assertEquals(Device(make = "samsung", model = "SM-S931B", android = "17", api = 37), header.device)
        assertEquals(Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = null), header.sensor)
        // The file keeps the schema it was written in.
        assertEquals("1.0", header.schema)
        // Read as the schema written now, the same line lacks the fields it requires.
        assertTrue(RawCodec.decode(schema10) is RawLine.Malformed)
    }

    /**
     * Schema 4.0 has no `dropout` record and no `end.open_dropouts` (decision `0127`): every reader
     * finds the dropouts from the events and frames, so a 3.0 file's are read as [RawLine.Retired], told
     * apart from a type the build does not know and from a damaged line, and its `end` without them.
     */
    @Test
    fun aSchema3DropoutIsRetiredAndAnEndsOpenDropoutsPassedOver() {
        val decode = requireNotNull(RawDecoders.forSchema(RawSchema(3, 0)))
        // Lines from the reference recording of schema 3.0, word for word: ECG's dropout, and the end that
        // Bluetooth off left open.
        val dropout = """{"type":"dropout","stream":"ecg","reason":"disconnected","from_mono_ns":13753073528800,"to_mono_ns":13756450941900,""" +
            """"from_t_ns":599641518213842896,"to_t_ns":599641521028089600}"""
        val end = """{"type":"end","wall_ms":1796779749958,"mono_ns":13760627115400,"reason":"user_stop","open_dropouts":[""" +
            """{"stream":"hr","reason":"disconnected","from_mono_ns":13760156534100},""" +
            """{"stream":"acc","reason":"disconnected","from_mono_ns":13760234793700,"from_t_ns":599641525408156202},""" +
            """{"stream":"ecg","reason":"disconnected","from_mono_ns":13760359289000,"from_t_ns":599641525510910322}]}"""
        assertEquals(RawLine.Retired("dropout"), decode(dropout))
        assertEquals(RawLine.Record(EndRecord(wallMs = 1796779749958, monoNs = 13760627115400, reason = "user_stop")), decode(end))
        // Read as 4.0, the same line is of a type it does not know.
        assertEquals(RawLine.Unknown("dropout"), RawCodec.decode(dropout))
    }

    /**
     * Schema 3.0 renamed the `gap` record to `dropout` and the `end` record's `open_gaps` to
     * `open_dropouts` (decision `0079`), and 4.0 has neither (decision `0127`): a 2.x file keeps its
     * names, its `gap` is retired by its own name, and its `end` read without its open ones.
     */
    @Test
    fun aSchema2GapIsRetiredAndAnEndsOpenGapsPassedOver() {
        val decode = requireNotNull(RawDecoders.forSchema(RawSchema(2, 1)))
        // Lines from the reference recording of schema 2.1, word for word: heart rate's gap, which
        // has no sensor time, the accelerometer's, which has, and the end that Bluetooth off left open.
        val hrGap = """{"type":"gap","stream":"hr","reason":"disconnected","from_mono_ns":301367521339193,"to_mono_ns":301379522912730}"""
        val accGap = """{"type":"gap","stream":"acc","reason":"stream_error","from_mono_ns":301367907046537,"to_mono_ns":301380668103824,""" +
            """"from_t_ns":599618666361901980,"to_t_ns":599618678997717504}"""
        val end = """{"type":"end","wall_ms":1796054632251,"mono_ns":301408637736000,"reason":"user_stop","open_gaps":[""" +
            """{"stream":"hr","reason":"disconnected","from_mono_ns":301397520279807},""" +
            """{"stream":"acc","reason":"disconnected","from_mono_ns":301397777519442,"from_t_ns":599618696230356880},""" +
            """{"stream":"ecg","reason":"disconnected","from_mono_ns":301397314265380,"from_t_ns":599618695839207684}]}"""

        assertEquals(RawLine.Retired("gap"), decode(hrGap))
        assertEquals(RawLine.Retired("gap"), decode(accGap))
        assertEquals(RawLine.Record(EndRecord(wallMs = 1796054632251, monoNs = 301408637736000, reason = "user_stop")), decode(end))
    }

    @Test
    fun aSchema1GapIsRetiredAndAnEndsOpenGapsPassedOver() {
        val decode = requireNotNull(RawDecoders.forSchema(RawSchema(1, 2)))
        // A line of a schema-1.2 recording on the test phone, 20261128T121407Z-ea1f, word for word: ECG
        // failed as the device's Bluetooth was switched off.
        val ecgGap = """{"type":"gap","stream":"ecg","reason":"stream_error","from_mono_ns":115381971246734,"to_mono_ns":115394757789698,""" +
            """"from_t_ns":599622726585906960,"to_t_ns":599622738818950272}"""
        assertEquals(RawLine.Retired("gap"), decode(ecgGap))
        // No 1.x recording kept ends with a gap still open, so this end is made up, in 1.x's names.
        val end = """{"type":"end","wall_ms":1,"mono_ns":2,"reason":"user_stop","open_gaps":[{"stream":"hr","reason":"disconnected","from_mono_ns":1}]}"""
        assertEquals(RawLine.Record(EndRecord(wallMs = 1, monoNs = 2, reason = "user_stop")), decode(end))
    }

    /**
     * A record type is known, and retired, by the line's own schema: a 2.x or 1.x line typed `dropout`
     * holds what that schema did not have, and is skipped as any unknown type is, as a 3.0 or 4.0 line
     * typed `gap` and a 4.0 line typed `dropout` are, rather than retired; only a type the line's own
     * schema had is.
     */
    @Test
    fun aTypeIsKnownAndRetiredByTheNamesOfTheLinesOwnSchema() {
        val dropout = """{"type":"dropout","stream":"hr","reason":"disconnected","from_mono_ns":1,"to_mono_ns":2}"""
        val gap = """{"type":"gap","stream":"hr","reason":"disconnected","from_mono_ns":1,"to_mono_ns":2}"""
        for (schema in listOf(RawSchema(1, 2), RawSchema(2, 1))) {
            assertEquals("$schema", RawLine.Unknown("dropout"), requireNotNull(RawDecoders.forSchema(schema))(dropout))
        }
        for (schema in listOf(RawSchema(3, 0), RawSchema(4, 0))) {
            assertEquals("$schema", RawLine.Unknown("gap"), requireNotNull(RawDecoders.forSchema(schema))(gap))
        }
        assertEquals(RawLine.Unknown("dropout"), requireNotNull(RawDecoders.forSchema(RawSchema(4, 0)))(dropout))
        // An end with both lists' names, of either schema, is read without them.
        val end = """{"type":"end","wall_ms":1,"mono_ns":2,"reason":"user_stop",""" +
            """"open_gaps":[{"stream":"hr","reason":"disconnected","from_mono_ns":3}],""" +
            """"open_dropouts":[{"stream":"ecg","reason":"disconnected","from_mono_ns":5}]}"""
        for (schema in listOf(RawSchema(1, 2), RawSchema(2, 1), RawSchema(3, 0), RawSchema(4, 0))) {
            assertEquals("$schema", RawLine.Record(EndRecord(wallMs = 1, monoNs = 2, reason = "user_stop")), requireNotNull(RawDecoders.forSchema(schema))(end))
        }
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

    /**
     * From schema 4.0 the end lists no dropouts still open, `open_dropouts` in 3.0 and `open_gaps`
     * before: the segment's events and frames say which streams were out at its end (decision `0127`).
     */
    @Test
    fun endWritesItsTimeAndReasonAndNoDropouts() {
        assertEquals(
            """{"type":"end","wall_ms":3,"mono_ns":4,"reason":"user_stop"}""",
            RawCodec.encode(Samples.end),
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
        assertEquals(setOf("header", "event", "ecg", "acc", "hr", "end"), names)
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
            RawCodec.decode("""{"type":"end","wall_ms":1,"mono_ns":2,"reason":"user_stop","open_dropouts":[],"added_later":true}"""),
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
        build = AppBuild(commit = "0123456789abcdef0123456789abcdef01234567", uncommittedChanges = false),
        sdk = "9.0.0",
        device = Device(make = "samsung", model = "SM-S931B", android = "16", api = 36),
        start = Stamp(wallMs = 1795766523219, monoNs = 81234567890123),
        timeZone = "Asia/Bangkok",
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
    val end = EndRecord(wallMs = 3, monoNs = 4, reason = "user_stop")
    val oneOfEach: List<RawRecord> = listOf(header, disconnected, ecg, acc, hr, end)
}
