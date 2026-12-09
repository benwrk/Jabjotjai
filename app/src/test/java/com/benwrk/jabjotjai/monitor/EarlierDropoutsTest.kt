package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.DropoutRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.DropoutCounts
import com.benwrk.jabjotjai.recordings.Dropouts
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * What the capture service adds to the running segment's dropouts for the segments it continues
 * (decision `0064`): every one of them back to the recording's first, and a failure where one cannot
 * be read rather than a count that leaves it out.
 */
class EarlierDropoutsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val s = 1_000_000_000L

    private fun header(id: String, startS: Long, continues: String?) =
        Samples.header.copy(segment = id, start = Stamp(startS * 1000, startS * s), continues = continues)

    private fun hrAt(second: Long) = Samples.hr.copy(wallMs = second * 1000, monoNs = second * s)

    private fun disconnectedAt(second: Long) = EventRecord(wallMs = second * 1000, monoNs = second * s, event = RawEvents.DISCONNECTED)

    private fun endAt(second: Long) = EndRecord(wallMs = second * 1000, monoNs = second * s, reason = "service_destroyed")

    private fun write(header: HeaderRecord, vararg records: RawRecord): File = File(folder.root, header.segment + RawFiles.SUFFIX).also { file ->
        file.writeText((listOf(header) + records).joinToString("") { RawCodec.encode(it) + "\n" })
    }

    private val first = header("20261127T010000Z-0001", startS = 0, continues = null)
    private val second = header("20261127T020000Z-0002", startS = 100, continues = first.segment)
    private val running = header("20261127T030000Z-0003", startS = 200, continues = second.segment)

    /** One dropout, still open at its end: 9 s from heart rate's last frame to the end record. */
    private val inFirst = Dropouts(count = 1, lostNs = 9 * s)

    /** Two: one of 4 s that ended with its `dropout` record, and one of 5 s open at its end. */
    private val inSecond = Dropouts(count = 2, lostNs = 9 * s)

    private fun writeBoth(): Pair<File, File> = write(first, hrAt(1), disconnectedAt(2), endAt(10)) to write(
        second,
        hrAt(101),
        disconnectedAt(102),
        DropoutRecord(RawStreams.HR, RawEvents.DISCONNECTED, fromMonoNs = 101 * s, toMonoNs = 105 * s),
        hrAt(105),
        disconnectedAt(106),
        endAt(110),
    )

    private val counts by lazy { DropoutCounts(folder.newFolder("cache")) }

    @Test
    fun everyEarlierSegmentIsCountedBackToTheRecordingsFirst() {
        writeBoth()
        assertEquals(EarlierDropouts.Counted(inFirst + inSecond), earlierDropouts(folder.root, running, counts::of))
        assertEquals(EarlierDropouts.Counted(Dropouts.NONE), earlierDropouts(folder.root, first, counts::of))
    }

    @Test
    fun aSegmentThatCannotBeReadIsAFailureNotACountThatLeavesItOut() {
        val (firstFile, _) = writeBoth()
        val earlier = earlierDropouts(folder.root, running) { file ->
            if (file == firstFile) throw IOException("read error") else counts.of(file)
        }
        assertEquals(EarlierDropouts.Failed(inSecond, "read error"), earlier)
    }

    @Test
    fun aSegmentWhoseHeaderCannotBeReadIsAFailureToo() {
        val (firstFile, _) = writeBoth()
        firstFile.writeText("not a header\n")
        assertEquals(
            EarlierDropouts.Failed(inSecond, "cannot read the header of ${firstFile.name}"),
            earlierDropouts(folder.root, running, counts::of),
        )
    }

    /**
     * The capture service counts while its coroutine is active, so a recording that ends stops the
     * count. A stop ends the whole count at the segment being read, rather than being taken for a
     * segment that could not be read, after which the count would go on to the next.
     */
    @Test
    fun aCountToldToStopEndsTheWholeCountAtTheSegmentItIsReading() {
        writeBoth()
        val asked = mutableListOf<String>()
        try {
            earlierDropouts(folder.root, running) { file ->
                asked += file.name
                counts.of(file) { false }
            }
            fail("a count told to stop went on to the end")
        } catch (e: CancellationException) {
            // Expected.
        }
        assertEquals(listOf(first.segment + RawFiles.SUFFIX), asked)
    }

    /** As Main says of such a recording that its beginning is not on this device, rather than that its dropouts are not known. */
    @Test
    fun aSegmentNotOnTheDeviceIsLeftOutWithoutAFailure() {
        val (firstFile, _) = writeBoth()
        firstFile.delete()
        assertEquals(EarlierDropouts.Counted(inSecond), earlierDropouts(folder.root, running, counts::of))
    }
}
