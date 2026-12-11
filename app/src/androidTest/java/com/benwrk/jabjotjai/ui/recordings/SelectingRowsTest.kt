package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import com.benwrk.jabjotjai.recordings.DeletedRecording
import com.benwrk.jabjotjai.recordings.Dropouts
import com.benwrk.jabjotjai.recordings.Recording
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.RecordingList
import com.benwrk.jabjotjai.ui.Durations
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * While selecting, a recording's whole panel is the checkbox that chooses it (`docs/rules/ui.md`), and
 * a screen reader hears it as one: the checkbox, whether it is chosen, and the recording it names. The
 * row inside used to keep a tap of its own, which kept its words to itself, so the checkbox was heard
 * unnamed and the row without whether it was chosen.
 */
@RunWith(AndroidJUnit4::class)
class SelectingRowsTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val startWallMs = 1795766523219
    private val lengthMs = 600_000L
    private var toggled = 0

    /** A recording of one segment, read back from the file it is written to, as Main reads one. */
    private fun recording(): Recording {
        val directory = File(context.cacheDir, "selecting-rows-test").apply {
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

    /** The recording's length, "10m", which names it among the panel's words. */
    private val length get() = Durations.short(context.resources, lengthMs)

    private fun assertOneCheckboxNamedByTheRecording(alsoSays: String? = null) {
        val checkbox = isToggleable() and hasText(length) and (alsoSays?.let { hasText(it, substring = true) } ?: isToggleable())
        rule.onNode(checkbox).assertIsOn().performClick()
        assertEquals(1, toggled)
        // Nothing else that takes a tap names the recording.
        rule.onAllNodes(hasClickAction() and hasText(length)).assertCountEquals(1)
    }

    @Test
    fun onMainTheChosenRecordingIsHeardAsOneCheckboxThatNamesIt() {
        val recording = recording()
        rule.setContent {
            MainEntry(
                recording,
                RecordingDropouts.Counted(Dropouts.NONE),
                nothingRecorded = false,
                selecting = true,
                selected = true,
                onToggle = { toggled++ },
                onOpen = {},
                onDetails = {},
                onMoveToBin = {},
            )
        }
        assertOneCheckboxNamedByTheRecording()
    }

    @Test
    fun inTheBinTheChosenRecordingIsHeardAsOneCheckboxThatNamesIt() {
        val recording = recording()
        val binned =
            DeletedRecording(File(context.cacheDir, recording.id), deletedWallMs = startWallMs + lengthMs, RecordingList(listOf(recording), emptyList()))
        rule.setContent {
            BinEntry(
                binned,
                segmentCounts = emptyMap(),
                nothingRecorded = false,
                keptUntilWallMs = startWallMs + lengthMs + 30 * 86_400_000L,
                selecting = true,
                selected = true,
                onToggle = { toggled++ },
                onRestore = {},
                onDelete = {},
            )
        }
        val binnedWords = context.getString(R.string.bin_entry, "", "").substringBefore(' ')
        assertOneCheckboxNamedByTheRecording(alsoSays = binnedWords)
    }
}
