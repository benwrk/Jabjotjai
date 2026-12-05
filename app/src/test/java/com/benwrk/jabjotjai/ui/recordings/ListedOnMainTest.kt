package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.SegmentEnding
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Which recordings Main lists below the running one's card. A list read while a recording ran holds
 * that recording without its end, which a row says is "Stopped unexpectedly (no record of how)"; once
 * Stop has ended it properly, that row is left out until the list has been read again.
 */
class ListedOnMainTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun header(segment: String, startWallMs: Long): HeaderRecord = Samples.header.copy(
        segment = segment,
        start = Stamp(
            startWallMs,
            startWallMs * 1_000_000,
        ),
    )

    private fun write(segment: String, vararg records: RawRecord): File =
        File(folder.root, "$segment.jsonl").apply { writeText(records.joinToString("") { RawCodec.encode(it) + "\n" }) }

    private val earlier = "20261127T090000Z-0001"
    private val running = "20261127T120000Z-0002"

    @Test
    fun theRecordingReadWhileItRanIsLeftOutUntilTheListIsReadAgain() {
        write(earlier, header(earlier, 1_000), EndRecord(wallMs = 2_000, monoNs = 2_000_000_000, reason = "user_stop"))
        val file = write(running, header(running, 5_000))
        val readWhileRunning = RecordingIndex.read(folder.root).recordings
        assertEquals(SegmentEnding.Open, readWhileRunning.single { it.id == running }.ending)

        // While it runs, it has its card instead.
        assertEquals(listOf(earlier), listedOnMain(readWhileRunning, running = file, readWhileRunning = file).map { it.id })
        // Stopped, with only the list read while it ran: still left out, rather than shown as stopped unexpectedly.
        assertEquals(listOf(earlier), listedOnMain(readWhileRunning, running = null, readWhileRunning = file).map { it.id })

        // Read again once it has ended, it is listed as Stop ended it.
        file.appendText(RawCodec.encode(EndRecord(wallMs = 9_000, monoNs = 9_000_000_000, reason = "user_stop")) + "\n")
        val readAfter = RecordingIndex.read(folder.root).recordings
        val listed = listedOnMain(readAfter, running = null, readWhileRunning = null)
        assertEquals(setOf(earlier, running), listed.map { it.id }.toSet())
        assertEquals(SegmentEnding.Ended("user_stop"), listed.single { it.id == running }.ending)
    }
}
