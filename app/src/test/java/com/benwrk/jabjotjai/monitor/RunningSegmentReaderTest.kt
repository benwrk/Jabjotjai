package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.AccRecord
import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EventRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.UnreadableRawFileException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.time.Duration.Companion.seconds

/** The capture service's reader of the running segment, as the service uses it. */
class RunningSegmentReaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val s = 1_000_000_000L

    private val header = Samples.header.copy(start = Stamp(wallMs = 1_000_000, monoNs = 100 * s))

    private val heartRate = Samples.hr.copy(monoNs = 101 * s, bpm = 62)

    private fun write(lines: List<String>): File = File(folder.root, "${header.segment}.jsonl").apply { writeText(lines.joinToString("") { it + "\n" }) }

    @Test
    fun itPassesOnWhatWasReadAfterEachRecordButAFrameAndMapsTheFile() {
        val lines = listOf(
            RawCodec.encode(header),
            RawCodec.encode(EcgRecord(0, 100 * s + 500_000_000L, listOf(1), listOf(10))),
            RawCodec.encode(AccRecord(0, 100 * s + 600_000_000L, listOf(1), listOf(1), listOf(2), listOf(3))),
            RawCodec.encode(heartRate),
            "not json",
            RawCodec.encode(EventRecord(0, 101 * s + 500_000_000L, RawEvents.BATTERY, levelPct = 80)),
            RawCodec.encode(EndRecord(0, 102 * s, "user_stop")),
        )
        val file = write(lines)
        val reader = RunningSegmentReader(file, pollIntervalMs = 5)
        val readings = mutableListOf<MonitorSnapshot>()

        runBlocking { withTimeout(5.seconds) { reader.read { readings += it } } }

        // The header, the heart rate, the battery and the end; not the two frames or the bad line.
        assertEquals(4, readings.size)
        assertEquals(62, readings[1].heartRate?.bpm)
        assertEquals(80, readings[2].batteryPercentage)
        assertTrue(readings[3].ended)
        val offsetOfHeartRate = lines.take(3).sumOf { it.length + 1 }.toLong()
        assertEquals(CaptureTimeline.Mark(101 * s, offsetOfHeartRate), reader.timeline.markAtOrBefore(101 * s))
        assertEquals(80, reader.timeline.stateAt(102 * s).batteryPercentage)
        assertEquals(102 * s, reader.endNs)
    }

    @Test
    fun aFileOfASchemaItCannotReadFailsTheReadRatherThanReadingNothing() {
        val file = write(listOf(RawCodec.encode(header.copy(schema = "3.0"))))
        assertThrows(UnreadableRawFileException::class.java) {
            runBlocking { withTimeout(5.seconds) { RunningSegmentReader(file, pollIntervalMs = 5).read {} } }
        }
    }
}
