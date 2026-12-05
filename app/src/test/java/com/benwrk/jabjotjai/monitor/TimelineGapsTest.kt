package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineGapsTest {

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
}
