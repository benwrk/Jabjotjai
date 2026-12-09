package com.benwrk.jabjotjai.capture

import com.benwrk.jabjotjai.capture.CaptureRecovery.Inspection
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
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

class CaptureRecoveryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val segment = Samples.header.segment
    private val updated = ProcessExit(reason = "PACKAGE_UPDATED", reasonCode = 16, wallMs = 1795766600000)

    private fun raw(vararg records: RawRecord): File =
        File(folder.root, "$segment.jsonl").apply { writeText(records.joinToString("") { RawCodec.encode(it) + "\n" }) }

    private fun note(file: File) = CaptureRecovery.ending(file)

    /** Inspects [file], recording the start time it asked the process exits about. */
    private fun inspect(file: File, exit: ProcessExit? = updated): Pair<Inspection, List<Long?>> {
        val asked = mutableListOf<Long?>()
        val found = CaptureRecovery.inspect(file, segment, notedWallMs = 42) {
            asked += it
            exit
        }
        return found to asked
    }

    @Test
    fun aFileWithItsEndRecordEndedAndGetsNoNote() {
        val end = EndRecord(wallMs = 1, monoNs = 2, reason = "user_stop")
        val file = raw(Samples.header, Samples.ecg, end)
        assertEquals(Inspection.Ended(end), inspect(file).first)
        assertFalse(note(file).exists())
    }

    /** As on a full disk, which is also what ends a recording with an error: freeing space must bring the offer back. */
    @Test
    fun aNoteThatCannotBeWrittenWholeLeavesNoneAndIsWrittenOnceItCan() {
        val file = raw(Samples.header, Samples.ecg)
        val full = CaptureRecovery.inspect(
            file,
            segment,
            notedWallMs = 42,
            write = { note, text ->
                note.writeText(text.take(20))
                throw IOException("No space left on device")
            },
        ) { updated }
        // Marked as the note that could not be written, which Main's card says space must be freed for.
        assertEquals(Inspection.Failed("No space left on device", noteUnwritten = true), full)
        assertFalse(note(file).exists())
        assertTrue(inspect(file).first is Inspection.Unclean)
    }

    @Test
    fun aFileWithoutAnEndIsNotedWithItsLastLineAndHowTheProcessEnded() {
        val file = raw(Samples.header, Samples.ecg)
        val (found, asked) = inspect(file)
        val expected = EndingNote(segment = segment, notedWallMs = 42, lastLine = Stamp(Samples.ecg.wallMs, Samples.ecg.monoNs), exit = updated)
        assertEquals(Inspection.Unclean(expected), found)
        // Only exits after the segment began are asked about.
        assertEquals(listOf<Long?>(Samples.header.start.wallMs), asked)
        assertEquals(expected, RawCodec.decodeEnding(note(file).readText().trim()))
    }

    @Test
    fun aNoteAlreadyThereIsUsedAndNotWrittenOver() {
        val file = raw(Samples.header, Samples.ecg)
        val earlier = EndingNote(segment = segment, notedWallMs = 7, exit = null)
        val text = RawCodec.encode(earlier) + "\n"
        note(file).writeText(text)
        assertEquals(Inspection.Unclean(earlier), inspect(file).first)
        assertEquals(text, note(file).readText())
    }

    @Test
    fun aNoteThatCannotBeReadIsAFailureAndIsLeftAsItIs() {
        val file = raw(Samples.header, Samples.ecg)
        note(file).writeText("not a note\n")
        assertFalse("marked as a note that could not be written", (inspect(file).first as Inspection.Failed).noteUnwritten)
        assertEquals("not a note\n", note(file).readText())
    }

    @Test
    fun aHeaderThatCannotBeReadIsAFailureAndNothingIsNoted() {
        val file = File(folder.root, "$segment.jsonl").apply { writeText("not a header\n" + RawCodec.encode(Samples.ecg) + "\n") }
        assertFalse("marked as a note that could not be written", (inspect(file).first as Inspection.Failed).noteUnwritten)
        assertFalse(note(file).exists())
    }

    /**
     * `find` forgets a remembered segment whose file was never made before inspecting anything, so a
     * file missing here is one that cannot be read. Noting it would record an unclean end with no
     * last line, as if the segment had started and recorded nothing.
     */
    @Test
    fun aMissingFileIsAFailureAndNothingIsNoted() {
        val file = File(folder.root, "$segment.jsonl")
        val (found, asked) = inspect(file)
        assertTrue("found $found", found is Inspection.Failed)
        assertFalse(note(file).exists())
        assertEquals(emptyList<Long?>(), asked)
    }

    @Test
    fun aFileWithNothingWrittenYetIsNotedWithNoLastLine() {
        val file = File(folder.root, "$segment.jsonl").apply { writeText("") }
        val (found, asked) = inspect(file, exit = null)
        assertEquals(Inspection.Unclean(EndingNote(segment = segment, notedWallMs = 42)), found)
        assertEquals(listOf<Long?>(null), asked)
    }

    /** The exits as on the test phone on 2026-12-01: the update's kill, then a start it cut short, newest first. */
    private val afterUpdate = listOf(
        CaptureRecovery.RecordedExit(21054, ProcessExit("OTHER", 13, wallMs = 1796116549875, description = "[INVALID START]")),
        CaptureRecovery.RecordedExit(18403, ProcessExit("PACKAGE_UPDATED", 16, wallMs = 1796116549612)),
        CaptureRecovery.RecordedExit(8181, ProcessExit("PACKAGE_UPDATED", 16, wallMs = 1796116047985)),
    )

    @Test
    fun theCapturingProcesssOwnExitIsChosenNotTheNewest() {
        val exit = CaptureRecovery.exitOf(afterUpdate, startWallMs = 1796116048000, pid = 18403)
        assertEquals("PACKAGE_UPDATED", exit?.reason)
        assertEquals(1796116549612, exit?.wallMs)
        assertEquals(StopCause.UPDATED, StopCause.of(exit))
    }

    @Test
    fun withNoPidRememberedTheNewestExitAfterTheStartIsChosen() {
        // As an earlier version remembered a running segment: the choice it made then.
        assertEquals("OTHER", CaptureRecovery.exitOf(afterUpdate, startWallMs = 1796116048000, pid = null)?.reason)
    }

    @Test
    fun anExitBeforeTheSegmentStartedIsNeverItsEndAndAPidWithNoRecordHasNone() {
        assertEquals(null, CaptureRecovery.exitOf(afterUpdate, startWallMs = 1796116048000, pid = 8181))
        assertEquals(null, CaptureRecovery.exitOf(afterUpdate, startWallMs = 1796116048000, pid = 4242))
        assertEquals(null, CaptureRecovery.exitOf(emptyList(), startWallMs = null, pid = 18403))
    }
}
