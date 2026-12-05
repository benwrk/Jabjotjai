package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

/**
 * The bar that names a finished recording being viewed: Back takes a finger and its title is shown
 * whole, on a phone held either way, at the default text size and the largest. Run on a device or an
 * emulator; CI runs only the unit tests.
 */
@RunWith(AndroidJUnit4::class)
class ViewingBarTest {

    @get:Rule
    val rule = createComposeRule()

    private var width by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)

    /** On the test phone at 2.0 on 2026-12-01 its title was cut to "Back Viewing Dec 1,". */
    @Test
    fun backTakesAFingerAndTheTitleIsWholeOnAPhoneAtEveryTextSize() {
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    // A date and time as long as any: December the 28th, at 23:59.
                    ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 2, onBack = {})
                }
            }
        }
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                rule.assertEveryControlTakesAFinger(BAR, case, count = 1)
                // The title and the note of what could not be read may take more lines; Back may not.
                rule.assertTextIsWhole(BAR, case, mayWrap = { it != "Back" })
            }
        }
    }

    private companion object {
        const val BAR = "bar"

        /** 2026-12-28 at 23:59 in the device's time zone. */
        val LONGEST_DAY_MS = Calendar.getInstance().apply { set(2026, 11, 28, 23, 59, 0) }.timeInMillis
    }
}
