package com.benwrk.jabjotjai.ui.recordings

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * How many days after its start a recording ended, as the raised number after its end on Main
 * (`docs/spec.md` 0.9 item 7): counted in calendar days of the zone given, not in 24-hour spans.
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
}
