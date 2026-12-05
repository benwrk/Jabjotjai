package com.benwrk.jabjotjai.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The colours the running recording's past is drawn in (decision `0062`). */
class PastColorsTest {

    private val signals = listOf(MonitorColors.Ecg, MonitorColors.AccX, MonitorColors.AccY, MonitorColors.AccZ, MonitorColors.Text)

    /** Each is its signal's own, half way to the monitor's secondary grey in each sRGB channel, to within a step of 1/255. */
    @Test
    fun eachSignalIsMutedHalfWayToGrey() {
        for (signal in signals) {
            val past = MonitorColors.past(signal)
            for ((channel, of) in listOf<Pair<String, (Color) -> Float>>("red" to { it.red }, "green" to { it.green }, "blue" to { it.blue })) {
                assertEquals("$signal's $channel", (of(signal) + of(MonitorColors.Secondary)) / 2, of(past), 1f / 255)
            }
        }
    }

    /** So the three accelerometer axes, drawn on one row, are still told apart in the past. */
    @Test
    fun noTwoSignalsAreMutedToTheSameColour() {
        val past = signals.map(MonitorColors::past)
        assertEquals(past.size, past.toSet().size)
        for (signal in signals) assertNotEquals(signal, MonitorColors.past(signal))
    }

    /** A colour that is not a signal's, such as the clipped stretches' white, stays as it is. */
    @Test
    fun aColourThatIsNotASignalsStays() {
        assertEquals(MonitorColors.Clipped, MonitorColors.past(MonitorColors.Clipped))
        assertEquals(MonitorColors.Warning, MonitorColors.past(MonitorColors.Warning))
    }
}
