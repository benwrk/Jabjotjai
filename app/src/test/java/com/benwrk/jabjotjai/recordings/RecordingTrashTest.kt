package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class RecordingTrashTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var raw: File
    private lateinit var trashDirectory: File
    private var now = 1_000_000L
    private val keepMs = 30L * 24 * 60 * 60 * 1000
    private lateinit var trash: RecordingTrash

    private val first = "20261127T090000Z-0001"
    private val second = "20261127T091000Z-0002"
    private val other = "20261127T100000Z-0003"

    @Before
    fun setUp() {
        raw = folder.newFolder("raw")
        trashDirectory = File(folder.root, "trash")
        trash = RecordingTrash(raw, trashDirectory, keepMs) { now }
        write(first, Samples.header.copy(session = first, start = Stamp(1000, 1)), Samples.ecg)
        File(raw, "$first.ending.json").writeText(RawCodec.encode(EndingNote(session = first, notedWallMs = 1500)) + "\n")
        write(second, Samples.header.copy(session = second, start = Stamp(2000, 2), continues = first), Samples.ecg, EndRecord(3000, 3, "user_stop"))
        write(other, Samples.header.copy(session = other, start = Stamp(5000, 5)), EndRecord(6000, 6, "user_stop"))
    }

    private fun write(session: String, vararg records: RawRecord) {
        File(raw, "$session.jsonl").writeText(records.joinToString("") { RawCodec.encode(it) + "\n" })
    }

    private fun recording(session: String): Recording = RecordingIndex.read(raw).recordings.single { it.session == session }

    private fun contents(directory: File): Map<String, ByteArray> =
        directory.listFiles().orEmpty().filter { it.isFile }.associate { it.name to it.readBytes() }

    @Test
    fun aDeletedRecordingGoesWholeToTheTrashUnchangedAndTheOthersStay() {
        val before = contents(raw)
        val trashed = trash.trash(recording(first))

        assertEquals(listOf(other), RecordingIndex.read(raw).recordings.map { it.session })
        assertEquals(setOf("$other.jsonl"), contents(raw).keys)
        val moved = contents(trashed.directory)
        assertEquals(setOf("$first.jsonl", "$first.ending.json", "$second.jsonl", RecordingTrash.NOTE), moved.keys)
        for (name in moved.keys - RecordingTrash.NOTE) assertArrayEquals(name, before.getValue(name), moved.getValue(name))

        assertEquals(now, trashed.trashedWallMs)
        assertEquals(listOf(listOf(first, second)), trashed.contents.recordings.map { r -> r.files.map { it.session } })
        assertEquals(listOf(first), trash.list().map { it.session })
    }

    @Test
    fun aRestoredRecordingIsBackAsItWasAndLeavesNothingInTheTrash() {
        val before = contents(raw)
        trash.restore(trash.trash(recording(first)))

        val after = contents(raw)
        assertEquals(before.keys, after.keys)
        for (name in before.keys) assertArrayEquals(name, before.getValue(name), after.getValue(name))
        assertEquals(emptyList<TrashedRecording>(), trash.list())
        assertFalse(File(trashDirectory, first).exists())
    }

    @Test
    fun restoringOverAFileOfTheSameNameMovesNothing() {
        val trashed = trash.trash(recording(first))
        File(raw, "$second.jsonl").writeText("in the way\n")
        try {
            trash.restore(trashed)
            fail("restored over a file already there")
        } catch (e: IOException) {
            // Expected.
        }
        assertEquals("in the way\n", File(raw, "$second.jsonl").readText())
        assertFalse(File(raw, "$first.jsonl").exists())
        assertTrue(File(trashed.directory, "$first.jsonl").isFile)
    }

    @Test
    fun aRecordingIsDeletedForGoodOnlyOnceItHasBeenInTheTrashForTheWholeTime() {
        trash.trash(recording(first))
        now += 10
        trash.trash(recording(other))

        now = 1_000_000L + keepMs - 1
        assertEquals(0, trash.purge())
        assertEquals(listOf(other, first), trash.list().map { it.session })

        now = 1_000_000L + keepMs
        assertEquals(1, trash.purge())
        assertEquals(listOf(other), trash.list().map { it.session })
        assertFalse(File(trashDirectory, first).exists())
    }

    @Test
    fun deletingForGoodRemovesTheRecordingAndItsNote() {
        val trashed = trash.trash(recording(other))
        trash.deleteForGood(trashed)
        assertFalse(trashed.directory.exists())
        assertEquals(listOf(first), RecordingIndex.read(raw).recordings.map { it.session })
    }

    @Test
    fun aDeleteFinishedLaterKeepsTheTimeTheRecordingFirstWent() {
        // A delete cut short after the first file: the rest is listed with its start missing.
        val directory = File(trashDirectory, first).apply { mkdirs() }
        File(directory, RecordingTrash.NOTE).writeText("""{"type":"trashed","session":"$first","trashed_wall_ms":42}""" + "\n")
        RecordingTrash.filesOf(raw, first).forEach { it.renameTo(File(directory, it.name)) }
        val rest = recording(second)
        assertTrue(rest.startMissing)

        // Deleting what is left puts it with the rest, under the first time.
        val trashed = trash.trash(rest)
        assertEquals(42L, trashed.trashedWallMs)
        assertEquals(listOf(listOf(first, second)), trashed.contents.recordings.map { r -> r.files.map { it.session } })
    }

    @Test
    fun aTrashedRecordingWithoutItsNoteGoesByTheDirectorysTime() {
        val trashed = trash.trash(recording(other))
        File(trashed.directory, RecordingTrash.NOTE).delete()
        trashed.directory.setLastModified(7_000L)
        assertEquals(7_000L, trash.list().single().trashedWallMs)
    }
}
