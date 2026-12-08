package com.benwrk.jabjotjai.monitor

import com.benwrk.jabjotjai.raw.HeaderRecord

/**
 * A stretch of a recording's timeline with nothing recorded in it, from [fromNs] to [toNs] on the
 * clock the timeline is drawn on: a dropout, or an interruption between two segments.
 */
data class TimelineGap(val fromNs: Long, val toNs: Long) {
    /** Whether [ns] is in it: from its start, and up to but not at its end, where recording resumes. */
    operator fun contains(ns: Long): Boolean = ns >= fromNs && ns < toNs
}

/** A segment as the timeline marks it: recorded from [startNs] to [endNs], but for its [dropouts]. */
class TimelineSegment(val startNs: Long, val endNs: Long, val dropouts: List<TimelineGap>)

/** This segment, no longer being written, as the timeline marks it: to its last line, with every dropout it read. */
fun EarlierSegment.onTimeline(): TimelineSegment = TimelineSegment(startNs, endNs, timeline.dropouts(openUntilNs = endNs))

/**
 * The gaps on this finished recording's timeline, once its segments are read, and none until then.
 * They are worked out up to its last line ([Viewing.endNs]), not to where its timeline ends
 * ([Viewing.timelineEndNs]): the second after its last line, which it plays on for so the waveforms
 * draw its last samples, holds nothing that was lost, and is not a gap.
 */
fun Viewing.timelineGaps(): List<TimelineGap> {
    val segments = (read as? EarlierTrends.Read)?.segments ?: return emptyList()
    return timelineGaps(startNs, endNs, segments.map { it.onTimeline() })
}

/**
 * The gaps on a timeline that runs from [startNs] to [endNs] over [segments]: every stretch that
 * none of them covers, which is an interruption between two of them, or a part that could not be
 * read and so shows nothing, as playing through it does; and every dropout within one. They are
 * clipped to the timeline, oldest first, and merged where they meet or overlap, so a gap is never
 * drawn as two.
 */
fun timelineGaps(startNs: Long, endNs: Long, segments: List<TimelineSegment>): List<TimelineGap> {
    val gaps = ArrayList<TimelineGap>()
    var coveredToNs = startNs
    for (segment in segments.sortedBy { it.startNs }) {
        if (segment.startNs > coveredToNs) gaps += TimelineGap(coveredToNs, segment.startNs)
        coveredToNs = maxOf(coveredToNs, segment.endNs)
        gaps += segment.dropouts
    }
    if (endNs > coveredToNs) gaps += TimelineGap(coveredToNs, endNs)
    return mergeGaps(gaps.mapNotNull { gap -> TimelineGap(gap.fromNs.coerceAtLeast(startNs), gap.toNs.coerceAtMost(endNs)).takeIf { it.toNs > it.fromNs } })
}

/** The interruptions in this finished recording, once its segments are read, and none until then (see [interruptionsBetween]). */
fun Viewing.interruptions(): List<TimelineGap> = (read as? EarlierTrends.Read)?.segments?.let { interruptionsBetween(it) }.orEmpty()

/**
 * The interruptions among [segments], oldest first, on the clock the timeline is drawn on: each from one
 * segment's last line to the start of the segment that continues it, where the app was stopped between
 * two segments (`AGENTS.md`, "Words"), which the monitor says (decision `0086`). [running] is the header
 * of the segment being written, after [segments], for the running recording, and null for a finished one,
 * all of whose segments are in [segments].
 *
 * Between two segments of which the later does not continue the earlier, as either side of one that
 * could not be read and so is not among [segments], is a part that could not be read, not an
 * interruption, and is left out. So is what follows a segment that stopped being readable part-way
 * ([EarlierSegment.readWhole]): from where its reading stopped it holds recorded data that could not
 * be read, up to its last line, which is not known here, and only then the interruption.
 */
fun interruptionsBetween(segments: List<EarlierSegment>, running: HeaderRecord? = null): List<TimelineGap> {
    class Span(val segment: String, val continues: String?, val startNs: Long, val endNs: Long, val readWhole: Boolean)

    val spans = segments.map { Span(it.header.segment, it.header.continues, it.startNs, it.endNs, it.readWhole) } +
        listOfNotNull(running?.let { Span(it.segment, it.continues, it.start.monoNs, it.start.monoNs, readWhole = true) })
    return spans.sortedBy { it.startNs }.zipWithNext().mapNotNull { (before, after) ->
        TimelineGap(before.endNs, after.startNs).takeIf { after.continues == before.segment && before.readWhole && it.toNs > it.fromNs }
    }
}

/** [gaps] oldest first, each that meets or overlaps the one before joined to it. */
internal fun mergeGaps(gaps: List<TimelineGap>): List<TimelineGap> {
    val merged = ArrayList<TimelineGap>()
    for (gap in gaps.sortedBy { it.fromNs }) {
        val last = merged.lastOrNull()
        if (last != null && gap.fromNs <= last.toNs) {
            merged[merged.size - 1] = last.copy(toNs = maxOf(last.toNs, gap.toNs))
        } else {
            merged += gap
        }
    }
    return merged
}
