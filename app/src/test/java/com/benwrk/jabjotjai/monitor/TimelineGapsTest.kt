package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TimelineGapsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val s = 1_000_000_000L

    private fun segment(from: Long, to: Long, vararg dropouts: TimelineGap) = TimelineSegment(from * s, to * s, dropouts.toList())

    private fun gap(from: Long, to: Long) = TimelineGap(from * s, to * s)

    @Test
    fun theTimeBetweenTwoSegmentsIsAGapAndNothingElseIs() {
        assertEquals(listOf(gap(40, 100)), timelineGaps(0, 160 * s, listOf(segment(0, 40), segment(100, 160))))
    }

    /** A night interrupted twice, with its segments given in any order. */
    @Test
    fun eachInterruptionIsAGapOfItsOwn() {
        val segments = listOf(segment(200, 300), segment(0, 100), segment(130, 180))
        assertEquals(listOf(gap(100, 130), gap(180, 200)), timelineGaps(0, 300 * s, segments))
    }

    /**
     * A segment that could not be read is not among those read, and plays as nothing, so its time
     * joins the interruptions either side of it in one gap.
     */
    @Test
    fun aSegmentThatCouldNotBeReadIsPartOfTheGapItStandsIn() {
        assertEquals(listOf(gap(40, 200)), timelineGaps(0, 300 * s, listOf(segment(0, 40), segment(200, 300))))
    }

    /** A finished recording's timeline starts at its first segment, which may be one that could not be read. */
    @Test
    fun aTimelineThatStartsBeforeItsFirstSegmentReadStartsWithAGap() {
        assertEquals(listOf(gap(0, 50)), timelineGaps(0, 100 * s, listOf(segment(50, 100))))
    }

    @Test
    fun aLastSegmentThatCouldNotBeReadLeavesTheEndAGap() {
        assertEquals(listOf(gap(60, 100)), timelineGaps(0, 100 * s, listOf(segment(0, 60))))
    }

    @Test
    fun nothingReadIsOneGapAcrossTheWholeTimeline() {
        assertEquals(listOf(gap(0, 100)), timelineGaps(0, 100 * s, emptyList()))
    }

    @Test
    fun dropoutsAreGapsWithinTheirSegments() {
        val segments = listOf(segment(0, 100, gap(10, 12), gap(50, 70)), segment(130, 200, gap(150, 151)))
        assertEquals(listOf(gap(10, 12), gap(50, 70), gap(100, 130), gap(150, 151)), timelineGaps(0, 200 * s, segments))
    }

    /** A dropout open when its segment ended runs into the interruption after it, which is the same gap. */
    @Test
    fun aDropoutThatMeetsAnInterruptionIsOneGapWithIt() {
        val segments = listOf(segment(0, 100, gap(90, 100)), segment(130, 200))
        assertEquals(listOf(gap(90, 130)), timelineGaps(0, 200 * s, segments))
    }

    /** The running recording's earlier segments may be read only as far back as the timeline goes, or past it. */
    @Test
    fun gapsAreClippedToTheTimeline() {
        val segments = listOf(segment(0, 100, gap(5, 20)), segment(150, 300, gap(280, 320)))
        assertEquals(listOf(gap(10, 20), gap(100, 150), gap(280, 290)), timelineGaps(10 * s, 290 * s, segments))
    }

    @Test
    fun aRecordingWithNoGapsHasNone() {
        assertEquals(emptyList<TimelineGap>(), timelineGaps(0, 100 * s, listOf(segment(0, 100))))
        assertEquals(emptyList<TimelineGap>(), timelineGaps(0, 0, emptyList()))
    }

    /**
     * A finished recording's timeline runs a second past its last line, so the waveforms draw its last
     * samples ([finishedEndNs]). Gaps worked out to that end took the second for one, so every
     * recording's line ended in a break at least 3 dp wide and a screen reader heard "in a gap" there.
     * Each reference recording is opened as the viewer opens it, and its gaps are those it holds.
     */
    @Test
    fun aFinishedRecordingsGapsAreThoseItHoldsAndNotTheSecondItPlaysOnFor() {
        val reference = File(requireNotNull(javaClass.classLoader?.getResource("raw-reference")) { "reference recordings missing" }.toURI())
        val found = sortedMapOf<String, List<TimelineGap>>()
        val starts = mutableMapOf<String, Long>()
        for (schema in reference.listFiles { file -> file.isDirectory }.orEmpty().sorted()) {
            val copy = File(folder.root, schema.name).apply { mkdirs() }
            schema.listFiles().orEmpty().forEach { it.copyTo(File(copy, it.name)) }
            for (recording in RecordingIndex.read(copy).recordings) {
                val viewing = viewed(recording)
                val gaps = viewing.timelineGaps()
                for (gap in gaps) assertTrue("${recording.id}: $gap reaches past the last line, ${viewing.endNs}", gap.toNs <= viewing.endNs)
                assertTrue(viewing.timelineEndNs > viewing.endNs)
                found[recording.id] = gaps
                starts[recording.id] = viewing.startNs
            }
        }
        val counts = found.mapValues { it.value.size }
        // 2.1: Bluetooth switched off twice, the second time until Stop, which ends that gap at the last line.
        assertEquals("gaps in $found", 2, counts["20261130T160236Z-f075"])
        val bluetoothOff = requireNotNull(found["20261130T160236Z-f075"])
        // The 1.2 pair's interruption.
        assertEquals("gaps in $found", 1, counts["20261127T131351Z-3af1"])
        // A wait for the first frames of over a minute is a dropout from the segment's start (decision
        // `0078`): 1.0's sensor never connected in its 3 minutes, and 2.0's part of a run is cut from its
        // header to lines 63 minutes later, so it reads as a sensor that sent nothing for that long.
        val waitedFor = listOf("20261127T100423Z-3cf1", "20261128T151143Z-88c6")
        for (id in waitedFor) assertEquals("gaps in $found", starts[id], found[id]?.singleOrNull()?.fromNs)
        // Every other reference recording holds no gap that the timeline marks.
        assertEquals("gaps in $found", 0, counts.filterKeys { it != "20261130T160236Z-f075" && it != "20261127T131351Z-3af1" && it !in waitedFor }.values.sum())
        assertTrue(bluetoothOff.last().toNs > bluetoothOff.last().fromNs)
    }

    /** [recording] as the viewer has it once its segments are read (see [MonitorViewModel.view]). */
    private fun viewed(recording: Recording): Viewing {
        val first = recording.segments.first().header
        val last = recording.segments.last()
        val read = readRecordingTrends(MonitorModel(keepNs = 0), recording)
        val listedEndNs = last.last?.monoNs ?: last.header.start.monoNs
        val trends = EarlierTrends.Read(last.id, TrendSnapshot.EMPTY, TrendSnapshot.EMPTY, read.unreadable, read.read)
        return Viewing(
            recording,
            startNs = first.start.monoNs + clockShiftNs(first, last.header),
            endNs = maxOf(listedEndNs, read.read.maxOfOrNull { it.endNs } ?: listedEndNs),
            read = trends,
        )
    }
}
