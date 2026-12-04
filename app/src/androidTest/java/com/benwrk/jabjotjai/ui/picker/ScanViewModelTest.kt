package com.benwrk.jabjotjai.ui.picker

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** How often the picker scans, counted by the fake sensor it looks for. Run on a device or an emulator. */
@RunWith(AndroidJUnit4::class)
class ScanViewModelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val application = instrumentation.targetContext.applicationContext as FakeSensorApplication

    @Test
    fun thePickerScansOnceEachTimeItOpens() {
        val searchesBefore = application.fakeSensor.searches
        lateinit var viewModel: ScanViewModel
        fun onMain(act: () -> Unit): Int {
            instrumentation.runOnMainSync(act)
            instrumentation.waitForIdleSync()
            return application.fakeSensor.searches - searchesBefore
        }

        assertEquals(
            1,
            onMain {
                viewModel = ScanViewModel(application)
                viewModel.open()
            },
        )
        // As when the device is turned, and the picker shows again without having closed.
        assertEquals(1, onMain { viewModel.open() })
        assertEquals(2, onMain { viewModel.scan() })
        assertEquals(
            3,
            onMain {
                viewModel.close()
                viewModel.open()
            },
        )
        onMain { viewModel.close() }
    }
}
