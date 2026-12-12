package com.benwrk.jabjotjai.ui.recordings

import android.accessibilityservice.AccessibilityService
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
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
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Move to bin is drawn in the controls' own colours, not red: what it does can be undone, and red is kept for
 * an alarm and for Delete permanently and Empty the bin, which cannot (`docs/rules/ui.md`). It was red in a
 * row's ⋮ menu, on the top bar while selecting and on a recording's page. Each is drawn and its pixels looked at
 * for Material's error colour; a destructive icon drawn beside them shows the look finds it where it is.
 * Recordings already on the device are set aside while it runs.
 */
@RunWith(AndroidJUnit4::class)
class MoveToBinColourTest {

    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val viewModels = OwnedViewModels()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val raw = RecordingStorage.rawDirectory(context)
    private val aside = File(context.filesDir, "raw-aside-for-MoveToBinColourTest")
    private val segment = "20261127T091730Z-5a1e"
    private val startWallMs = 1795771050000
    private var error = Color.Unspecified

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
        val end = EndRecord(wallMs = startWallMs + 607_000, monoNs = startMonoNs + 607_000_000_000, reason = "user_stop")
        File(raw, "$segment.jsonl").writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
    }

    @After
    fun putTheRecordingsBack() {
        assertTrue("the test's recording removed", raw.deleteRecursively())
        if (aside.exists()) assertTrue("the recordings on the device put back", aside.renameTo(raw))
    }

    private fun viewModel() = viewModels.recordings()

    /** How many of the node's pixels are Material's error colour, or within a little of it. */
    private fun SemanticsNodeInteraction.redPixels(): Int {
        val pixels = captureToImage().toPixelMap()
        var red = 0
        for (x in 0 until pixels.width) {
            for (y in 0 until pixels.height) {
                val pixel = pixels[x, y]
                if (abs(pixel.red - error.red) < NEAR && abs(pixel.green - error.green) < NEAR && abs(pixel.blue - error.blue) < NEAR) red++
            }
        }
        return red
    }

    @Test
    fun inARowsMenuAndWhileSelectingMoveToBinIsNotRed() {
        val viewModel = viewModel()
        rule.setContent {
            JabjotjaiTheme {
                error = MaterialTheme.colorScheme.error
                Column {
                    MainScreen(
                        viewModel = viewModel,
                        running = null,
                        failure = null,
                        onStartWith = {},
                        onScan = {},
                        onOpenMonitor = {},
                        onOpenRecording = {},
                        onViewRecording = {},
                        onOpenBin = {},
                        onResume = {},
                        justStarted = null,
                        onStartShown = {},
                        listState = rememberLazyListState(),
                    )
                }
            }
        }
        val menu = hasContentDescription(context.getString(R.string.main_row_more, RecordingText.time(context, startWallMs)))
        rule.waitUntil(WAIT_MS) { rule.onAllNodes(menu).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(menu).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("the menu's Move to bin", 0, rule.onNode(hasText(context.getString(R.string.main_delete)) and hasClickAction()).redPixels())
        // Back to the window in front, the menu, as a person's Back goes; Espresso's goes to the activity's, which has
        // no focus while the menu shows. Back arrives after the call returns, so the menu is waited out.
        assertTrue("Back pressed", InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
        rule.waitUntil(WAIT_MS) { rule.onAllNodes(hasText(context.getString(R.string.main_delete)) and hasClickAction()).fetchSemanticsNodes().isEmpty() }
        rule.onNode(hasText("10m07s") and hasClickAction()).performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals("while selecting", 0, rule.onNodeWithContentDescription(context.getString(R.string.main_selected_move)).redPixels())
    }

    @Test
    fun onARecordingsPageMoveToBinIsNotRedWhereDeletePermanentlyWouldBe() {
        val viewModel = viewModel()
        rule.setContent {
            JabjotjaiTheme {
                error = MaterialTheme.colorScheme.error
                Column {
                    // As the bin draws Delete permanently, in red, to show the look finds red where it is.
                    IconActionButton(R.drawable.ic_delete_permanently, "control", onClick = {}, destructive = true)
                    RecordingScreen(viewModel, segment, running = null, onBack = {}, onOpenMonitor = {}, onView = {})
                }
            }
        }
        val move = hasContentDescription(context.getString(R.string.main_delete))
        rule.waitUntil(WAIT_MS) { rule.onAllNodes(move).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("red found where it is drawn", rule.onNodeWithContentDescription("control").redPixels() > 0)
        assertEquals("the page's Move to bin", 0, rule.onNode(move).redPixels())
    }

    private companion object {
        const val WAIT_MS = 10_000L

        /** How far, in a colour channel from 0 to 1, a pixel may be from the error colour and count as it: antialiasing blends an icon's edges. */
        const val NEAR = 0.08f
    }
}
