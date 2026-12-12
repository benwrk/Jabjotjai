package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawDecoders
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.recordings.DropoutCounts
import com.benwrk.jabjotjai.recordings.RecordingBin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Checks the files `scripts/interruptions.sh` copied off an emulator after driving one recording
 * through an update, Force stop, a kill, a swipe away from recent apps and a restart of the device,
 * then stopping it (decision `0021`). No sensor sent it anything, so stopping put it in the bin
 * (`docs/spec.md` `nothing-recorded-to-bin`), and the script copied it from there: the bin holds it alone, its
 * segments read as one recording, each ended as the script expected, and each continues the one before.
 *
 * The script writes `build/interruptions/expected` last, once every step has passed, then fails
 * unless this test ran; in an ordinary unit-test run there is nothing to check, and it is skipped.
 */
class InterruptedRecordingFilesTest {

    private val directory = File("build/interruptions")

    @Test
    fun eachInterruptionLeftTheRecordingAsDecided() {
        val expectedFile = File(directory, "expected")
        assumeTrue("no run of scripts/interruptions.sh to check", expectedFile.isFile)
        val expected = expectedFile.readLines().filter { it.isNotBlank() }.map { it.substringBefore(' ') to it.substringAfter(' ') }
        assertEquals("segments the script expected", 5, expected.size)

        val bin = RecordingBin(File(directory, "raw"), File(directory, "bin"), DropoutCounts(File(directory, "dropouts"))).list()
        assertEquals("recordings in the bin", 1, bin.size)
        val deleted = bin.first()
        assertEquals("the recording in the bin", expected.first().first, deleted.id)
        assertEquals("unreadable files in the bin", emptyList<Any>(), deleted.contents.unreadable)
        assertEquals("the recordings its segments make, as the app joins them", 1, deleted.contents.recordings.size)
        assertEquals("its segments, oldest first", expected.map { it.first }, deleted.contents.recordings.first().segments.map { it.id })

        var previous: String? = null
        for ((segment, how) in expected) {
            val lines = File(deleted.directory, "$segment.jsonl").readLines().filter { it.isNotBlank() }
            val decode = RawDecoders.forHeaderLine(lines.first(), segment)
            val read = lines.map(decode)
            // A process killed while writing can leave a torn last line, which readers skip.
            val records = if (how != CaptureService.STOP_BY_USER && read.last() is RawLine.Malformed) read.dropLast(1) else read
            assertTrue("$segment: every line decodes", records.all { it is RawLine.Record })

            val header = (records.first() as RawLine.Record).record as HeaderRecord
            assertEquals("$segment: its own name", segment, header.segment)
            assertEquals("$segment: the segment it continues", previous, header.continues)

            val last = (records.last() as RawLine.Record).record
            val note = File(deleted.directory, "$segment.ending.json")
            if (how == CaptureService.STOP_BY_USER) {
                assertEquals("$segment: how it ended", how, (last as? EndRecord)?.reason)
                assertFalse("$segment: an ending note, though it ended properly", note.exists())
            } else {
                assertFalse("$segment: an end record, though it was interrupted ($how)", last is EndRecord)
                val ending = checkNotNull(RawCodec.decodeEnding(note.readText().trim())) { "$segment: its ending note cannot be read" }
                assertEquals("$segment: why it ended", how, ending.exit?.reason ?: NO_EXIT_RECORD)
            }
            previous = segment
        }
    }

    private companion object {
        /** How the script names an ending the operating system keeps no record of, as it keeps none of a restart. */
        const val NO_EXIT_RECORD = "NO_EXIT_RECORD"
    }
}
