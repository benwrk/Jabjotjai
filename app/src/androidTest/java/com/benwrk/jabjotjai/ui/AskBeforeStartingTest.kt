package com.benwrk.jabjotjai.ui

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The questions before a start, as the screen asks them, when the activity is recreated while the
 * operating system asks for the Bluetooth permissions, as when the device is turned: the answer is
 * handed to the new activity's launcher as it registers, and with the device's Bluetooth off it goes
 * straight on to ask for Bluetooth to be turned on (decision `0061`). Asked through a launcher not
 * yet registered, that crashed the app.
 */
@RunWith(AndroidJUnit4::class)
class AskBeforeStartingTest {

    @get:Rule
    val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    /** Whether the app holds the Bluetooth permissions, as the screen is told; set on the main thread. */
    private var permitted = false

    /** The app's context, but with the Bluetooth permissions granted only while [permitted]. */
    private val device = object : ContextWrapper(context) {
        override fun checkPermission(permission: String, pid: Int, uid: Int): Int = when {
            permission !in BLUETOOTH_PERMISSIONS -> super.checkPermission(permission, pid, uid)
            permitted -> PackageManager.PERMISSION_GRANTED
            else -> PackageManager.PERMISSION_DENIED
        }
    }

    /** What the screen launched, by request code, in place of the operating system's dialogs; read on the main thread. */
    private val launched = mutableListOf<Pair<Int, Any?>>()

    /** Keeps answers as the activity's registry does, but records each launch rather than showing it. */
    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            launched += requestCode to input
        }
    }
    private val registryHolder = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry get() = registry
    }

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
    fun permissionsGivenWhileTheActivityIsRecreatedGoOnToAskForBluetoothThenStart() {
        assertNotNull("the device has a Bluetooth adapter", adapter)
        switchBluetooth(on = false)
        val sensor = StartRequest.New("A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")
        val started = mutableListOf<StartRequest>()
        var questions: StartQuestions? = null
        // Whether the screen is there: taken away and brought back with what it saved, as the activity is
        // when it is recreated.
        var shown by mutableStateOf(true)
        rule.setContent {
            CompositionLocalProvider(LocalContext provides device, LocalActivityResultRegistryOwner provides registryHolder) {
                val saved = rememberSaveableStateHolder()
                if (shown) {
                    saved.SaveableStateProvider("screen") {
                        questions = rememberStartQuestions(onRefused = {}, onStart = { started += it })
                    }
                }
            }
        }

        rule.runOnIdle { questions!!.ask(sensor, turnOnBluetooth = true, askNotifications = false) }
        val permissions = rule.runOnIdle { launched.toList() }.single()
        assertTrue("the permissions asked for: ${permissions.second}", permissions.second is Array<*>)

        // Recreated while the dialog shows, and the permissions given meanwhile.
        rule.runOnIdle { shown = false }
        rule.runOnIdle {
            permitted = true
            registry.dispatchResult(permissions.first, Activity.RESULT_OK, null)
        }
        rule.runOnIdle { shown = true }

        val bluetooth = rule.runOnIdle { launched.drop(1) }.single()
        assertEquals("asked to turn Bluetooth on", BluetoothAdapter.ACTION_REQUEST_ENABLE, (bluetooth.second as Intent).action)
        assertEquals("nothing started before the answer", emptyList<StartRequest>(), rule.runOnIdle { started.toList() })
        // Refused, as the decision has the recording start whatever is answered.
        rule.runOnIdle { registry.dispatchResult(bluetooth.first, Activity.RESULT_CANCELED, null) }
        assertEquals(listOf<StartRequest>(sensor), rule.runOnIdle { started.toList() })
    }

    private companion object {
        const val SWITCH_MS = 15_000L
    }
}
