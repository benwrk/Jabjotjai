package com.benwrk.jabjotjai.raw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Frames stamped as SDK 9.0.0 stamps them (`PmdTimeStampUtils.getTimeStamps`, read from its bytecode on
 * 2026-12-09; `docs/raw-format.md`, notes for a reader): the last sample at the frame's own timestamp,
 * the others spread evenly back to the timestamp of the last frame the SDK parsed, or, with none, back
 * from the frame's own at the nominal rate, in `double` and rounded.
 */
internal object SdkStamps {
    fun of(previousTNs: Long?, lastTNs: Long, count: Int, rateHz: Int): List<Long> {
        val delta = if (previousTNs == null) 1e9 / rateHz else (lastTNs - previousTNs).toDouble() / count
        return List(count) { k ->
            when {
                k == count - 1 -> lastTNs
                previousTNs == null -> Math.rint(lastTNs - delta * (count - 1) + delta * k).toLong()
                else -> Math.rint(previousTNs + delta * (k + 1)).toLong()
            }
        }
    }

    /**
     * The stamps of frames of [count] samples taken [periodNs] apart, the first ending at [firstLastTNs],
     * as the SDK stamps those of them not in [lost], which never reach it.
     */
    fun stream(firstLastTNs: Long, periodNs: Long, count: Int, rateHz: Int, frames: Int, lost: Set<Int> = emptySet()): List<List<Long>> {
        var previous: Long? = null
        return (0 until frames).filter { it !in lost }.map { i ->
            val last = firstLastTNs + i * count * periodNs
            of(previous, last, count, rateHz).also { previous = last }
        }
    }
}

class FrameHolesTest {

