package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.raw.Samples
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.Segment
import com.benwrk.jabjotjai.recordings.SegmentEnding
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * The day of each of Main's list's items, which the fast scroller's bubble names for the item at the top of
 * the screen. It once left out the "Past recordings" heading, so from there on each item was given the day of
 * the item after it, and the bubble over a day's last recording named the next day.
 */
class MainItemsTest {

    private fun recording(segment: String) =
        Recording(listOf(Segment(File("$segment.jsonl"), Samples.header.copy(segment = segment), bytes = 0, last = null, ending = SegmentEnding.Open)))

    private val nov28 = LocalDate.of(2026, 11, 28)
    private val nov27 = LocalDate.of(2026, 11, 27)
    private val days = linkedMapOf(nov28 to listOf(recording("a"), recording("b")), nov27 to listOf(recording("c")))

    @Test
    fun eachItemHasTheDayOfTheItemAtItsPlaceInTheList() {
        // The top, Past recordings, each day's heading and its recordings, then the files that cannot be read.
        assertEquals(listOf(null, null, nov28, nov28, nov28, nov27, nov27, null), mainItemDays(days, unreadable = true))
        // The bubble over the 28th's last recording names the 28th.
        assertEquals(nov28, RecordingText.dayAt(mainItemDays(days, unreadable = true), 4))
    }

    @Test
    fun withNoRecordingsThereIsNoHeadingAboveThem() {
        assertEquals(listOf(null), mainItemDays(emptyMap(), unreadable = false))
        assertEquals(listOf(null, null), mainItemDays(emptyMap(), unreadable = true))
    }
}
