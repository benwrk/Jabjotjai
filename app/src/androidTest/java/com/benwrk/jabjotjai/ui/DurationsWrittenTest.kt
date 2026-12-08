// Every assertion here puts the expected value first. The IDE takes the call under test, given
// literals, for the expected value, and would swap them.
@file:Suppress("KotlinMisorderedAssertEqualsArguments")

package com.benwrk.jabjotjai.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How a duration is written and said (`docs/rules/ui.md`): its three largest units together, each after
 * the first with two digits, those at the end left out when zero but where it counts up as it is
 * watched. On a device, since the words are the app's resources; which units a length has is checked on
 * the JVM (`DurationsTest`).
 */
@RunWith(AndroidJUnit4::class)
class DurationsWrittenTest {

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private val second = 1_000L
    private val minute = 60 * second
    private val hour = 60 * minute
    private val day = 24 * hour

    private fun short(ms: Long) = Durations.short(resources, ms)

    private fun counting(ms: Long) = Durations.counting(resources, ms)

    private fun spoken(ms: Long) = Durations.spoken(resources, ms)

    @Test
    fun aDurationIsWrittenInItsThreeLargestUnits() {
        assertEquals("2h15m08s", short(2 * hour + 15 * minute + 8 * second + 999))
        assertEquals("1d02h15m", short(day + 2 * hour + 15 * minute + 59 * second))
        assertEquals("1m05s", short(minute + 5 * second))
        assertEquals("39s", short(39 * second))
        assertEquals("0.4s", short(450))
    }

    /** Leaving out the zero in the middle would put seconds straight after hours: "1h08s". */
    @Test
    fun unitsAtTheEndAreLeftOutWhenZeroAndAZeroInTheMiddleIsKept() {
        assertEquals("2h15m", short(2 * hour + 15 * minute))
        assertEquals("1h", short(hour))
        assertEquals("15m", short(15 * minute))
        assertEquals("1d02h", short(day + 2 * hour))
        assertEquals("1d", short(day))
        assertEquals("1h00m08s", short(hour + 8 * second))
        assertEquals("1d00h15m", short(day + 15 * minute))
    }

    /**
     * Counting up, as a running recording's length on Main does, the zeros at
     * the end stay, so the text does not shorten for a second at each whole minute.
     */
    @Test
    fun aDurationThatCountsUpKeepsEveryUnit() {
        assertEquals("2h14m59s", counting(2 * hour + 14 * minute + 59 * second))
        assertEquals("2h15m00s", counting(2 * hour + 15 * minute))
        assertEquals("1h00m00s", counting(hour))
        assertEquals("1m00s", counting(minute))
        assertEquals("1d00h00m", counting(day))
        // Otherwise as written anywhere else.
        assertEquals("2h15m08s", counting(2 * hour + 15 * minute + 8 * second))
        assertEquals("39s", counting(39 * second))
    }

    @Test
    fun aScreenReaderHearsEachUnitThatIsNotZeroInWords() {
        assertEquals("2 hours 15 minutes 8 seconds", spoken(2 * hour + 15 * minute + 8 * second))
        assertEquals("1 day 2 hours 15 minutes", spoken(day + 2 * hour + 15 * minute))
        assertEquals("1 hour 8 seconds", spoken(hour + 8 * second))
        assertEquals("1 hour", spoken(hour))
        assertEquals("1 minute 5 seconds", spoken(minute + 5 * second))
        assertEquals("39 seconds", spoken(39 * second))
        assertEquals("0.4 seconds", spoken(450))
    }
}
