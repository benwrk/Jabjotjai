package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.EcgRecord
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.raw.Samples
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

/**
 * The running segment's waveforms as the monitor reads them at live, from a real file, on the test's
 * clock, which also paces the reader's looks at the file for more.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveWavesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val s = 1_000_000_000L

    /** The [index]th second of ECG, received as it ends, and a heart rate with it. */
    private fun second(index: Long): List<RawRecord> = listOf(
        EcgRecord(wallMs = 0, monoNs = (index + 1) * s, tNs = List(130) { index * s + it * s / 130 }, uV = List(130) { it }),
        Samples.hr.copy(monoNs = (index + 1) * s),
    )

    private fun File.add(seconds: LongRange) = appendText(seconds.flatMap(::second).joinToString("") { RawCodec.encode(it) + "\n" })

    /** The second the ECG [snapshot] holds starts in. */
    private fun ecgFromS(snapshot: MonitorSnapshot): Long = snapshot.ecg.tNs.first() / s

    /**
     * Everything kept was read before anything was shown, so opening the monitor waited for a slow
     * sweep's worth of the file, and for five rows of one, five times as much, however little the
     * traces showed.
     */
    @Test
    fun whatTheTracesShowIsShownBeforeAllThatIsKeptHasBeenRead() = runTest {
        val file = folder.newFile("segment.jsonl").apply { writeText(RawCodec.encode(Samples.header) + "\n") }
        file.add(0L until 80)
        val shownFrom = file.length()
        file.add(80L until 100)
        val seen = mutableListOf<MonitorSnapshot>()
        backgroundScope.launch {
            liveWaves(
                file,
                Samples.header,
                keepNs = 60 * s,
                shownBytes = file.length() - shownFrom,
                keptBytes = file.length(),
                dispatcher = StandardTestDispatcher(testScheduler),
            ).collect { seen += it }
        }
        delay(100.milliseconds)

        assertEquals("what the traces show, first", 80, ecgFromS(seen.first()))
        // The 60 s before the newest sample, near the end of second 99, reach into second 39.
        assertEquals("then all that is kept", 39, ecgFromS(seen.last()))

        // From then on, only ever all that is kept, as the file grows.
        val shownBefore = seen.size
        file.add(100L until 101)
        delay(100.milliseconds)
        assertTrue("the new second was shown", seen.size > shownBefore)
        assertEquals("the new second's last sample", 100 * s + 129 * s / 130, seen.last().ecg.tNs.last())
        val keptFrom = seen.indexOfFirst { ecgFromS(it) < 80 }
        assertEquals(listOf(39L, 40L), seen.drop(keptFrom).map(::ecgFromS).distinct())
    }

    @Test
    fun whenTheTracesShowAllThatIsKeptItIsReadOnce() = runTest {
        val file = folder.newFile("segment.jsonl").apply { writeText(RawCodec.encode(Samples.header) + "\n") }
        file.add(0L until 100)
        val seen = mutableListOf<MonitorSnapshot>()
        backgroundScope.launch {
            liveWaves(
                file,
                Samples.header,
                keepNs = 60 * s,
                shownBytes = file.length(),
                keptBytes = file.length(),
                dispatcher = StandardTestDispatcher(testScheduler),
            ).collect { seen += it }
        }
        delay(100.milliseconds)
        assertEquals(listOf(39L), seen.map(::ecgFromS))
    }
}
