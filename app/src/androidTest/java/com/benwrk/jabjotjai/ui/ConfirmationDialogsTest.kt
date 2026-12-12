package com.benwrk.jabjotjai.ui

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.ui.monitor.DisplaySheet
import com.benwrk.jabjotjai.ui.monitor.MonitorTopBar
import com.benwrk.jabjotjai.ui.recordings.BinScreen
import com.benwrk.jabjotjai.ui.recordings.OwnedViewModels
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Every question asked before what cannot be undone has Cancel and the action named as a verb (`docs/rules/ui.md`):
 * Stop on the monitor said Keep recording, and Restore defaults Keep my settings. The monitor's Stop and the bin's
 * Delete permanently keep their question as the activity is recreated, as when the device is turned: the monitor's
 * was gone after it, and so was the bin's.
 */
@RunWith(AndroidJUnit4::class)
class ConfirmationDialogsTest {

    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val viewModels = OwnedViewModels()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theMonitorsStopAsksWithCancelAndStopAndKeepsAskingAsTheDeviceIsTurned() {
        val vitals = mutableStateOf(MonitorSnapshot.EMPTY)
        val frameClock = mutableLongStateOf(0L)
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            JabjotjaiTheme {
                MonitorTopBar(
                    sensorId = "A1B2C3D4",
                    sensorName = "Polar H10 A1B2C3D4",
                    vitals = vitals,
                    frameClock = frameClock,
                    playheadNs = 0L,
                    shownWallMs = null,
                    interrupted = false,
                    beepError = null,
                    onStop = {},
                    locked = false,
                    onLock = {},
                    onLockPlaced = {},
                )
            }
        }
        rule.onNodeWithContentDescription(context.getString(R.string.monitor_stop_tip)).performClick()
        assertAsked("Stop recording?", "Stop")
        restoration.emulateSavedInstanceStateRestore()
        assertAsked("Stop recording?", "Stop")
    }

    @Test
    fun restoreDefaultsAsksWithCancelAndRestore() {
        rule.setContent {
            JabjotjaiTheme { DisplaySheet(settings = DisplaySettings(), stepInUse = { null }, rangeInUse = { null }, onChange = {}, onDismiss = {}) }
        }
        rule.onNodeWithText("Restore defaults").performScrollTo().performClick()
        assertAsked("Restore the defaults?", "Restore")
    }

    @Test
    fun theBinsDeletePermanentlyKeepsAskingAsTheDeviceIsTurned() {
        val raw = RecordingStorage.rawDirectory(context)
        val segment = "20261127T091730Z-5a1f"
        val startWallMs = 1795771050000
        val startMonoNs = 81_234_567_890_123
        raw.mkdirs()
        val header = HeaderRecord(
            schema = RAW_SCHEMA,
            segment = segment,
            app = "test",
            sdk = "9.0.0",
            device = Device(make = "samsung", model = "SM-S931B", android = "16", api = 36),
            start = Stamp(wallMs = startWallMs, monoNs = startMonoNs),
            sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
            sensorEpoch = "2000-01-01",
        )
        val end = EndRecord(wallMs = startWallMs + 607_000, monoNs = startMonoNs + 607_000_000_000, reason = "user_stop")
        File(raw, "$segment.jsonl").writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
        val bin = RecordingStorage.bin(context)
        try {
            val viewModel = viewModels.recordings()
            // As a screen does on arrival.
            viewModel.refresh()
            rule.waitUntil(WAIT_MS) { viewModel.list.value.recordings.any { it.id == segment } }
            viewModel.delete(viewModel.list.value.recordings.filter { it.id == segment })
            rule.waitUntil(WAIT_MS) { bin.list().any { it.id == segment } }
            val restoration = StateRestorationTester(rule)
            restoration.setContent { JabjotjaiTheme { BinScreen(viewModel, onBack = {}) } }
            val delete = context.getString(R.string.bin_row_delete, RecordingText.dateAndTime(context, startWallMs))
            rule.waitUntil(WAIT_MS) { rule.onAllNodes(hasContentDescription(delete)).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription(delete).performScrollTo().performClick()
            assertAsked("Delete permanently?", "Delete permanently")
            restoration.emulateSavedInstanceStateRestore()
            assertAsked("Delete permanently?", "Delete permanently")
        } finally {
            File(raw, "$segment.jsonl").delete()
            bin.list().filter { it.id == segment }.forEach(bin::deletePermanently)
        }
    }

    /** The question [title] shows, with Cancel and [verb], and none of the words the dialogs had before. */
    private fun assertAsked(title: String, verb: String) {
        rule.waitForIdle()
        rule.onNodeWithText(title).assertExists()
        rule.onNodeWithText("Cancel").assertExists()
        rule.onNode(hasText(verb) and hasClickAction()).assertExists()
        rule.onNodeWithText("Keep recording").assertDoesNotExist()
        rule.onNodeWithText("Keep my settings").assertDoesNotExist()
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
