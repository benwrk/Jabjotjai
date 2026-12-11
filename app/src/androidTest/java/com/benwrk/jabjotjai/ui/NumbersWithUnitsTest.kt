package com.benwrk.jabjotjai.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A number is joined to its unit with a no-break space (`docs/rules/ui.md`, decision `0135`), so the two
 * never go onto different lines: in the picker, the cog menu, the bin and the top bar's tips. Read from the
 * strings as the app formats them, once the resource compiler has turned each escape into the character.
 */
@RunWith(AndroidJUnit4::class)
class NumbersWithUnitsTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun eachNumberIsJoinedToItsUnit() {
        val texts = mapOf(
            "picker_rssi" to (context.getString(R.string.picker_rssi, -60) to listOf("-60 dBm")),
            "tip_rr" to (context.getString(R.string.tip_rr, "690") to listOf("690 ms")),
            "display_trace_mm_per_second" to (context.getString(R.string.display_trace_mm_per_second, "25") to listOf("25 mm/s")),
            "display_trace_mm_per_g" to (context.getString(R.string.display_trace_mm_per_g, "5") to listOf("5 mm/g")),
            "display_trace_range_value" to (context.getString(R.string.display_trace_range_value, 40, "bpm") to listOf("40 bpm")),
            "display_unavailable_high_ceiling" to (context.getString(R.string.display_unavailable_high_ceiling, 300, "bpm") to listOf("300 bpm")),
            "display_pulse_hint" to (context.getString(R.string.display_pulse_hint) to listOf("1 mV", "0 mV")),
            "bin_hint" to (context.getString(R.string.bin_hint) to listOf("30 days")),
        )
        for ((name, formatted) in texts) {
            val (text, joined) = formatted
            for (pair in joined) {
                val number = pair.substringBefore(' ')
                val unit = pair.substringAfter(' ')
                assertTrue("$name: \"$text\"", text.contains("$number$NO_BREAK_SPACE$unit"))
            }
        }
    }

    private companion object {
        const val NO_BREAK_SPACE = '\u00A0'
    }
}
