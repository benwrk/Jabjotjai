package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.monitor.elapsedText
import com.benwrk.jabjotjai.ui.WindowClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** How the monitor's text follows the device's settings, and what it does where it has too little room. */
class MonitorTextTest {

    /** The test phone, upright and on its side, less its system bars. */
    @Test
    fun onAPhoneOnItsSideTextGrowsToAThirdLargerAtMost() {
        val upright = WindowClass.of(411.dp, 891.dp)
        val onItsSide = WindowClass.of(891.dp, 411.dp)
        assertEquals(2f, monitorFontScale(device = 2f, height = 830.dp, window = upright))
        assertEquals(1f, monitorFontScale(device = 1f, height = 830.dp, window = upright))
        assertEquals(1.3f, monitorFontScale(device = 2f, height = 387.dp, window = onItsSide))
        assertEquals(1.15f, monitorFontScale(device = 1.15f, height = 387.dp, window = onItsSide))
        assertEquals(0.8f, monitorFontScale(device = 0.8f, height = 387.dp, window = onItsSide))
    }

    /**
     * A tablet on its side and a large desktop window, where the text the device's setting gives was a
     * phone's beside a chart several times taller (decision `0136`): larger, but never past Android's
     * largest, and never smaller than the device's.
     */
    @Test
    fun inALargeWindowTextIsLargerToAndroidsLargestAtMost() {
        val tablet = WindowClass.of(1973.dp, 1232.dp)
        assertEquals(1.3f, monitorFontScale(device = 1f, height = 1180.dp, window = tablet))
        assertEquals(1.3f * 1.3f, monitorFontScale(device = 1.3f, height = 1180.dp, window = tablet), 1e-6f)
        assertEquals(2f, monitorFontScale(device = 1.8f, height = 1180.dp, window = tablet))
        assertEquals(2f, monitorFontScale(device = 2f, height = 1180.dp, window = tablet))
        assertEquals(0.85f * 1.3f, monitorFontScale(device = 0.85f, height = 1180.dp, window = tablet), 1e-6f)
        // A device that offers larger text than Android's own keeps its own.
        assertEquals(2.2f, monitorFontScale(device = 2.2f, height = 1180.dp, window = tablet))
        // A foldable's inner screen, as wide as an expanded window, keeps the device's.
        assertEquals(1f, monitorFontScale(device = 1f, height = 900.dp, window = WindowClass.of(855.dp, 949.dp)))
    }

    @Test
    fun numbersAreWrittenInTheFontsOwnDigitsInEveryLanguage() {
        val egypt = Locale.forLanguageTag("ar-EG")
        // What makes the rest mean something: in this language a number is otherwise written in other digits.
        assertEquals("٨٧", String.format(egypt, "%d", 87))
        assertEquals("87", String.format(egypt.withWesternDigits(), "%d", 87))
        assertEquals("the language is kept", "ar", egypt.withWesternDigits().language)
        assertEquals(Locale.US, Locale.US.withWesternDigits())
    }

    /** In Arabic (Egypt) on the test phone on 2026-12-01 the playback bar's times were written in its own digits. */
    @Test
    fun thePlayheadsTimeIsWrittenInTheFontsOwnDigitsInEveryLanguage() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("1:02:05", elapsedText(3_725))
        } finally {
            Locale.setDefault(before)
        }
    }

    /** The viewer's title as Arabic (Egypt) wrote it, which the monitor's left-to-right line turned round. */
    @Test
    fun aDateLosesTheMarksThatTurnItRoundAndNothingElse() {
        assertEquals("30/11/2026, 11:02 م", "30\u200F/11\u200F/2026, 11:02 م".withoutDirectionMarks())
        assertEquals("", "\u200E\u200F\u061C".withoutDirectionMarks())
        assertEquals("Nov 30, 2026", "Nov 30, 2026".withoutDirectionMarks())
    }

    @Test
    fun theCalibrationPulseStaysUnderALabelOfAnyHeight() {
        val room = pulseRoom(height = 100f, labelBottom = 40f, gap = 2f)!!
        assertEquals(42f, room.start)
        assertEquals(98f, room.endInclusive)
    }

    /** It was 20 dp whatever the label's height, and a row lower than that stopped the app as it was drawn. */
    @Test
    fun aRowWithNoRoomUnderItsLabelHasNoPulse() {
        assertNull(pulseRoom(height = 40f, labelBottom = 40f, gap = 2f))
        assertNull(pulseRoom(height = 44f, labelBottom = 40f, gap = 2f))
    }

    @Test
    fun theScalesEndsShrinkOnlyInARowTooLowForBoth() {
        // Ends that fit the room kept for them, so only the row's height can shrink them.
        val widestEnd = 18f
        val room = 24f
        assertEquals(1f, scaleShrink(height = 100f, lineHeight = 30f, margin = 10f, widestEnd = widestEnd, room = room))
        val low = 50f
        val margin = scaleMargin(low, usual = 10f)
        val shrink = scaleShrink(low, lineHeight = 30f, margin = margin, widestEnd = widestEnd, room = room)
        assertTrue("$shrink", shrink > 0f && shrink < 1f)
        // Both lines and the margins just fill the row, so the lower starts no higher than the upper ends.
        assertEquals(low, 2 * 30f * shrink + 2 * margin, 0.01f)
    }

    /**
     * An RR row keeps room for four digits of its scale, and an automatic range of 10,000 ms or more
     * has an end of five, which stood one digit into the trace. In the monitor's monospaced face each
     * digit is as wide as the next.
     */
    @Test
    fun aScaleEndWithMoreDigitsThanItsRoomIsWrittenSmallerToFitIt() {
        val digit = 6f
        val room = 4 * digit
        assertEquals(1f, scaleShrink(height = 100f, lineHeight = 14f, margin = 4f, widestEnd = 4 * digit, room = room))
        val shrink = scaleShrink(height = 100f, lineHeight = 14f, margin = 4f, widestEnd = 5 * digit, room = room)
        assertEquals(0.8f, shrink, 1e-6f)
        assertTrue(5 * digit * shrink <= room)
        // In a row too low for both lines as well, whichever needs the smaller size sets it.
        assertEquals(16f / 28f, scaleShrink(height = 20f, lineHeight = 14f, margin = 2f, widestEnd = 5 * digit, room = room), 1e-6f)
        assertEquals(0.8f, scaleShrink(height = 40f, lineHeight = 14f, margin = 4f, widestEnd = 5 * digit, room = room), 1e-6f)
    }

    /**
     * What a heart-rate or RR row draws its ends by: each measured, and the wider set against the room,
     * so an end of five digits in a room of four is written smaller, at either end of the scale.
     */
    @Test
    fun aRowsScaleEndsAreSizedByTheWiderOfThem() {
        val digit = 6
        val monospaced = { text: String -> IntSize(text.length * digit, 14) }
        val room = 4f * digit
        assertEquals(1f, scaleEndsShrink(high = "2000", low = "300", height = 100f, margin = 4f, room = room, measure = monospaced))
        assertEquals(0.8f, scaleEndsShrink(high = "12000", low = "300", height = 100f, margin = 4f, room = room, measure = monospaced), 1e-6f)
        assertEquals(0.8f, scaleEndsShrink(high = "300", low = "12000", height = 100f, margin = 4f, room = room, measure = monospaced), 1e-6f)
    }
}
