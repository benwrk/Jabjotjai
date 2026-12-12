package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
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
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * In the bin, when a recording was moved there stands in line with what its row says, while selecting as well:
 * selecting puts a checkbox before the row, and "Binned …" stayed at the panel's edge, under the checkbox, while
 * the rest of the row moved in beside it.
 */
@RunWith(AndroidJUnit4::class)
class BinRowIndentTest {

    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val viewModels = OwnedViewModels()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val raw = RecordingStorage.rawDirectory(context)
    private val bin = RecordingStorage.bin(context)
    private val binDirectory = File(context.filesDir, "bin")
    private val aside = File(context.filesDir, "bin-aside-for-BinRowIndentTest")
    private val segment = "20261127T091730Z-5a20"
    private val startWallMs = 1795771050000

    @Before
    fun binOneRecording() {
        // This test's recording alone in the bin: one a test before it left there has a "Binned" line of its own.
        if (binDirectory.exists()) assertTrue("the bin set aside", binDirectory.renameTo(aside))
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
    fun deleteIt() {
        File(raw, "$segment.jsonl").delete()
        assertTrue("the test's bin removed", binDirectory.deleteRecursively())
        if (aside.exists()) assertTrue("the bin put back", aside.renameTo(binDirectory))
    }

    @Test
    fun whenItWasBinnedStandsInLineWithTheRowWhileSelectingToo() {
        val viewModel = viewModels.recordings()
        // As a screen does on arrival.
        viewModel.refresh()
        rule.waitUntil(WAIT_MS) { viewModel.list.value.recordings.any { it.id == segment } }
        viewModel.delete(viewModel.list.value.recordings.filter { it.id == segment })
        rule.waitUntil(WAIT_MS) { bin.list().any { it.id == segment } }
        rule.setContent { JabjotjaiTheme { BinScreen(viewModel, onBack = {}) } }
        val started = RecordingText.dateAndTime(context, startWallMs)
        val restore = hasContentDescription(context.getString(R.string.bin_row_restore, started))
        rule.waitUntil(WAIT_MS) { rule.onAllNodes(restore).fetchSemanticsNodes().isNotEmpty() }

        fun startOf(text: String): Dp = rule.onNode(hasText(text, substring = true), useUnmergedTree = true).getBoundsInRoot().left
        val binned = context.getString(R.string.bin_entry, "", "").substringBefore(' ')
        assertEquals("in line, not selecting", startOf(started).value, startOf(binned).value, NEAR)

        rule.onNode(hasText("10m07s", substring = true)).performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals("in line, selecting", startOf(started).value, startOf(binned).value, NEAR)
    }

    private companion object {
        const val WAIT_MS = 10_000L
        const val NEAR = 0.5f
    }
}
