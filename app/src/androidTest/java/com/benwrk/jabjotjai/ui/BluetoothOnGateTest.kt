package com.benwrk.jabjotjai.ui

import android.bluetooth.BluetoothManager
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The picker's gate follows the device's Bluetooth as it is switched, by the same command that made
 * `raw-reference/2.1`'s gaps (decision `0061`): it says Bluetooth is off, ending any scan, while it is,
 * and lets the picker show once it is on again.
 */
@RunWith(AndroidJUnit4::class)
class BluetoothOnGateTest {

    @get:Rule
    val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    private fun shell(command: String) {
        val _ = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun switchBluetooth(on: Boolean) {
        shell("cmd bluetooth_manager ${if (on) "enable" else "disable"}")
        val until = System.currentTimeMillis() + SWITCH_MS
        while (adapter?.isEnabled != on && System.currentTimeMillis() < until) Thread.sleep(100)
        assertEquals("Bluetooth switched ${if (on) "on" else "off"}", on, adapter?.isEnabled)
    }

    @After
    fun bluetoothBackOn() {
        switchBluetooth(on = true)
    }

    @Test
    fun withBluetoothOffItSaysSoAndEndsTheScanAndShowsThePickerOnceItIsOn() {
        assertNotNull("the device has a Bluetooth adapter", adapter)
        switchBluetooth(on = true)
        var offs = 0
        rule.setContent { BluetoothOnGate(onOff = { offs++ }) { Text(PICKER) } }
        rule.onNodeWithText(PICKER).assertExists()
        assertEquals(0, offs)

        switchBluetooth(on = false)
        val off = context.getString(R.string.bluetooth_off_title)
        rule.waitUntil(SWITCH_MS) { shown(off) > 0 }
        rule.onNodeWithText(PICKER).assertDoesNotExist()
        rule.onNodeWithText(context.getString(R.string.bluetooth_turn_on)).assertExists()
        assertEquals("the scan ended", 1, offs)

        switchBluetooth(on = true)
        rule.waitUntil(SWITCH_MS) { shown(PICKER) > 0 }
        rule.onNodeWithText(off).assertDoesNotExist()
    }

    /** Shorter than the card, as a phone on its side at a large text size, the card scrolls to its action. */
    @Test
    fun aCardTallerThanTheScreenScrollsToTurnOnBluetooth() {
        assertNotNull("the device has a Bluetooth adapter", adapter)
        switchBluetooth(on = false)
        rule.setContent { Box(Modifier.height(120.dp)) { BluetoothOnGate(onOff = {}) { Text(PICKER) } } }
        rule.onNodeWithText(context.getString(R.string.bluetooth_turn_on)).performScrollTo().assertIsDisplayed()
    }

    /** How many nodes show [text]. */
    private fun shown(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private companion object {
        const val PICKER = "the picker"
        const val SWITCH_MS = 15_000L
    }
}