    private val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())

    /**
     * A part of a real recording around 28 November 19:36:45, where ECG lost one frame and the
     * accelerometer 10 and then 1 while the sensor stayed connected (`raw-reference/README.md`).
     */
    private val lostFrames = File(reference, "lost-frames/1.2/20261128T121407Z-ea1f.jsonl")

    /** An H10's ECG: 73 samples a frame at a nominal 130 Hz, slightly off it, as a sensor's clock is. */
    private val ecgPeriodNs = 7_689_950L

    private val start = 599_623_520_000_000_000L

    @Test
    fun theFrameAfterALostFrameIsFoundAndItsSamplesPlacedAsTaken() {
        val frames = SdkStamps.stream(start, ecgPeriodNs, count = 73, rateHz = 130, frames = 8, lost = setOf(5))
        var periodNs: Long? = null
        val holes = frames.map { tNs ->
            FrameStamps.of(tNs).let { stamps -> FrameHoles.holeBefore(stamps, periodNs).also { periodNs = FrameHoles.periodAfter(periodNs, stamps, null) } }
        }
        // The first frame is stamped at the nominal rate, which the period is learned from, to within
        // the rounding of the SDK's stamps.
        assertEquals(1e9 / 130, periodNs!!.toDouble(), 2.0)
        assertEquals(listOf(null, null, null, null, null), holes.take(5))
        assertEquals(listOf(null), holes.drop(6))
        val hole = requireNotNull(holes[5])
        assertEquals(1, hole.framesLost)
        // From frame 4's last sample to frame 6's first, as taken: 73 samples lost and one step.
        val lastOf4 = start + 4 * 73 * ecgPeriodNs
        val firstOf6 = start + 6 * 73 * ecgPeriodNs - 72 * ecgPeriodNs
        assertNear(lastOf4, hole.fromTNs)
        assertNear(firstOf6, hole.toTNs)
        assertEquals(ecgPeriodNs.toDouble(), hole.periodNs, 1.0)
        // The SDK stamped frame 6 two periods a sample, its first 72 periods early; placed as taken, each
        // is where frame 6's samples were, ending at its own timestamp.
        val stamped = frames[5]
        assertEquals(2.0 * ecgPeriodNs, (stamped[1] - stamped[0]).toDouble(), 256.0)
        val retimed = FrameHoles.retimed(stamped, hole)
        assertEquals(stamped.last(), retimed.last())
        retimed.forEachIndexed { j, t -> assertNear(firstOf6 + j * ecgPeriodNs, t) }
    }

    @Test
    fun aStepUnderHalfAgainTheStreamsPeriodIsNoHoleAndOneOfHalfAgainIs() {
        // Steps of 1.49 and 1.5 periods between 100 samples.
        val period = 10_000L
        assertNull(FrameHoles.holeBefore(FrameStamps(0, 14_900L * 99, 100), period))
        val hole = requireNotNull(FrameHoles.holeBefore(FrameStamps(0, 15_000L * 99, 100), period))
        assertEquals(1, hole.framesLost)
    }

    @Test
    fun noHoleIsToldWithoutTheStreamsPeriodOrFromAFrameOfOneSample() {
        assertNull(FrameHoles.holeBefore(FrameStamps(0, 1_000_000, 73), null))
        assertNull(FrameHoles.holeBefore(FrameStamps(5, 5, 1), 10))
        assertNull(FrameHoles.holeBefore(null, 10))
        assertEquals(null, FrameHoles.periodAfter(null, FrameStamps(5, 5, 1), lastTNs = null))
    }

    /**
     * A reader that starts at the frame after a hole, as one starting part-way through a file can,
     * learns a period too long by the frames lost: the next frame, at the stream's own step, puts it
     * right, rather than every frame after it reading as shorter than its period.
     */
    @Test
    fun aPeriodLearnedFromTheFrameAfterAHoleIsLearnedAgainFromTheNext() {
        val frames = SdkStamps.stream(start, ecgPeriodNs, count = 73, rateHz = 130, frames = 4, lost = setOf(1))
        val fromStretched = FrameHoles.periodAfter(null, FrameStamps.of(frames[1]), lastTNs = null)
        assertEquals(2.0 * ecgPeriodNs, fromStretched!!.toDouble(), 2.0)
        assertEquals(ecgPeriodNs.toDouble(), FrameHoles.periodAfter(fromStretched, FrameStamps.of(frames[2]), frames[1].last())!!.toDouble(), 2.0)
        assertEquals(fromStretched, FrameHoles.periodAfter(fromStretched, FrameStamps.of(listOf(0L, 3 * ecgPeriodNs)), lastTNs = -3 * ecgPeriodNs))
    }

    /**
     * A frame whose stamps were drawn together without the SDK spreading it back to the frame before it,
     * as a digit changed in its first stamp by damage would leave it, teaches no period: learned from it,
     * two thirds of the stream's own or less, every frame after it would read as following a hole. Found
     * in a review of decision `0126`'s counting (decision `0127`).
     */
    @Test
    fun aFrameNotSpreadFromTheOneBeforeItTeachesNoPeriod() {
        val frames = SdkStamps.stream(start, ecgPeriodNs, count = 73, rateHz = 130, frames = 2)
        val period = requireNotNull(FrameHoles.periodAfter(null, FrameStamps.of(frames[0]), lastTNs = null))
        val frame = requireNotNull(FrameStamps.of(frames[1]))
        val drawnTogether = frame.copy(firstTNs = frame.firstTNs + (frame.lastTNs - frame.firstTNs) * 4 / 10)
        assertTrue("${drawnTogether.stepNs} of $period", drawnTogether.stepNs * FrameHoles.HOLE_RATIO <= period)
        assertEquals(period, FrameHoles.periodAfter(period, drawnTogether, frames[0].last()))
        assertTrue(FrameHoles.spreadFrom(frame, frames[0].last()))
        assertFalse(FrameHoles.spreadFrom(drawnTogether, frames[0].last()))
        assertFalse(FrameHoles.spreadFrom(frame, lastTNs = null))
    }

    /**
     * Both streams of the reference part, read frame by frame as every reader reads them: the three
     * holes the recordings were found to hold there, each from the last sample of the frame before it in
     * the file, to within the 128 ns a `double` rounds the SDK's stamps to.
     */
    @Test
    fun theHolesOfTheReferencePartAreFoundFromTheFrameBeforeThem() {
        val lines = lostFrames.readLines()
        val decode = RawDecoders.forHeaderLine(lines.first(), lostFrames)
        val periods = HashMap<String, Long>()
        val lastTNs = HashMap<String, Long>()
        val found = mutableListOf<Triple<Int, String, FrameHole>>()
        lines.forEachIndexed { index, line ->
            val (stream, tNs) = when (val record = (decode(line) as RawLine.Record).record) {
                is EcgRecord -> RawStreams.ECG to record.tNs
                is AccRecord -> RawStreams.ACC to record.tNs
                else -> return@forEachIndexed
            }
            val stamps = FrameStamps.of(tNs)
            FrameHoles.holeBefore(stamps, periods[stream])?.let { hole ->
                found += Triple(index + 1, stream, hole)
                assertNear(requireNotNull(lastTNs[stream]), hole.fromTNs)
                val retimed = FrameHoles.retimed(tNs, hole)
                retimed.zipWithNext { a, b -> b - a }.forEach { assertEquals("line ${index + 1}", hole.periodNs, it.toDouble(), 1.0) }
            }
            FrameHoles.periodAfter(periods[stream], stamps, lastTNs[stream])?.let { periods[stream] = it }
            lastTNs[stream] = tNs.last()
        }
        // Lines 11,214, 11,216 and 11,228 of the whole recording.
        assertEquals(listOf(46 to RawStreams.ACC, 48 to RawStreams.ECG, 60 to RawStreams.ACC), found.map { it.first to it.second })
        assertEquals(listOf(10, 1, 1), found.map { it.third.framesLost })
        // ECG's one frame: 73 samples and a step at its period, about 0.569 s.
        val ecg = found[1].third
        assertEquals(74 * ecg.periodNs, (ecg.toTNs - ecg.fromTNs).toDouble(), 256.0)
        assertEquals(periods.getValue(RawStreams.ECG).toDouble(), ecg.periodNs, periods.getValue(RawStreams.ECG) * 0.001)
    }

    private fun assertNear(expected: Long, actual: Long) = assertTrue("$actual is ${actual - expected} ns from $expected", abs(actual - expected) <= 256)
}
