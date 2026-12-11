package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.SegmentNames
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.ui.pages.LocalPageShown
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A notice that has shown is not shown again once its page is left: it would come back the next time the
 * page appears, after whatever was done meanwhile, with an Undo that could name a recording already restored.
 * Only one whose activity is being recreated waits to be shown again (see `NothingRecordedNoticeTest`).
 */
@RunWith(AndroidJUnit4::class)
class NoticesTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = ViewModelStore()
    private val segment = SegmentNames.newId(System.currentTimeMillis())

    @After
    fun forgetTheRecording() {
        store.clear()
        val bin = RecordingStorage.bin(context)
        bin.list().filter { it.id == segment }.forEach(bin::deletePermanently)
        SegmentNames.rawFile(RecordingStorage.rawDirectory(context), segment).delete()
    }

    @Test
    fun aNoticeShownWhenItsPageIsLeftIsNotShownAgain() {
        val viewModel = ViewModelProvider.create(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(context.applicationContext as Application),
        )[RecordingsViewModel::class]
        var pageShown by mutableStateOf(true)
        val snackbar = SnackbarHostState()
        rule.setContent {
            JabjotjaiTheme {
                Box {
                    CompositionLocalProvider(LocalPageShown provides pageShown) { ShowNotices(viewModel, snackbar) }
                    SnackbarHost(snackbar)
                }
            }
        }
        viewModel.refresh()
        val recording = await("the recording to be listed") { viewModel.list.value.recordings.firstOrNull { it.id == segment } }
        viewModel.delete(listOf(recording))
        val moved = context.resources.getQuantityString(R.plurals.notice_deleted, 1, 1)
        rule.waitUntil(WAIT_MS) { rule.onAllNodes(hasText(moved)).fetchSemanticsNodes().isNotEmpty() }
        pageShown = false
        rule.waitForIdle()
        assertEquals("kept to be shown again", null, viewModel.notice.value)
    }

    /** A recording of nothing but its header and end, to move to the bin. */
    @Before
    fun writeARecording() {
        val file = SegmentNames.rawFile(RecordingStorage.rawDirectory(context).apply { mkdirs() }, segment)
        val start = Stamp(wallMs = System.currentTimeMillis(), monoNs = SystemClock.elapsedRealtimeNanos())
        val header = HeaderRecord(
            schema = RAW_SCHEMA,
            segment = segment,
            app = "test",
            sdk = "test",
            device = Device(make = "test", model = "test", android = "17", api = 37),
            start = start,
            sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
            sensorEpoch = "2000-01-01",
        )
        file.writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(EndRecord(start.wallMs + 1, start.monoNs + 1, "user_stop")) + "\n")
    }

    private fun <T : Any> await(what: String, check: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        while (true) {
            check()?.let { return it }
            if (SystemClock.elapsedRealtime() > deadline) fail("waited $WAIT_MS ms for $what")
            Thread.sleep(POLL_MS)
        }
    }

    private companion object {
        const val WAIT_MS = 10_000L
        const val POLL_MS = 100L
    }
}
