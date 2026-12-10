package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.capture.NotificationContent
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.ui.assertUnbroken
import com.benwrk.jabjotjai.ui.monitor.densityAt
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The readings on Main's card for the running recording, in the room the card gives them: each value
 * whole on one line, a number with its percent sign never broken (`docs/rules/ui.md`).
 */
@RunWith(AndroidJUnit4::class)
class RunningReadingsTest {

    @get:Rule
    val rule = createComposeRule()

    private var window by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)

    private val content = NotificationContent(
        bpm = 73,
        rrMs = 813,
        contact = true,
        connection = RawEvents.CONNECTED,
        dropouts = 0,
        batteryPercentage = 90,
        readFailed = false,
    )

    /**
     * In a window 229 dp wide the sensor's battery broke into "90" and "%", and skin contact's OK was drawn
     * over it, the four readings squeezed into one row beside the heart rate (an emulator, `wm size`).
     */
    @Test
    fun inAWindowAsNarrowAsHalfAPhoneEveryReadingIsWholeAtEveryTextSize() {
        val frameClock = mutableLongStateOf(0L)
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                JabjotjaiTheme {
                    // The room Main gives the readings: the window, less the list's margins of 16 dp and the
                    // card's of 12 dp each side.
                    Box(Modifier.requiredWidth(window - 32.dp)) {
                        RunningReadings(content, beats = { emptyList() }, frameClock, Modifier.padding(horizontal = 12.dp))
                    }
                }
            }
        }
        for (scale in listOf(1f, 2f)) {
            for (across in listOf(229.dp, 411.dp)) {
                window = across
                fontScale = scale
                rule.assertUnbroken("$across at a text size of $scale", "90%", "OK", "73")
            }
        }
    }
}
