package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RecordingStorage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A recording's page brought back after the operating system ended the app opens with a new view
 * model, whose list has not been read: it reads it, and never says that a recording still on the
 * device is no longer there.
 */
@RunWith(AndroidJUnit4::class)
class RecordingScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val segment = "20261127T091530Z-7e57"
    private val startWallMs = 1795766523219
    private val file = File(RecordingStorage.rawDirectory(context).apply { mkdirs() }, "$segment.jsonl")

    @After
    fun removeTheRecording() {
        file.delete()
    }

    @Test
    fun broughtBackBeforeTheListIsReadItShowsTheRecordingAndNeverThatItIsGone() {
        val header = HeaderRecord(
            schema = RAW_SCHEMA,
            segment = segment,
            app = "test",
            sdk = "9.0.0",
            device = Device(make = "samsung", model = "SM-S931B", android = "16", api = 36),
            start = Stamp(wallMs = startWallMs, monoNs = 81_234_567_890_123),
            sensor = Sensor(id = "A0B1C2D3", name = "Polar H10 A0B1C2D3", address = "00:11:22:33:44:55"),
            sensorEpoch = "2000-01-01",
        )
        val end = EndRecord(wallMs = startWallMs + 600_000, monoNs = 81_234_567_890_123 + 600_000_000_000, reason = "user_stop")
        file.writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
        // A new view model, as after the app's process was ended: nothing read yet.
        val viewModel = RecordingsViewModel(context.applicationContext as Application)
        rule.setContent {
            RecordingScreen(viewModel, recordingId = segment, running = null, onBack = {}, onOpenMonitor = {}, onView = {})
        }
        val gone = context.getString(R.string.recording_gone)
        rule.onNodeWithText(gone).assertDoesNotExist()

        val started = RecordingText.weekdayDateAndTime(context, startWallMs)
        rule.waitUntil(READ_MS) { rule.onAllNodes(hasText(started)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(gone).assertDoesNotExist()
    }

    private companion object {
        const val READ_MS = 10_000L
    }
}
