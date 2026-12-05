// Every assertion here puts the expected value first. The IDE takes the call under test, given
// literals, for the expected value, and would swap them.
@file:Suppress("KotlinMisorderedAssertEqualsArguments")

package com.benwrk.jabjotjai.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * How a sensor is named on screen: its icon and id in place of "Polar H10" on every line, while a
 * screen reader still hears the whole name.
 */
class SensorTest {

    @Test
    fun aPolarNameIsItsMakerModelAndId() {
        assertEquals(SensorName("Polar", "H10", "A1B2C3D4", "Polar H10 A1B2C3D4"), SensorName.of("Polar H10 A1B2C3D4"))
    }

    @Test
    fun aModelOfMoreThanOneWordKeepsTheLastWordAsTheId() {
        assertEquals(SensorName("Polar", "Verity Sense", "1A2B3C4D", "Polar Verity Sense 1A2B3C4D"), SensorName.of("Polar Verity Sense 1A2B3C4D"))
    }

    @Test
    fun aNameInAnotherFormIsAllId() {
        assertEquals(SensorName(null, null, "Strap 77", "Strap 77"), SensorName.of("  Strap 77 "))
        assertEquals(SensorName(null, null, "Polar A1B2C3D4", "Polar A1B2C3D4"), SensorName.of("Polar A1B2C3D4"))
    }

    @Test
    fun theIconIsHeardAsTheMakerAndModel() {
        val name = SensorName.of("Polar H10 A1B2C3D4")
        assertEquals("Polar H10", name.spokenKind("Sensor"))
        assertEquals("Sensor", SensorName.of("Strap 77").spokenKind("Sensor"))
    }

    @Test
    fun theMarkBecomesTheIconAndIdAndTheTextReadsAsTheWholeName() {
        val name = SensorName.of("Polar H10 A1B2C3D4")
        // The string holds the icon's alternate text, which a screen reader reads, where the icon is drawn.
        assertEquals("Start with Polar H10 A1B2C3D4", withSensor("Start with $SENSOR_MARK", name, name.spokenKind("Sensor")).text)
        assertEquals("Recording since 16:27 · Polar H10 A1B2C3D4", withSensor("Recording since 16:27 · $SENSOR_MARK", name, "Polar H10").text)
    }

    @Test
    fun textWithoutTheMarkIsLeftAsItIs() {
        assertEquals("Start", withSensor("Start", SensorName.of("Polar H10 A1B2C3D4"), "Polar H10").text)
    }
}
