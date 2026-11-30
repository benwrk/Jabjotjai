package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingIndex
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A recording's row on Main, with its details, View and Delete as buttons (`docs/spec.md` 0.9
 * item 5), for a recording read from a raw file written here. Run on a device or an emulator; CI
 * runs only the unit tests.
 */
@RunWith(AndroidJUnit4::class)
class RecordingRowTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val startWallMs = 1795766523219

    private var opened = 0
    private var viewed = 0
    private var deleted = 0
    private var explained = 0

    /** A recording of one segment, read back from the file it is written to, as Main reads one. */
    private fun recording(): Recording {
        val directory = File(context.cacheDir, "recording-row-test").apply {
            deleteRecursively()
            mkdirs()
        }
        val header = HeaderRecord(
            schema = RAW_SCHEMA,
            segment = "20261127T091530Z-3f9a",
            app = "test",
            sdk = "9.0.0",
            device = Device(make = "samsung", model = "SM-S931B", android = "16", api = 36),
            start = Stamp(wallMs = startWallMs, monoNs = 81_234_567_890_123),
            sensor = Sensor(id = "A0B1C2D3", name = "Polar H10 A0B1C2D3", address = "00:11:22:33:44:55"),
            sensorEpoch = "2000-01-01",
        )
        val end = EndRecord(wallMs = startWallMs + 600_000, monoNs = 81_834_567_890_123, reason = "user_stop")
        File(directory, "${header.segment}.jsonl").writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
        return RecordingIndex.read(directory).recordings.single()
    }

    private fun show(nothingRecorded: Boolean) {
        val recording = recording()
        rule.setContent {
            RecordingRow(
                recording,
                onOpen = { opened++ },
                onDelete = { deleted++ },
                onView = { viewed++ },
                nothingRecorded = nothingRecorded,
                onNothingToView = { explained++ },
            )
        }
    }

    private fun button(name: Int) = rule.onNodeWithContentDescription(context.getString(name, RecordingText.time(context, startWallMs)))

    @Test
    fun eachButtonOnTheRowDoesItsOwnThing() {
        show(nothingRecorded = false)
        button(R.string.main_row_details).performClick()
        button(R.string.main_row_view).performClick()
        button(R.string.main_row_delete).performClick()
        assertEquals(listOf(1, 1, 1, 0), listOf(opened, viewed, deleted, explained))
        rule.onNodeWithText(context.getString(R.string.main_nothing_recorded), substring = true).assertDoesNotExist()
    }

    @Test
    fun aRecordingThatHoldsNothingIsMarkedAndItsViewExplainsItselfInstead() {
        show(nothingRecorded = true)
        rule.onNodeWithText(context.getString(R.string.main_nothing_recorded), substring = true).assertExists()
        button(R.string.main_row_view)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, context.getString(R.string.view_unavailable)))
            .performClick()
        assertEquals(0, viewed)
        assertEquals(1, explained)
        // Its details and Delete still work.
        button(R.string.main_row_details).performClick()
        button(R.string.main_row_delete).performClick()
        assertEquals(listOf(1, 1), listOf(opened, deleted))
    }
}
