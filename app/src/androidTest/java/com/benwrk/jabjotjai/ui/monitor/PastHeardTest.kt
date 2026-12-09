package com.benwrk.jabjotjai.ui.monitor

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.monitor.BeatBeep
import com.benwrk.jabjotjai.monitor.EarlierTrends
import com.benwrk.jabjotjai.monitor.MonitorViewModel
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.ui.pages.LocalPageShown
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Only the page the app is on is heard (decision `0096`). A page that a back gesture previews, or one
 * giving way to another, is composed and on screen, but `PageHost` provides it `LocalPageShown` false,
 * and the past it shows is not given to the beat beep. Which past the beep follows is `BeatBeepTest`'s;
 * this checks that the viewer's screen passes on which page it is, which no JVM test can see. Without
 * that, its view model takes no page to be shown and no past is ever heard.
 *
 * It runs in real time, in an activity of its own, with every frame the monitor's clock asks for
 * (`rememberFrameClock`) drawn as the app draws it; on an emulator, as CI's emulator job runs it.
 */
@RunWith(AndroidJUnit4::class)
class PastHeardTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "past-heard-test")

    @After
    fun deleteTheRecording() {
        directory.deleteRecursively()
    }

    @Test
    fun aViewedPastIsHeardOnlyWhileItsPageIsTheOneTheAppIsOn() {
        val recording = recording()
        var pageShown by mutableStateOf(false)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            lateinit var viewer: MonitorViewModel
            scenario.onActivity { activity ->
                viewer = ViewModelProvider(activity, MonitorViewModel.VIEWER_FACTORY)[VIEWER_KEY, MonitorViewModel::class.java]
                activity.setContent {
                    JabjotjaiTheme {
                        CompositionLocalProvider(LocalPageShown provides pageShown) {
                            ViewerScreen(viewer, recording, onBack = {}, onOpenLicences = {})
                        }
                    }
                }
            }
            fun heard() = viewer in BeatBeep.shownPasts.value.keys

            // First composed only previewed, as a page under the one a back gesture draws away is. The
            // recording read and playing, so that only the page keeps its past from being heard.
            await("the recording read and playing") {
                viewer.viewing.value?.read is EarlierTrends.Read && (viewer.playback.value as? Playback.Past)?.paused == false
            }
            SystemClock.sleep(SETTLE_MS)
            assertFalse("heard while its page is only previewed", heard())

            // Heard once its page is the one the app is on, as when the gesture is let go: which also
            // shows that the screen was on screen and its past played all along.
            scenario.onActivity { pageShown = true }
            await("heard once its page is the one the app is on") { heard() }

            // Not heard again once it gives way to another page, though it is still composed.
            scenario.onActivity { pageShown = false }
            await("not heard once its page gives way") { !heard() }
        }
    }

    /** A finished recording of one segment, a minute long, read back from its file as Main lists it. */
    private fun recording(): Recording {
        directory.deleteRecursively()
        directory.mkdirs()
        val segment = "20261128T165000Z-0a1b"
        val startWallMs = 1_796_057_400_000
        val header = HeaderRecord(
            schema = RAW_SCHEMA,
            segment = segment,
            app = "test",
            sdk = "9.0.0",
            device = Device(make = "test", model = "test", android = "17", api = 37),
            start = Stamp(wallMs = startWallMs, monoNs = 1_000_000_000),
            sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
            sensorEpoch = "2000-01-01",
        )
        val end = EndRecord(wallMs = startWallMs + 60_000, monoNs = 61_000_000_000, reason = "user_stop")
        File(directory, "$segment.jsonl").writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
        return RecordingIndex.read(directory).recordings.single()
    }

    private fun await(what: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (!condition()) {
            if (SystemClock.uptimeMillis() > until) throw AssertionError("not $what within $TIMEOUT_MS ms")
            SystemClock.sleep(POLL_MS)
        }
    }

    private companion object {
        const val VIEWER_KEY = "past-heard-test"
        const val TIMEOUT_MS = 10_000L
        const val POLL_MS = 50L

        /** Time for what the page says to reach the beep, which in a working build takes a frame or two. */
        const val SETTLE_MS = 1_000L
    }
}
