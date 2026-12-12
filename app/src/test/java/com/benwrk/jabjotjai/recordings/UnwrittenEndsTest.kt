package com.benwrk.jabjotjai.recordings

import com.benwrk.jabjotjai.capture.FakeContext
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.UnwrittenEnd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Why the app ended a segment whose `end` record it could not write goes beside the segment, so that it
 * goes wherever the files go (decision `0140`). It was kept only in the app's preferences, which a
 * transfer to another device leaves behind, and the recording's row then said the segment stopped with
 * no record of how.
 */
class UnwrittenEndsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context = FakeContext()
    private lateinit var raw: File
    private lateinit var bin: File
    private val segment = "20261127T090000Z-0001"
    private val ended = Stamp(wallMs = 1_795_766_523_219, monoNs = 81_234_567_890_123)

    @Before
    fun setUp() {
        raw = folder.newFolder("raw")
        bin = File(folder.root, "bin")
        write(raw, segment, Samples.header.copy(segment = segment), Samples.ecg)
    }

    private fun write(directory: File, id: String, vararg records: RawRecord): File =
        File(directory, id + RawFiles.SUFFIX).apply { writeText(records.joinToString("") { RawCodec.encode(it) + "\n" }) }

    private fun noteBeside(rawFile: File): UnwrittenEnd? =
        RawFiles.unwrittenEnd(rawFile).takeIf { it.isFile }?.let { RawCodec.decodeUnwrittenEnd(it.readText().trim()) }

    @Test
    fun theReasonIsWrittenBesideTheSegmentAndNotHeld() {
        val file = File(raw, segment + RawFiles.SUFFIX)
        UnwrittenEnds.save(context, file, "error", ended, nowWallMs = 1_795_766_524_000, log = { _, _ -> })

        assertEquals(UnwrittenEnd(segment = segment, reason = "error", ended = ended, notedWallMs = 1_795_766_524_000), noteBeside(file))
        assertEquals(emptyMap<String, String>(), UnwrittenEnds.held(context))
        assertEquals(SegmentEnding.Ended("error"), RecordingIndex.readSegment(file)?.ending)
    }

    /** As on a device too full for the file: held, then moved into the file at the next start. */
    @Test
    fun aReasonThatCannotBeWrittenIsHeldAndMovedBesideItsSegmentOnceItCanBe() {
        val file = File(raw, segment + RawFiles.SUFFIX)
        // A directory where the file would go, so the write fails as on a full device.
        val inTheWay = RawFiles.unwrittenEnd(file).apply {
            mkdirs()
            File(this, "held").writeText("")
        }
        UnwrittenEnds.save(context, file, "service_destroyed", ended, nowWallMs = 1_000, log = { _, _ -> })
        assertTrue("nothing but the directory in the way", inTheWay.isDirectory)
        assertEquals(mapOf(segment to "service_destroyed"), UnwrittenEnds.held(context))
        assertEquals(SegmentEnding.Ended("service_destroyed"), RecordingIndex.readSegment(file, UnwrittenEnds.held(context))?.ending)

        inTheWay.deleteRecursively()
        UnwrittenEnds.moveHeld(context, raw, bin, nowWallMs = 2_000)
        assertEquals(UnwrittenEnd(segment = segment, reason = "service_destroyed", ended = ended, notedWallMs = 2_000), noteBeside(file))
        assertEquals(emptyMap<String, String>(), UnwrittenEnds.held(context))
    }

    /**
     * A reason an earlier version kept, its reason alone, is moved beside its segment, in the bin too,
     * with no time of its end; one whose segment is nowhere, deleted permanently, is let go; and the note
     * beside a segment is never written over.
     */
    @Test
    fun reasonsAnEarlierVersionKeptAreMovedWhereverTheirSegmentsAre() {
        val binned = "20261127T100000Z-0002"
        val binnedFile = write(File(bin, binned).apply { mkdirs() }, binned, Samples.header.copy(segment = binned))
        val withNote = "20261127T110000Z-0003"
        val withNoteFile = write(raw, withNote, Samples.header.copy(segment = withNote))
        val kept = UnwrittenEnd(segment = withNote, reason = "service_destroyed", notedWallMs = 5)
        RawFiles.unwrittenEnd(withNoteFile).writeText(RawCodec.encode(kept) + "\n")
        context.getSharedPreferences("unwritten_ends", 0).edit()
            .putString(segment, "error")
            .putString(binned, "service_destroyed")
            .putString(withNote, "error")
            .putString("20261127T120000Z-gone", "error")
            .commit()

        UnwrittenEnds.moveHeld(context, raw, bin, nowWallMs = 3_000)

        assertEquals(UnwrittenEnd(segment = segment, reason = "error", notedWallMs = 3_000), noteBeside(File(raw, segment + RawFiles.SUFFIX)))
        assertEquals(UnwrittenEnd(segment = binned, reason = "service_destroyed", notedWallMs = 3_000), noteBeside(binnedFile))
        assertEquals(kept, noteBeside(withNoteFile))
        assertEquals(emptyMap<String, String>(), UnwrittenEnds.held(context))
    }

    /** Read before the ending note, which says how the process ended afterwards, not how the segment did. */
    @Test
    fun aReaderTakesTheReasonFromTheFileBeforeTheEndingNote() {
        val file = File(raw, segment + RawFiles.SUFFIX)
        RawFiles.endingNote(file).writeText(RawCodec.encode(EndingNote(segment = segment, notedWallMs = 9)) + "\n")
        UnwrittenEnds.save(context, file, "error", ended, nowWallMs = 1, log = { _, _ -> })

        assertEquals(SegmentEnding.Ended("error"), RecordingIndex.read(raw).recordings.single().ending)
        assertFalse(RawFiles.isRawFile(RawFiles.unwrittenEnd(file)))
    }
}
