package com.benwrk.jabjotjai.ui.recordings

import android.os.SystemClock
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * What Main says as a recording starts. A recording resumed is said to be "Recording resumed", where it was
 * "Recording started" as a new one is. Recordings already on the device are set aside while it runs.
 */
@RunWith(AndroidJUnit4::class)
class MainSaysStartsAndStopsTest {

    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val viewModels = OwnedViewModels()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val raw = RecordingStorage.rawDirectory(context)
    private val aside = File(context.filesDir, "raw-aside-for-MainSaysStartsAndStopsTest")
    private val segment = "20261127T091730Z-5a1e"
    private val file = File(raw, "$segment.jsonl")
    private val startWallMs = 1795771050000

    /** An odd length, 10m07s, that no other text on Main has. */
    private val lengthMs = 607_000L

    private var running by mutableStateOf<CaptureState.Running?>(null)
    private var justStarted by mutableStateOf<JustStarted?>(null)

    @Before
    fun writeOneRecording() {
        if (raw.exists()) assertTrue("the recordings on the device set aside", raw.renameTo(aside))
        raw.mkdirs()
        val startMonoNs = 81_234_567_890_123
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
        val end = EndRecord(wallMs = startWallMs + lengthMs, monoNs = startMonoNs + lengthMs * 1_000_000, reason = "user_stop")
        file.writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
    }

    @After
    fun putTheRecordingsBack() {
        assertTrue("the test's recording removed", raw.deleteRecursively())
        if (aside.exists()) assertTrue("the recordings on the device put back", aside.renameTo(raw))
    }

    private fun show() {
        val viewModel = viewModels.recordings()
        rule.setContent {
            JabjotjaiTheme {
                MainScreen(
                    viewModel = viewModel,
                    running = running,
                    failure = null,
                    onStartWith = {},
                    onScan = {},
                    onOpenMonitor = {},
                    onOpenRecording = {},
                    onViewRecording = {},
                    onOpenBin = {},
                    onResume = {},
                    justStarted = justStarted,
                    onStartShown = { justStarted = null },
                    listState = rememberLazyListState(),
                )
            }
        }
    }

    /**
     * [text] shown while a recording runs, whose card on Main flashes its live mark, so the screen is never idle,
     * which the test rule waits for: the test's clock, set not to move by itself before Main is shown, is moved on
     * by hand instead.
     */
    private fun awaitShownWhileRunning(text: String) {
        val deadline = SystemClock.elapsedRealtime() + SAID_WITHIN_MS
        while (rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty()) {
            if (SystemClock.elapsedRealtime() > deadline) fail("\"$text\" not shown within $SAID_WITHIN_MS ms")
            rule.mainClock.advanceTimeBy(FRAME_MS)
            Thread.sleep(FRAME_MS)
        }
    }

    @Test
    fun aRecordingResumedIsSaidToBeResumed() {
        running = CaptureState.Running(File(raw, "20261212T010000Z-1a2b.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4")
        justStarted = JustStarted.RESUMED
        rule.mainClock.autoAdvance = false
        show()
        awaitShownWhileRunning("Recording resumed")
        rule.onNodeWithText("Recording started").assertDoesNotExist()
    }

    @Test
    fun aNewRecordingIsStillSaidToBeStarted() {
        running = CaptureState.Running(File(raw, "20261212T010000Z-1a2b.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4")
        justStarted = JustStarted.NEW
        rule.mainClock.autoAdvance = false
        show()
        awaitShownWhileRunning("Recording started")
    }

    private companion object {
        const val SAID_WITHIN_MS = 10_000L
        const val FRAME_MS = 50L
    }
}
