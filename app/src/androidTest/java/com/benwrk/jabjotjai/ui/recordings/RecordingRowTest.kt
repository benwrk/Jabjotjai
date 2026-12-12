package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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
import com.benwrk.jabjotjai.recordings.Dropouts
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.assertUnbroken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A recording's row, as Main and the bin draw it (`docs/spec.md` `main-row-tap` and `selecting`): a tap does
 * what the row is for and holding it starts selecting, and a recording that holds nothing says so,
 * for a recording read from a raw file written here. Main's ⋮ menu and the bin's buttons are their
 * own, passed in beside the row.
 */
@RunWith(AndroidJUnit4::class)
class RecordingRowTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val startWallMs = 1795766523219
    private val lengthMs = 600_000L

    private var opened = 0
    private var held = 0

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
        val end = EndRecord(wallMs = startWallMs + lengthMs, monoNs = 81_234_567_890_123 + lengthMs * 1_000_000, reason = "user_stop")
        File(directory, "${header.segment}.jsonl").writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
        return RecordingIndex.read(directory).recordings.single()
    }

    private fun show(nothingRecorded: Boolean) {
        val recording = recording()
        rule.setContent {
            RecordingRow(
                recording,
                RecordingDropouts.Counted(Dropouts.NONE),
                onOpen = { opened++ },
                nothingRecorded = nothingRecorded,
                onLongClick = { held++ },
            )
        }
    }

    /** The row, found by its length, "10m". */
    private fun row() = rule.onNodeWithText(Durations.short(context.resources, lengthMs))

    @Test
    fun aTapDoesWhatTheRowIsForAndHoldingItStartsSelecting() {
        show(nothingRecorded = false)
        row().performClick()
        assertEquals(listOf(1, 0), listOf(opened, held))
        row().performTouchInput { longClick() }
        assertEquals(listOf(1, 1), listOf(opened, held))
        rule.onNodeWithText(context.getString(R.string.main_nothing_recorded), substring = true).assertDoesNotExist()
    }

    /**
     * Its size is a number with its unit, which never breaks (`docs/rules/ui.md`): in a window 229 dp wide
     * Main's rows broke "249 kB" into "249" and, under it, "kB" (an emulator, `wm size`). Tried at every
     * width a row can have in a phone's window, so whichever width puts a line's end inside the size is met.
     */
    @Test
    fun itsSizeIsNeverBrokenBetweenItsNumberAndItsUnit() {
        val recording = recording()
        var width by mutableStateOf(300.dp)
        rule.setContent {
            Box(Modifier.requiredWidth(width)) {
                MainEntry(
                    recording,
                    RecordingDropouts.Counted(Dropouts.NONE),
                    nothingRecorded = false,
                    selecting = false,
                    selected = false,
                    onToggle = {},
                    onOpen = {},
                    onDetails = {},
                    onMoveToBin = {},
                )
            }
        }
        val size = RecordingText.size(context, recording.bytes).replace('\u00A0', ' ')
        assertTrue("the size, \"$size\", is not a number and a unit", size.contains(' '))
        for (across in 150..300 step 2) {
            width = across.dp
            rule.assertUnbroken("$across dp", size)
        }
    }

    @Test
    fun aRecordingThatHoldsNothingIsMarkedAndStillOpens() {
        show(nothingRecorded = true)
        rule.onNodeWithText(context.getString(R.string.main_nothing_recorded), substring = true).assertExists()
        row().performClick()
        assertEquals(1, opened)
    }
}
