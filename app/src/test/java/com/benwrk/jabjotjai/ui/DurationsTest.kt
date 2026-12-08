// Every assertion here puts the expected value first. The IDE takes the call under test, given
// literals, for the expected value, and would swap them.
@file:Suppress("KotlinMisorderedAssertEqualsArguments")

package com.benwrk.jabjotjai.ui

import com.benwrk.jabjotjai.ui.DurationParts.Days
import com.benwrk.jabjotjai.ui.DurationParts.Hours
import com.benwrk.jabjotjai.ui.DurationParts.Minutes
import com.benwrk.jabjotjai.ui.DurationParts.Seconds
import com.benwrk.jabjotjai.ui.DurationParts.Tenths
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which units a duration is written in (`docs/rules/ui.md`): its three largest of days, hours, minutes
 * and seconds, or below a second its tenths, counted down. How they are written, and the zeros left
 * out, is checked on a device, against the app's resources (`DurationsWrittenTest`).
 *
 * These pinned the two largest units, until the rule changed to three: "2h15m08s" where it was "2h15m",
 * and "1d02h15m" where it was "1d02h".
 */
class DurationsTest {

    private val second = 1_000L
    private val minute = 60 * second
    private val hour = 60 * minute
    private val day = 24 * hour

    @Test
    fun eachLengthTakesItsThreeLargestUnits() {
        assertEquals(Days(1, 2, 15), DurationParts.of(day + 2 * hour + 15 * minute + 59 * second))
        assertEquals(Hours(14, 4, 30), DurationParts.of(14 * hour + 4 * minute + 30 * second + 999))
        assertEquals(Minutes(1, 50), DurationParts.of(minute + 50 * second + 999))
        assertEquals(Seconds(39), DurationParts.of(39 * second + 999))
    }

    @Test
    fun aZeroBetweenTwoUnitsIsKeptInItsPlace() {
        assertEquals(Hours(1, 0, 8), DurationParts.of(hour + 8 * second))
        assertEquals(Days(1, 0, 15), DurationParts.of(day + 15 * minute))
    }

    @Test
    fun eachUnitBeginsExactlyAtItsBoundary() {
        assertEquals(Minutes(59, 59), DurationParts.of(hour - 1))
        assertEquals(Hours(1, 0, 0), DurationParts.of(hour))
        assertEquals(Hours(23, 59, 59), DurationParts.of(day - 1))
        assertEquals(Days(1, 0, 0), DurationParts.of(day))
        assertEquals(Seconds(59), DurationParts.of(minute - 1))
        assertEquals(Minutes(1, 0), DurationParts.of(minute))
    }

    @Test
    fun aSpanOfTheMonitorIsWholeUnits() {
        // The heart-rate and RR rows' 1 to 60 minutes: "1m" to "30m", then "1h".
        assertEquals(Minutes(30, 0), DurationParts.of(30 * minute))
        assertEquals(Hours(1, 0, 0), DurationParts.of(60 * minute))
    }

    @Test
    fun underASecondIsInTenths() {
        assertEquals(Tenths(4), DurationParts.of(450))
        assertEquals(Tenths(9), DurationParts.of(999))
        assertEquals(Seconds(1), DurationParts.of(second))
    }

    @Test
    fun nothingAtAllIsNoSecondsAndANegativeLengthCountsAsNone() {
        assertEquals(Seconds(0), DurationParts.of(0))
        assertEquals(Seconds(0), DurationParts.of(99))
        assertEquals(Seconds(0), DurationParts.of(-5 * second))
    }
}
