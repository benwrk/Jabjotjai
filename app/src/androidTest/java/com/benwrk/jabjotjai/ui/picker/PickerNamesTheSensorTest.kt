package com.benwrk.jabjotjai.ui.picker

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The picker's card says which sensor New recording on Main starts with now, as New recording names it, so a
 * sensor is chosen knowing which one is in use: "New recording uses ⦿ A1B2C3D4", heard with the sensor's whole
 * name. It said nothing of it; with none to start with, it still says nothing.
 */
@RunWith(AndroidJUnit4::class)
class PickerNamesTheSensorTest {

    @get:Rule
    val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val application = instrumentation.targetContext.applicationContext as FakeSensorApplication
    private lateinit var viewModel: ScanViewModel

    @After
    fun stopScanning() {
        instrumentation.runOnMainSync { viewModel.close() }
    }

    private fun show(startsWith: Sensor?) {
        instrumentation.runOnMainSync { viewModel = ScanViewModel(application) }
        rule.setContent { JabjotjaiTheme { DevicePickerScreen(viewModel = viewModel, failure = null, onPick = {}, startsWith = startsWith) } }
        rule.waitForIdle()
    }

    @Test
    fun itSaysWhichSensorNewRecordingUses() {
        show(Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"))
        rule.onNode(hasText("New recording uses", substring = true) and hasText("A1B2C3D4", substring = true)).assertExists()
    }

    @Test
    fun withNoSensorToStartWithItSaysNothingOfOne() {
        show(null)
        rule.onNode(hasText("New recording uses", substring = true)).assertDoesNotExist()
        rule.onNode(hasContentDescription("New recording uses", substring = true)).assertDoesNotExist()
    }
}
