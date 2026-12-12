package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class NothingRecordedTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    private fun only(directory: File): Recording = RecordingIndex.read(directory).recordings.single()

    private fun write(session: String, vararg lines: String) {
        File(folder.root, "$session.jsonl").writeText(lines.joinToString("") { it + "\n" })
    }

    private fun line(record: RawRecord) = RawCodec.encode(record)

    private val first = "20261127T090000Z-0001"
    private val second = "20261127T091000Z-0002"
    private fun header(session: String, continues: String? = null) =
        line(Samples.header.copy(segment = session, start = Stamp(1000, 1), continues = continues))

    private val end = line(EndRecord(wallMs = 2000, monoNs = 2, reason = "user_stop"))

    @Test
    fun aCaptureWhoseStrapNeverConnectedRecordedNothing() {
        // A header, ble_power and connecting events, and the end record (1.0 reference).
        assertTrue(nothingRecorded(only(File(reference, "1.0"))))
    }

    @Test
    fun aCaptureWithFramesRecordedSomething() {
        assertFalse(nothingRecorded(only(File(reference, "1.1"))))
    }

    @Test
    fun anyOneKindOfFrameAloneIsSomethingRecorded() {
        for (frame in listOf(Samples.ecg, Samples.acc, Samples.hr)) {
            write(first, header(first), line(frame), end)
            assertFalse(frame.toString(), nothingRecorded(only(folder.root)))
        }
    }

    @Test
    fun aResumedCaptureWithFramesOnlyInItsEarlierFileRecordedSomething() {
        write(first, header(first), line(Samples.ecg))
        write(second, header(second, continues = first), line(Samples.disconnected), end)
        assertFalse(nothingRecorded(only(folder.root)))
    }

    @Test
    fun aResumedCaptureWithNoFrameInAnyFileRecordedNothing() {
        write(first, header(first), line(Samples.disconnected))
        write(second, header(second, continues = first), end)
        assertTrue(nothingRecorded(only(folder.root)))
    }

    @Test
    fun aLineThatCannotBeReadOrIsOfAnUnknownTypeIsNotTakenForNothing() {
        write(first, header(first), "not json", end)
        assertFalse(nothingRecorded(only(folder.root)))
        write(first, header(first), """{"type":"ppg","wall_ms":1,"mono_ns":2}""", end)
        assertFalse(nothingRecorded(only(folder.root)))
    }

    private fun anEmptyAndAFramedRecording(): Pair<Recording, Recording> {
        write(first, header(first), line(Samples.disconnected), end)
        write(second, header(second), line(Samples.ecg), end)
        val recordings = RecordingIndex.read(folder.root).recordings
        return recordings.single { it.segments.first().header.segment == first } to recordings.single { it.segments.first().header.segment == second }
    }

    /** Main marks only these, and greys out their View (`docs/spec.md` `nothing-recorded-marked`). */
    @Test
    fun onlyTheRecordingsThatHoldNothingAreMarked() {
        val (empty, framed) = anEmptyAndAFramedRecording()
        assertEquals(setOf(empty.id), idsWithNothingRecorded(listOf(empty, framed)))
    }

    /**
     * A recording that cannot be read to tell is not marked as holding nothing, which a failed read
     * does not show, and the failure is reported rather than passed over.
     */
    @Test
    fun aRecordingThatCannotBeReadToTellIsNotMarkedAndIsReported() {
        val (empty, framed) = anEmptyAndAFramedRecording()
        val unknown = mutableListOf<String>()
        val marked = idsWithNothingRecorded(
            listOf(empty, framed),
            holdsNothing = { if (it == empty) throw IOException("cannot be read") else nothingRecorded(it) },
            onUnknown = { recording, _ -> unknown += recording.id },
        )
        assertEquals(emptySet<String>(), marked)
        assertEquals(listOf(empty.id), unknown)
    }
}
