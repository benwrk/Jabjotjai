package com.benwrk.jabjotjai.ui.recordings

import android.content.res.Resources
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.SegmentCapture
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.RawWriter
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.DropoutCounts
import com.benwrk.jabjotjai.recordings.Dropouts
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.Segment
import com.benwrk.jabjotjai.recordings.SegmentCount
import com.benwrk.jabjotjai.recordings.SegmentEnding
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * What a recording's row on Main, its card and the bin say it lost (`docs/spec.md` 0.12 item 4: "what
 * it lost, in amber, when it lost anything"; decision `0064`).
 */
class LostPartsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val hour = 3_600_000L

    private fun event(wallMs: Long, event: String) = EventRecord(wallMs = wallMs, monoNs = wallMs * 1_000_000, event = event)

    /**
     * A frame of each stream at [wallMs]. Every stream delivers: one that never did would be a dropout of
     * its own once a minute had passed (decision `0078`).
     */
    private fun SegmentCapture.framesAt(wallMs: Long) {
        frame(Samples.ecg.copy(wallMs = wallMs, monoNs = wallMs * 1_000_000))
        frame(Samples.acc.copy(wallMs = wallMs, monoNs = wallMs * 1_000_000))
        frame(Samples.hr.copy(wallMs = wallMs, monoNs = wallMs * 1_000_000))
    }

    /** Eight hours, the sensor out of range from the second to the sixth, the app running throughout. */
    private fun outOfRangeForFourHours(): File {
        val id = "20261127T230000Z-0001"
        val file = File(folder.newFolder("raw"), "$id.jsonl")
        val segment = SegmentCapture(RawWriter.createWithSync(file, monoNs = { 0L }, syncIntervalNs = RawWriter.DEFAULT_SYNC_INTERVAL_NS, sync = {}))
        segment.start(Samples.header.copy(segment = id, start = Stamp(0, 0)))
        segment.framesAt(0)
        segment.framesAt(2 * hour)
        segment.disconnected(event(2 * hour, RawEvents.DISCONNECTED))
        segment.event(event(6 * hour, RawEvents.CONNECTED))
        segment.framesAt(6 * hour)
        segment.framesAt(8 * hour)
        segment.end(Stamp(8 * hour, 8 * hour * 1_000_000), "user_stop")
        return file
    }

    /**
     * The four hours are said as lost, where the row used to say nothing at all: it was built from the
     * interruptions alone, and this recording had none.
     */
    @Test
    fun aRecordingOutOfRangeOfItsSensorForFourHoursSaysFourHoursWereLost() {
        val file = outOfRangeForFourHours()
        val recording = RecordingIndex.read(file.parentFile!!).recordings.single()
        assertEquals(8 * hour, recording.durationMs)
        val segment = recording.segments.single()
        val counts = mapOf(segment.file to SegmentCount.Counted(segment.bytes, DropoutCounts(File(folder.root, "cache")).of(segment.file)))
        val dropouts = RecordingDropouts.of(recording, counts)
        assertEquals(RecordingDropouts.Counted(Dropouts(count = 1, lostNs = 4 * hour * 1_000_000)), dropouts)

        val lengths = mutableListOf<Long>()
        val lost = lostParts(StringResources(), recording, dropouts) {
            lengths += it
            "$it ms"
        }
        assertEquals("the lengths its row says were lost; its words: $lost", listOf(4 * hour), lengths)
        assertEquals(listOf("plural ${R.plurals.main_dropouts}: 1, 1, ${4 * hour} ms"), lost)
    }

    /** A count that failed is said, never taken for none; one still being worked out says nothing yet. */
    @Test
    fun dropoutsThatCannotBeCountedAreSaidAndThoseBeingCountedAreNot() {
        val recording = RecordingIndex.read(outOfRangeForFourHours().parentFile!!).recordings.single()
        val segment = recording.segments.single()
        val failed = RecordingDropouts.of(recording, mapOf(segment.file to SegmentCount.Failed(segment.bytes, "read error")))
        assertEquals(RecordingDropouts.Failed("read error"), failed)
        assertEquals(listOf("string ${R.string.main_dropouts_unknown}"), lostParts(StringResources(), recording, failed) { "$it ms" })

        assertEquals(RecordingDropouts.Counting, RecordingDropouts.of(recording, emptyMap()))
        // Counted at another length than the file has now, as while it was still being written.
        assertEquals(RecordingDropouts.Counting, RecordingDropouts.of(recording, mapOf(segment.file to SegmentCount.Counted(1, Dropouts.NONE))))
        assertEquals(emptyList<String>(), lostParts(StringResources(), recording, RecordingDropouts.Counting) { "$it ms" })
        assertEquals(emptyList<String>(), lostParts(StringResources(), recording, RecordingDropouts.Counted(Dropouts.NONE)) { "$it ms" })
    }

    /**
     * The running recording's card writes a length that is over as a row does, without the zeros at its
     * end, "15m" (`docs/rules/ui.md`): its interruptions, and its dropouts once none is going on. Only
     * while one goes on, and the time they lost counts up as it is watched, does that time keep them,
     * "15m00s". The card wrote every length with them.
     */
    @Test
    fun theRunningRecordingsCardKeepsTheZerosAtTheEndOnlyOfTheTimeADropoutGoingOnCountsUp() {
        val quarterHour = 15 * 60_000L
        // Interrupted for exactly a quarter of an hour, and a quarter of an hour lost to two dropouts.
        val recording = Recording(listOf(segment("a", 0, hour), segment("b", hour + quarterHour, 2 * hour, continues = "a")))
        assertEquals(quarterHour, recording.interruptedMs)
        val dropouts = RecordingDropouts.Counted(Dropouts(count = 2, lostNs = quarterHour * 1_000_000))
        val over = "string ${R.string.duration_minutes}: 15"
        val countingUp = "string ${R.string.duration_minutes_seconds}: 15, 0"
        val interrupted = "plural ${R.plurals.main_interrupted}: 1, 1, $over"

        assertEquals(
            listOf(interrupted, "plural ${R.plurals.main_dropouts}: 2, 2, $over"),
            runningLostParts(StringResources(), recording, dropouts, dropoutGoingOn = false),
        )
        assertEquals(
            listOf(interrupted, "plural ${R.plurals.main_dropouts}: 2, 2, $countingUp"),
            runningLostParts(StringResources(), recording, dropouts, dropoutGoingOn = true),
        )
    }

    /** A segment of its own file from [startMs] to its last line at [lastMs], on both clocks, which continues [continues]. */
    private fun segment(id: String, startMs: Long, lastMs: Long, continues: String? = null) = Segment(
        file = File(folder.root, "$id.jsonl"),
        header = Samples.header.copy(segment = id, start = Stamp(startMs, startMs * 1_000_000), continues = continues),
        bytes = 1,
        last = Stamp(lastMs, lastMs * 1_000_000),
        ending = SegmentEnding.Open,
    )

    /** Android's resources throw in a JVM test; these give back which they were asked for and with what. */
    @Suppress("DEPRECATION")
    private class StringResources : Resources(null, null, null) {
        override fun getString(id: Int): String = "string $id"
        override fun getString(id: Int, vararg formatArgs: Any?): String = "string $id: ${formatArgs.joinToString()}"
        override fun getQuantityString(id: Int, quantity: Int, vararg formatArgs: Any?): String = "plural $id: $quantity, ${formatArgs.joinToString()}"
    }
}
