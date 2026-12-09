package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.capture.StopCause
import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.receivedAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileFilter

class RecordingIndexTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    private fun header(session: String, startWallMs: Long, continues: String? = null): HeaderRecord =
        Samples.header.copy(segment = session, start = Stamp(startWallMs, startWallMs * 1_000_000), continues = continues)

    private fun write(session: String, vararg records: RawRecord, tail: String = ""): File =
        File(folder.root, "$session.jsonl").apply { writeText(records.joinToString("") { RawCodec.encode(it) + "\n" } + tail) }

    private fun end(wallMs: Long) = EndRecord(wallMs = wallMs, monoNs = wallMs * 1_000_000, reason = "user_stop")

    private fun ecgAt(wallMs: Long) = Samples.ecg.copy(wallMs = wallMs, monoNs = wallMs * 1_000_000)

    private fun connecting(wallMs: Long) = EventRecord(wallMs = wallMs, monoNs = wallMs * 1_000_000, event = RawEvents.CONNECTING)

    @Test
    fun aResumedCaptureIsOneRecordingAndAFileWhoseStartIsGoneIsAnother() {
        // 5794 continues 3af1; 31fd continues 250d, and the part of ea1f continues a992, neither of which is
        // among the references.
        val list = RecordingIndex.read(File(reference, "1.2"))
        assertEquals(emptyList<UnreadableFile>(), list.unreadable)
        assertEquals(
            listOf(listOf("20261128T121407Z-ea1f"), listOf("20261127T152036Z-31fd"), listOf("20261127T131351Z-3af1", "20261127T131715Z-5794")),
            list.recordings.map { r ->
                r.segments.map { it.id }
            },
        )

        val (part, forceStopped, updated) = list.recordings
        assertTrue(part.beginningMissing)
        assertTrue(forceStopped.beginningMissing)
        assertEquals(StopCause.FORCE_STOPPED, StopCause.of((forceStopped.ending as SegmentEnding.Noted).note.exit))

        assertFalse(updated.beginningMissing)
        assertEquals(1, updated.interruptions)
        assertEquals(1795785231133, updated.startWallMs)
        // The last file's last line, an acc frame, not its ending note's time of writing.
        assertEquals(1795785476415, updated.lastWallMs)
        assertEquals(1795785476415 - 1795785231133, updated.durationMs)
        assertEquals(264164L + 371760L, updated.bytes)
        assertEquals(StopCause.UPDATED, StopCause.of((updated.ending as SegmentEnding.Noted).note.exit))
        assertEquals("20261127T131715Z-5794", (updated.ending as SegmentEnding.Noted).note.segment)
    }

    @Test
    fun aCaptureClosedByTheAppEndedWithItsReasonAndLastsUntilItsEndRecord() {
        // The sensor never connected: a header, two events and the end record.
        val list = RecordingIndex.read(File(reference, "1.0"))
        val recording = list.recordings.single()
        assertEquals(SegmentEnding.Ended("user_stop"), recording.ending)
        assertEquals(1795774043467 - 1795773863631, recording.durationMs)
        assertEquals("Polar H10 A1B2C3D4", recording.sensor.name)
    }

    @Test
    fun aTornLastLineIsNotTheLastMomentAndAFileWithoutEndOrNoteIsOpen() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000), ecgAt(5000), tail = """{"type":"ecg","wall_ms":9000,""")
        val file = RecordingIndex.read(folder.root).recordings.single().segments.single()
        assertEquals(Stamp(5000, 5_000_000_000), file.last)
        assertEquals(SegmentEnding.Open, file.ending)
    }

    @Test
    fun aFileWithOnlyItsHeaderLastsNoTime() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000))
        val recording = RecordingIndex.read(folder.root).recordings.single()
        assertEquals(null, recording.segments.single().last)
        assertEquals(0L, recording.durationMs)
    }

    @Test
    fun anEndingNoteThatCannotBeReadIsSaidSoAndAReadableOneIsUsed() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000), ecgAt(2000))
        File(folder.root, "20261127T090000Z-0001.ending.json").writeText("not a note\n")
        write("20261127T100000Z-0002", header("20261127T100000Z-0002", 9000), ecgAt(9500))
        val note = EndingNote(segment = "20261127T100000Z-0002", notedWallMs = 9900)
        File(folder.root, "20261127T100000Z-0002.ending.json").writeText(RawCodec.encode(note) + "\n")

        val (newer, older) = RecordingIndex.read(folder.root).recordings
        assertEquals(SegmentEnding.Noted(note), newer.ending)
        assertTrue(older.ending is SegmentEnding.NoteUnreadable)
    }

    /**
     * A segment the app ended itself, whose `end` record a full device kept out, is said as ended for the
     * reason the app kept, as the offer and the notice say it, not by its note, which can only say how the
     * process ended, here not at all: a cause unknown (decision `0081`). Others are read as before.
     */
    @Test
    fun aSegmentWhoseEndTheAppKeptEndedForThatReasonWhateverItsNoteSays() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000), ecgAt(2000))
        write("20261127T100000Z-0002", header("20261127T100000Z-0002", 9000), ecgAt(9500))
        for (segment in listOf("20261127T090000Z-0001", "20261127T100000Z-0002")) {
            File(folder.root, "$segment.ending.json").writeText(RawCodec.encode(EndingNote(segment = segment, notedWallMs = 9900)) + "\n")
        }
        val endedByApp = mapOf("20261127T090000Z-0001" to "error", "20261127T080000Z-0000" to "service_destroyed")
        val (other, ended) = RecordingIndex.read(folder.root, endedByApp).recordings
        assertEquals(SegmentEnding.Ended("error"), ended.ending)
        assertEquals(SegmentEnding.Noted(EndingNote(segment = "20261127T100000Z-0002", notedWallMs = 9900)), other.ending)
    }

    @Test
    fun filesThatCannotBeReadAreReportedAndTheRestStillListed() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000), end(2000))
        File(folder.root, "20261127T100000Z-0002.jsonl").writeText("")
        File(folder.root, "20261127T110000Z-0003.jsonl").writeText(RawCodec.encode(header("20261127T110000Z-0003", 3000).copy(schema = "9.0")) + "\n")
        File(folder.root, "notes.txt").writeText("not a recording")

        val list = RecordingIndex.read(folder.root)
        assertEquals(listOf("20261127T090000Z-0001"), list.recordings.map { it.id })
        assertEquals(listOf("20261127T100000Z-0002.jsonl", "20261127T110000Z-0003.jsonl"), list.unreadable.map { it.file.name })
    }

    /**
     * A file beside a segment and named after it, as a derived overlay in JSON Lines would be, is not
     * a recording of its own, and not one that cannot be read either: only `<segment>.jsonl` is.
     */
    @Test
    fun aFileNamedAfterASegmentIsNotTakenForASegment() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000), end(2000))
        File(folder.root, "20261127T090000Z-0001.rpeaks.jsonl").writeText("{\"type\":\"rpeak\",\"t_ns\":1}\n")
        val list = RecordingIndex.read(folder.root)
        assertEquals(listOf("20261127T090000Z-0001"), list.recordings.map { it.id })
        assertEquals(emptyList<UnreadableFile>(), list.unreadable)
    }

    /**
     * `File.listFiles` gives null for a directory that does not exist and "if an I/O error occurs"
     * (SDK 37 source). Only the first is a raw directory with no recordings yet; the second used to
     * read as one too, so Main said "No recordings yet".
     */
    @Test
    fun aRawDirectoryThatCannotBeListedIsReportedRatherThanTakenForNoRecordings() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000), end(2000))
        val unlistable = object : File(folder.root.path) {
            override fun listFiles(filter: FileFilter?): Array<File>? = null
        }
        val list = RecordingIndex.read(unlistable)
        assertEquals(emptyList<Recording>(), list.recordings)
        assertEquals(listOf(folder.root.path), list.unreadable.map { it.file.path })

        assertEquals(RecordingList.EMPTY, RecordingIndex.read(File(folder.root, "not made yet")))
    }

    @Test
    fun recordingsAreNewestFirstAndEachChainKeepsItsFilesOldestFirst() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000), ecgAt(1500))
        write(
            "20261127T091000Z-0002",
            header("20261127T091000Z-0002", 2000, continues = "20261127T090000Z-0001"),
            connecting(2100),
            ecgAt(2400),
            ecgAt(2500),
        )
        write("20261127T092000Z-0003", header("20261127T092000Z-0003", 3000, continues = "20261127T091000Z-0002"), end(3500))
        write("20261127T093000Z-0004", header("20261127T093000Z-0004", 4000), end(4500))

        val recordings = RecordingIndex.read(folder.root).recordings
        assertEquals(
            listOf(listOf("20261127T093000Z-0004"), listOf("20261127T090000Z-0001", "20261127T091000Z-0002", "20261127T092000Z-0003")),
            recordings.map { r -> r.segments.map { it.id } },
        )
        assertEquals(2, recordings[1].interruptions)
        // From 1500, the first segment's last line, to 2000, the second's start; and from 2500 to 3000.
        // Each interruption ended at the resumed segment's first frame, 1900 ms in all, which counted
        // its wait for the sensor however short. The app was capturing through that wait, which counts
        // as a dropout once it has lasted a minute, as at Start (decision `0078`).
        assertEquals(1000L, recordings[1].interruptedMs)
        assertEquals(SegmentEnding.Ended("user_stop"), recordings[1].ending)
        assertEquals(2500L, recordings[1].durationMs)
        assertEquals(0L, recordings[0].interruptedMs)
    }

    /**
     * An interruption lasts from a segment's last line to the resumed segment's start, while the app was
     * stopped. In the reference pair the resumed segment's first frame, a heart rate, came 4.7 s after
     * its header: that wait was counted into the interruption, 178,608 ms, until decision `0078` counted
     * a wait for a first frame only once it has lasted a minute, as a dropout, after a resume as at Start.
     */
    @Test
    fun anInterruptionLastsUntilTheResumedSegmentsStart() {
        val updated = RecordingIndex.read(File(reference, "1.2")).recordings.single { it.segments.size == 2 }
        val (before, after) = updated.segments
        val firstFrame = RawReader(after.file).lines().use { lines ->
            lines.asSequence().mapNotNull { (it.decoded as? RawLine.Record)?.record }.first { it is HrRecord || it is EcgRecord || it is AccRecord }
        }
        assertTrue("the header is not the first frame", firstFrame.receivedAt()!!.wallMs - after.header.start.wallMs > 4_000)
        assertEquals(after.header.start.wallMs - before.lastWallMs, updated.interruptedMs)
        assertEquals(173_939L, updated.interruptedMs)
    }

    /**
     * The sensor off from a resume until Stop five hours later: the interruption is the second the app was
     * stopped for, and the five hours are a dropout of the resumed segment (`DropoutsTest`), where they
     * used to be counted into the interruption.
     */
    @Test
    fun aResumedSegmentThatNeverReceivedAnythingAddsNothingToTheInterruption() {
        val hour = 3_600_000L
        val resumedAt = hour + 1_000
        write("20261127T010000Z-0001", header("20261127T010000Z-0001", 0), ecgAt(hour))
        val resumed = write(
            "20261127T020000Z-0002",
            header("20261127T020000Z-0002", resumedAt, continues = "20261127T010000Z-0001"),
            connecting(resumedAt + 100),
            end(resumedAt + 5 * hour),
        )
        assertEquals(1_000L, RecordingIndex.read(folder.root).recordings.single().interruptedMs)
        assertEquals(Dropouts(count = 1, lostNs = 5 * hour * 1_000_000), dropoutsIn(resumed))
    }

    @Test
    fun anInterruptionAcrossTheClockBeingSetBackCountsAsNoTimeRatherThanLessThanNone() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 5000), ecgAt(6000))
        write("20261127T091000Z-0002", header("20261127T091000Z-0002", 4000, continues = "20261127T090000Z-0001"), end(4500))
        val recording = RecordingIndex.read(folder.root).recordings.single()
        assertEquals(1, recording.interruptions)
        assertEquals(0L, recording.interruptedMs)
    }

    @Test
    fun twoFilesContinuingOneAndALoopOfContinuesLoseNoFile() {
        write("20261127T090000Z-0001", header("20261127T090000Z-0001", 1000))
        write("20261127T091000Z-0002", header("20261127T091000Z-0002", 2000, continues = "20261127T090000Z-0001"))
        write("20261127T092000Z-0003", header("20261127T092000Z-0003", 3000, continues = "20261127T090000Z-0001"))
        write("20261127T100000Z-0004", header("20261127T100000Z-0004", 5000, continues = "20261127T101000Z-0005"))
        write("20261127T101000Z-0005", header("20261127T101000Z-0005", 6000, continues = "20261127T100000Z-0004"))

        val sessions = RecordingIndex.read(folder.root).recordings.map { r -> r.segments.map { it.id } }
        assertEquals(
            listOf(
                listOf("20261127T100000Z-0004", "20261127T101000Z-0005"),
                listOf("20261127T092000Z-0003"),
                listOf("20261127T091000Z-0002"),
                listOf("20261127T090000Z-0001"),
            ),
            sessions,
        )
    }
}
