package com.benwrk.jabjotjai.ui.recordings

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * How many days after its start a recording ended, as the raised number after its end on Main
 * (`docs/spec.md` `main-row`): counted in calendar days of the zone given, not in 24-hour spans.
 */
class RecordingTextTest {

    private val bangkok = ZoneId.of("Asia/Bangkok")

    private fun wallMs(isoWithOffset: String): Long = OffsetDateTime.parse(isoWithOffset).toInstant().toEpochMilli()

    @Test
    fun aRecordingAcrossMidnightEndsADayLater() {
        // 80 minutes, but on the next day.
        assertEquals(1, RecordingText.daysLater(wallMs("2026-11-27T23:50+07:00"), wallMs("2026-11-28T01:10+07:00"), bangkok))
    }

    @Test
    fun aRecordingEndingAt2359TheSameDayEndsNoDayLater() {
        // Almost 24 hours, but on the day it started.
        assertEquals(0, RecordingText.daysLater(wallMs("2026-11-27T00:05+07:00"), wallMs("2026-11-27T23:59:59+07:00"), bangkok))
    }

    @Test
    fun aRecordingOverThreeMidnightsEndsThreeDaysLater() {
        assertEquals(3, RecordingText.daysLater(wallMs("2026-11-27T22:00+07:00"), wallMs("2026-11-30T06:00+07:00"), bangkok))
    }

    @Test
    fun theSameInstantsCountByTheZonesOwnMidnight() {
        // 23:30 to 00:30 in UTC crosses UTC's midnight; in Bangkok the same instants are 06:30 and
        // 07:30 on one day.
        val start = wallMs("2026-11-27T23:30Z")
        val end = wallMs("2026-11-28T00:30Z")
        assertEquals(1, RecordingText.daysLater(start, end, ZoneOffset.UTC))
        assertEquals(0, RecordingText.daysLater(start, end, bangkok))
    }

    // When Main looks again at which day is today, while it stays on screen past midnight.

    @Test
    fun theNextDayStartsAtTheZonesOwnMidnight() {
        assertEquals(30 * 60_000L, RecordingText.untilNextDayMs(wallMs("2026-11-27T23:30+07:00"), bangkok))
        assertEquals(86_400_000L, RecordingText.untilNextDayMs(wallMs("2026-11-28T00:00+07:00"), bangkok))
        // The same instant is 16:30 in UTC, seven and a half hours before UTC's midnight.
        assertEquals(450 * 60_000L, RecordingText.untilNextDayMs(wallMs("2026-11-27T23:30+07:00"), ZoneOffset.UTC))
    }

    @Test
    fun aDayThatAClockChangeShortensEndsAtItsOwnMidnight() {
        // In London the clocks went forward an hour at 01:00 on 29 March 2026, so that day was 23 hours.
        val london = ZoneId.of("Europe/London")
        assertEquals(23 * 3_600_000L, RecordingText.untilNextDayMs(wallMs("2026-03-29T00:00Z"), london))
    }

    // The day the fast scroller's bubble names for an item of Main's list (`docs/spec.md` `main-fast-scroller`).

    private val nov27 = LocalDate.of(2026, 11, 27)
    private val nov28 = LocalDate.of(2026, 11, 28)

    /** Main's items: the buttons on top, 28 Nov's heading and two recordings, 27 Nov's heading and one, the unreadable files. */
    private val items = listOf(null, nov28, nov28, nov28, nov27, nov27, null)

    @Test
    fun anItemOfADayIsThatDay() {
        assertEquals(nov28, RecordingText.dayAt(items, 2))
        assertEquals(nov27, RecordingText.dayAt(items, 5))
    }

    @Test
    fun theButtonsOnTopTakeTheFirstDayBelowThem() {
        assertEquals(nov28, RecordingText.dayAt(items, 0))
    }

    @Test
    fun theUnreadableFilesAtTheEndTakeTheLastDayAboveThem() {
        assertEquals(nov27, RecordingText.dayAt(items, 6))
    }

    @Test
    fun anIndexPastEitherEndIsTakenAsThatEnd() {
        assertEquals(nov28, RecordingText.dayAt(items, -3))
        assertEquals(nov27, RecordingText.dayAt(items, 99))
    }

    @Test
    fun aListWithNoDayHasNone() {
        assertEquals(null, RecordingText.dayAt(listOf(null), 0))
        assertEquals(null, RecordingText.dayAt(emptyList(), 0))
    }

    // The day the offer to resume names for when a recording stopped: a time alone was ambiguous the
    // morning after a recording stopped in the night.

    @Test
    fun aMomentSinceMidnightIsToday() {
        assertEquals(RecordingText.RelativeDay.TODAY, RecordingText.relativeDay(wallMs("2026-11-28T00:00+07:00"), nov28, bangkok))
    }

    @Test
    fun aMomentJustBeforeMidnightIsYesterday() {
        assertEquals(RecordingText.RelativeDay.YESTERDAY, RecordingText.relativeDay(wallMs("2026-11-27T23:59:59+07:00"), nov28, bangkok))
    }

    @Test
    fun aMomentTwoDaysBackIsDated() {
        assertEquals(RecordingText.RelativeDay.OTHER, RecordingText.relativeDay(wallMs("2026-11-26T23:59:59+07:00"), nov28, bangkok))
    }

    @Test
    fun aMomentAfterTodayIsDatedRatherThanCalledToday() {
        // The device's clock set back after the recording stopped.
        assertEquals(RecordingText.RelativeDay.OTHER, RecordingText.relativeDay(wallMs("2026-11-29T00:30+07:00"), nov28, bangkok))
    }

    @Test
    fun theDayIsTheZonesOwn() {
        // 18:00 UTC on 27 Nov is 01:00 on 28 Nov in Bangkok.
        val moment = wallMs("2026-11-27T18:00Z")
        assertEquals(RecordingText.RelativeDay.TODAY, RecordingText.relativeDay(moment, nov28, bangkok))
        assertEquals(RecordingText.RelativeDay.YESTERDAY, RecordingText.relativeDay(moment, nov28, ZoneOffset.UTC))
    }
}
