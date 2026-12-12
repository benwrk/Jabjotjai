package com.benwrk.jabjotjai.ui.recordings

import android.os.SystemClock
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * What Main says as a recording starts and stops. A recording resumed is said to be "Recording resumed", where
 * it was "Recording started" as a new one is; and the recording the user stopped with Stop, once its row is
 * listed, is said to be "Recording stopped" with how long it is, and Open, which opens it as a tap on its row
 * does, where a stop used to say nothing. Recordings already on the device are set aside while it runs.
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
    private var justStopped by mutableStateOf<String?>(null)
    private var stopShown = 0
    private val viewed = mutableListOf<String>()
    private val pagesOpened = mutableListOf<String>()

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
                    onOpenRecording = { pagesOpened += it },
                    onViewRecording = { viewed += it },
                    onOpenBin = {},
                    onResume = {},
                    justStarted = justStarted,
                    onStartShown = { justStarted = null },
                    listState = rememberLazyListState(),
                    justStopped = justStopped,
                    onStopShown = {
                        stopShown++
                        justStopped = null
                    },
                )
            }
        }
    }

    private fun awaitShown(text: String) {
        rule.waitUntil(SAID_WITHIN_MS) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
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
    fun theRecordingStoppedIsSaidWithItsLengthAndOpenOpensIt() {
        justStopped = file.path
        show()
        awaitShown("Recording stopped · 10m07s")
        // A screen reader hears the length in words, not "m" for metres.
        rule.onNode(hasContentDescription("Recording stopped, 10 minutes 7 seconds")).assertExists()
        assertEquals("said once", 1, stopShown)
        rule.onNodeWithText("Open").performClick()
        rule.waitForIdle()
        // Its page, as a tap on its row opens it: nothing was recorded in it, and it holds nothing to watch.
        assertEquals(listOf(segment), pagesOpened)
        assertEquals(emptyList<String>(), viewed)
    }

    /** Read without it, as when nothing was recorded and it went to the bin: nothing is said, and the mark goes. */
    @Test
    fun aStoppedRecordingNotListedIsNotSaid() {
        justStopped = File(raw, "20261127T114330Z-5b2e.jsonl").path
        show()
        rule.waitUntil(SAID_WITHIN_MS) { stopShown > 0 }
        assertNull(justStopped)
        rule.onNodeWithText("Recording stopped", substring = true).assertDoesNotExist()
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
