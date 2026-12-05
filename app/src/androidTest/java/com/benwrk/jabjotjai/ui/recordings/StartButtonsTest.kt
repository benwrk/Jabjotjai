package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.ui.components.Unavailable
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Main's start buttons (`docs/spec.md` 0.11 items 2 and 6): New recording starts with the sensor it
 * names, and while the offer to resume shows, it is unavailable: a tap explains why and starts
 * nothing, and a screen reader hears why. Run on a device or an emulator; CI runs only the unit
 * tests.
 */
@RunWith(AndroidJUnit4::class)
class StartButtonsTest {

    @get:Rule
    val rule = createComposeRule()

    private val sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55")
    private val started = mutableListOf<Sensor>()
    private var explained = 0

    private fun show(unavailable: Boolean) {
        rule.setContent {
            StartButtons(
                sensor,
                onStartWith = { started += it },
                onScan = {},
                main = !unavailable,
                unavailable = if (unavailable) Unavailable(HEARD) { explained++ } else null,
            )
        }
    }

    private fun newRecording() = rule.onNode(hasText("New recording with", substring = true) and hasClickAction())

    @Test
    fun newRecordingStartsWithTheSensorItNames() {
        show(unavailable = false)
        newRecording().performClick()
        assertEquals(listOf(sensor), started)
        assertEquals(0, explained)
    }

    @Test
    fun whileTheOfferShowsATapExplainsAndStartsNothing() {
        show(unavailable = true)
        newRecording().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, HEARD))
        newRecording().performClick()
        assertEquals(emptyList<Sensor>(), started)
        assertEquals(1, explained)
    }

    private companion object {
        const val HEARD = "Unavailable. Resume or dismiss the stopped recording first"
    }
}
