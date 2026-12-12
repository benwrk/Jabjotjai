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
import java.io.FileFilter
import java.io.IOException

class RecordingBinTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var raw: File
    private lateinit var binDirectory: File
    private lateinit var cache: File
    private lateinit var counts: DropoutCounts
    private var now = 1_000_000L
    private val keepMs = 30L * 24 * 60 * 60 * 1000
    private lateinit var bin: RecordingBin

    private val first = "20261127T090000Z-0001"
    private val second = "20261127T091000Z-0002"
    private val other = "20261127T100000Z-0003"

    @Before
    fun setUp() {
        raw = folder.newFolder("raw")
        binDirectory = File(folder.root, "bin")
        cache = File(folder.root, "cache")
        counts = DropoutCounts(cache)
        bin = RecordingBin(raw, binDirectory, counts, keepMs) { now }
        write(first, Samples.header.copy(segment = first, start = Stamp(1000, 1)), Samples.ecg)
        File(raw, "$first.ending.json").writeText(RawCodec.encode(EndingNote(segment = first, notedWallMs = 1500)) + "\n")
        write(second, Samples.header.copy(segment = second, start = Stamp(2000, 2), continues = first), Samples.ecg, EndRecord(3000, 3, "user_stop"))
        write(other, Samples.header.copy(segment = other, start = Stamp(5000, 5)), EndRecord(6000, 6, "user_stop"))
    }

    private fun write(session: String, vararg records: RawRecord) {
        File(raw, "$session.jsonl").writeText(records.joinToString("") { RawCodec.encode(it) + "\n" })
    }

    private fun recording(session: String): Recording = RecordingIndex.read(raw).recordings.single { it.id == session }

    private fun contents(directory: File): Map<String, ByteArray> =
        directory.listFiles().orEmpty().filter { it.isFile }.associate { it.name to it.readBytes() }

    @Test
    fun aDeletedRecordingGoesWholeToTheBinUnchangedAndTheOthersStay() {
        val before = contents(raw)
        val deleted = bin.delete(recording(first))

        assertEquals(listOf(other), RecordingIndex.read(raw).recordings.map { it.id })
        assertEquals(setOf("$other.jsonl"), contents(raw).keys)
        val moved = contents(deleted.directory)
        assertEquals(setOf("$first.jsonl", "$first.ending.json", "$second.jsonl", RecordingBin.NOTE), moved.keys)
        for (name in moved.keys - RecordingBin.NOTE) assertArrayEquals(name, before.getValue(name), moved.getValue(name))

        assertEquals(now, deleted.deletedWallMs)
        assertEquals(listOf(listOf(first, second)), deleted.contents.recordings.map { r -> r.segments.map { it.id } })
        assertEquals(listOf(first), bin.list().map { it.id })
    }

    /** So that what the app keeps of its segments, such as their counts of start-ups (decision `0120`), goes with it. */
    @Test
    fun aRecordingMovedToTheBinIsReportedWithEverySegmentOnceMoved() {
        val reported = mutableListOf<List<String>>()
        val reporting = RecordingBin(
            raw,
            binDirectory,
            counts,
            keepMs,
            binned = { segments ->
                assertFalse("reported only once its files have moved", File(raw, "$second.jsonl").exists())
                reported += segments
            },
            nowWallMs = { now },
        )
        reporting.delete(recording(first))
        assertEquals(listOf(listOf(first, second)), reported)
    }

    @Test
    fun aRestoredRecordingIsBackAsItWasAndLeavesNothingInTheBin() {
        val before = contents(raw)
        bin.restore(bin.delete(recording(first)))

        val after = contents(raw)
        assertEquals(before.keys, after.keys)
        for (name in before.keys) assertArrayEquals(name, before.getValue(name), after.getValue(name))
        assertEquals(emptyList<DeletedRecording>(), bin.list())
        assertFalse(File(binDirectory, first).exists())
    }

    @Test
    fun undoingARestoreKeepsTheTimeTheRecordingFirstWentToTheBin() {
        val firstWent = bin.delete(recording(first))
        bin.restore(firstWent)
        now += 5 * 24 * 60 * 60 * 1000L

        val again = bin.delete(recording(first), deletedWallMs = firstWent.deletedWallMs)

        assertEquals(firstWent.deletedWallMs, again.deletedWallMs)
        assertEquals(bin.keptUntilWallMs(firstWent), bin.keptUntilWallMs(again))
    }

    @Test
    fun aRecordingDeletedWithoutATimeGoesAtTheTimeItIsDeleted() {
        now = 7_000_000L
        assertEquals(7_000_000L, bin.delete(recording(first)).deletedWallMs)
    }

    @Test
    fun restoringOverAFileOfTheSameNameMovesNothing() {
        val deleted = bin.delete(recording(first))
        File(raw, "$second.jsonl").writeText("in the way\n")
        try {
            bin.restore(deleted)
            fail("restored over a file already there")
        } catch (e: IOException) {
            // Expected.
        }
        assertEquals("in the way\n", File(raw, "$second.jsonl").readText())
        assertFalse(File(raw, "$first.jsonl").exists())
        assertTrue(File(deleted.directory, "$first.jsonl").isFile)
    }

    @Test
    fun aRecordingIsDeletedPermanentlyOnlyOnceItHasBeenInTheBinForTheWholeTime() {
        bin.delete(recording(first))
        now += 10
        bin.delete(recording(other))

        now = 1_000_000L + keepMs - 1
        assertEquals(0, bin.purge())
        assertEquals(listOf(other, first), bin.list().map { it.id })

        now = 1_000_000L + keepMs
        assertEquals(1, bin.purge())
        assertEquals(listOf(other), bin.list().map { it.id })
        assertFalse(File(binDirectory, first).exists())
    }

    @Test
    fun aRecordingWhoseTimeInTheBinCannotBeReadIsNeverDeletedPermanently() {
        val deleted = bin.delete(recording(other))
        File(deleted.directory, RecordingBin.NOTE).writeText("not a note\n")
        // What `File.lastModified` gives when it cannot read the directory's time.
        assertTrue(deleted.directory.setLastModified(0))
        assertEquals(0L, bin.list().single().deletedWallMs)

        now = 100L * keepMs
        assertEquals(0, bin.purge())
        assertTrue(deleted.directory.isDirectory)
    }

    @Test
    fun deletingPermanentlyRemovesTheRecordingAndItsNote() {
        val deleted = bin.delete(recording(other))
        bin.deletePermanently(deleted)
        assertFalse(deleted.directory.exists())
        assertEquals(listOf(first), RecordingIndex.read(raw).recordings.map { it.id })
    }

    /**
     * What each segment lost to dropouts, kept in the app's cache once counted, goes with a recording
     * deleted permanently, whether by the user or at the end of its 30 days, rather than staying there
     * with nothing to count. Each count stays while its recording is in the bin, whose rows say it.
     */
    @Test
    fun aRecordingDeletedPermanentlyTakesTheCountsKeptOfItsSegmentsWithIt() {
        for (segment in listOf(first, second, other)) counts.of(File(raw, "$segment.jsonl"))
        val kept = { cache.list().orEmpty().sorted() }
        assertEquals(listOf("$first.dropouts.json", "$second.dropouts.json", "$other.dropouts.json"), kept())

        val firstDeleted = bin.delete(recording(first))
        now += 10
        bin.delete(recording(other))
        assertEquals("kept while in the bin", 3, kept().size)

        bin.deletePermanently(firstDeleted)
        assertEquals(listOf("$other.dropouts.json"), kept())

        now += keepMs
        assertEquals(1, bin.purge())
        assertEquals(emptyList<String>(), kept())
    }

    /**
     * The segments moved later take the later time, so that none is deleted permanently sooner than 30
     * days after it went to the bin. Under the first time, kept until a change to this, a recording whose
     * later segments followed its first into the bin a month on was deleted with the first, the moment
     * the later segments arrived.
     */
    // The note's JSON in a raw string, followed by the newline a raw string cannot escape, reads
    // better than the string template the IDE's ConvertToStringTemplate would make of it.
    @Suppress("ConvertToStringTemplate")
    @Test
    fun aDeleteFinishedLaterCountsTheWholeRecordingFromTheLaterMove() {
        // A delete cut short after the first file: the rest is listed with its start missing.
        val directory = File(binDirectory, first).apply { mkdirs() }
        File(directory, RecordingBin.NOTE).writeText("""{"type":"deleted","recording":"$first","deleted_wall_ms":42}""" + "\n")
        RecordingBin.filesOf(raw, first).forEach { it.renameTo(File(directory, it.name)) }
        val rest = recording(second)
        assertTrue(rest.beginningMissing)

        // Deleting what is left puts it with the rest, under the later time.
        val deleted = bin.delete(rest)
        assertEquals(now, deleted.deletedWallMs)
        assertEquals(listOf(listOf(first, second)), deleted.contents.recordings.map { r -> r.segments.map { it.id } })
        assertEquals(now, bin.list().single().deletedWallMs)

        // Thirty days after the first move, nothing goes; thirty days after the later one, all of it does.
        now = 42 + keepMs
        assertEquals(0, bin.purge())
        now = deleted.deletedWallMs + keepMs
        assertEquals(1, bin.purge())
    }

    /** Moved in again under an earlier time, as the Undo of a restore moves it, a recording keeps the later time. */
    @Suppress("ConvertToStringTemplate")
    @Test
    fun aRecordingMovedInUnderAnEarlierTimeKeepsTheLaterOne() {
        val directory = File(binDirectory, first).apply { mkdirs() }
        File(directory, RecordingBin.NOTE).writeText("""{"type":"deleted","recording":"$first","deleted_wall_ms":${now + 5}}""" + "\n")
        RecordingBin.filesOf(raw, first).forEach { it.renameTo(File(directory, it.name)) }

        assertEquals(now + 5, bin.delete(recording(second), deletedWallMs = 42).deletedWallMs)
    }

    @Test
    fun aDeletedRecordingWithoutItsNoteGoesByTheDirectorysTime() {
        val deleted = bin.delete(recording(other))
        File(deleted.directory, RecordingBin.NOTE).delete()
        deleted.directory.setLastModified(7_000L)
        assertEquals(7_000L, bin.list().single().deletedWallMs)
    }

    /**
     * `File.listFiles` gives null "if an I/O error occurs" (SDK 37 source). A restore that could not
     * list the recording's files in the bin used to take that for none, then delete the directory,
     * which a second listing found full: the recording was gone from the bin and not back on Main.
     */
    @Test
    fun aRestoreThatCannotListTheBinMovesAndDeletesNothing() {
        val deleted = bin.delete(recording(first))
        val held = contents(deleted.directory)
        try {
            bin.restore(DeletedRecording(FlakyDirectory(deleted.directory, failures = 1), deleted.deletedWallMs, deleted.contents))
            fail("a restore that could not list what it restores reported success")
        } catch (e: IOException) {
            // Expected: the listing failed, which is said rather than taken for an empty directory.
        }
        val after = contents(deleted.directory)
        assertEquals(held.keys, after.keys)
        for (name in held.keys) assertArrayEquals(name, held.getValue(name), after.getValue(name))
        assertEquals(setOf("$other.jsonl"), contents(raw).keys)
    }

    /** Only the note and then the empty directory are deleted, so a file the listing missed stays in the bin. */
    @Test
    fun aFileTheRestoreDidNotListStaysInTheBin() {
        val deleted = bin.delete(recording(first))
        try {
            bin.restore(DeletedRecording(FlakyDirectory(deleted.directory, missing = "$second.jsonl"), deleted.deletedWallMs, deleted.contents))
            fail("a restore that left a file behind reported success")
        } catch (e: IOException) {
            // Expected: the directory still held a file, so it was kept.
        }
        assertTrue(File(deleted.directory, "$second.jsonl").isFile)
        assertTrue(File(raw, "$first.jsonl").isFile)
    }

    /**
     * What a restore leaves behind keeps the bin's note, and with it the time the recording went to
     * the bin, so its 30 days run on. Without the note the directory's own time stands in, which is
     * set here to that same time before the restore, so that a time read after it differs only if the
     * restore changed it.
     */
    @Test
    fun whatARestoreLeavesBehindKeepsTheTimeTheRecordingWentToTheBin() {
        val deleted = bin.delete(recording(first))
        assertTrue(deleted.directory.setLastModified(deleted.deletedWallMs))
        try {
            bin.restore(DeletedRecording(FlakyDirectory(deleted.directory, missing = "$second.jsonl"), deleted.deletedWallMs, deleted.contents))
            fail("a restore that left a file behind reported success")
        } catch (e: IOException) {
            // Expected.
        }
        assertEquals(deleted.deletedWallMs, bin.list().single().deletedWallMs)
        assertTrue(File(deleted.directory, RecordingBin.NOTE).isFile)
        now = deleted.deletedWallMs + keepMs
        assertEquals(1, bin.purge())
    }

    /**
     * [directory], whose first [failures] listings fail with null, as `File.listFiles` reports an I/O
     * error, and whose first listing after those leaves out the file named [missing].
     */
    private class FlakyDirectory(directory: File, private var failures: Int = 0, private var missing: String? = null) : File(directory.path) {
        override fun listFiles(filter: FileFilter?): Array<File>? {
            if (failures > 0) {
                failures--
                return null
            }
            val leftOut = missing.also { missing = null }
            return super.listFiles(filter)?.filter { it.name != leftOut }?.toTypedArray()
        }

        override fun listFiles(): Array<File>? = listFiles(null as FileFilter?)
    }
}
