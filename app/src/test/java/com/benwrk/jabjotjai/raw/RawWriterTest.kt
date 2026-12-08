package com.benwrk.jabjotjai.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException

class RawWriterTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun newFile(): File = File(temp.root, "raw/session.jsonl")

    @Test
    fun writesEachRecordAsOneLineInOrder() {
        val file = newFile()
        RawWriter.create(file, monoNs = { 0L }).use { writer ->
            writer.write(Samples.header)
            writer.write(Samples.ecg)
            // Visible before close: nothing is buffered in the app.
            assertEquals(
                RawCodec.encode(Samples.header) + "\n" + RawCodec.encode(Samples.ecg) + "\n",
                file.readText(),
            )
        }
    }

    /** Writes the first [stored] bytes of the next line it is given, then fails, as a full disk can. */
    private class FailingOnce(private val stored: Int) {
        var armed = false

        fun write(out: FileOutputStream, bytes: ByteArray) {
            if (!armed) return out.write(bytes)
            armed = false
            out.write(bytes, 0, stored)
            throw IOException("No space left on device")
        }
    }

    @Test
    fun aWriteThatFailsPartWayIsEndedSoTheNextRecordStartsALineOfItsOwn() {
        val file = newFile()
        val failing = FailingOnce(stored = 10)
        RawWriter.createWithSync(file, monoNs = { 0L }, syncIntervalNs = 0, writeBytes = failing::write) {}.use { writer ->
            writer.write(Samples.header)
            failing.armed = true
            assertThrows(IOException::class.java) { writer.write(Samples.ecg) }
            writer.write(Samples.hr)
            writer.write(Samples.ecg)
        }
        val fragment = RawCodec.encode(Samples.ecg).take(10)
        assertEquals(
            listOf(RawCodec.encode(Samples.header), fragment, RawCodec.encode(Samples.hr), RawCodec.encode(Samples.ecg)),
            file.readText().removeSuffix("\n").split("\n"),
        )
    }

    @Test
    fun aWriteThatFailsBeforeStoringAnythingLeavesNoEmptyLine() {
        val file = newFile()
        val failing = FailingOnce(stored = 0)
        RawWriter.createWithSync(file, monoNs = { 0L }, syncIntervalNs = 0, writeBytes = failing::write) {}.use { writer ->
            writer.write(Samples.header)
            failing.armed = true
            assertThrows(IOException::class.java) { writer.write(Samples.ecg) }
            writer.write(Samples.hr)
        }
        assertEquals(RawCodec.encode(Samples.header) + "\n" + RawCodec.encode(Samples.hr) + "\n", file.readText())
    }

    @Test
    fun refusesToReopenAnExistingFileAndLeavesItUntouched() {
        val file = newFile().apply {
            parentFile!!.mkdirs()
            writeText("written earlier\n")
        }
        assertThrows(IOException::class.java) { RawWriter.create(file, monoNs = { 0L }) }
        assertEquals("written earlier\n", file.readText())
    }

    /**
     * As when the process has no file descriptor left. Left behind empty, the file would be taken for a
     * segment that holds nothing, and a recording resumed from it would continue a segment that cannot
     * be read.
     */
    @Test
    fun aFileMadeButNotOpenedIsNotLeftBehind() {
        val file = newFile()
        val failure = assertThrows(IOException::class.java) {
            RawWriter.createWithSync(file, monoNs = { 0L }, syncIntervalNs = 0, open = { throw FileNotFoundException("$it: Too many open files") }) {}
        }
        assertEquals("$file: Too many open files", failure.message)
        assertFalse(file.exists())
    }

    @Test
    fun syncsOnlyOnceTheIntervalHasPassed() {
        var now = 0L
        var syncs = 0
        val writer = RawWriter.createWithSync(newFile(), { now }, syncIntervalNs = 1_000) { syncs++ }

        writer.write(Samples.ecg)
        now = 999
        writer.write(Samples.ecg)
        assertEquals("not due before the interval", 0, syncs)

        now = 1_000
        writer.write(Samples.ecg)
        assertEquals("due at the interval", 1, syncs)

        now = 5_000
        writer.syncIfDue()
        assertEquals("nothing new to sync", 1, syncs)

        writer.close()
        assertEquals("nothing unsynced at close", 1, syncs)
    }

    @Test
    fun aTimerCallSyncsTheRecordsBeforeAQuietStretch() {
        var now = 0L
        var syncs = 0
        val writer = RawWriter.createWithSync(newFile(), { now }, syncIntervalNs = 1_000) { syncs++ }

        writer.write(Samples.ecg)
        now = 1_000
        writer.syncIfDue()
        assertEquals(1, syncs)
        writer.close()
    }

    @Test
    fun closeSyncsWhatIsStillUnsynced() {
        var syncs = 0
        val writer = RawWriter.createWithSync(newFile(), { 0L }, syncIntervalNs = 1_000) { syncs++ }
        writer.write(Samples.ecg)
        assertEquals(0, syncs)
        writer.close()
        assertEquals(1, syncs)
    }
}
