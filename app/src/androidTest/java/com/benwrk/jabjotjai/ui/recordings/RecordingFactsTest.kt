package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import com.benwrk.jabjotjai.ui.monitor.densityAt
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** A recording's facts on its page, as wide as the page gives them on a phone and on a foldable's cover screen. */
@RunWith(AndroidJUnit4::class)
class RecordingFactsTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var window by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)

    /** A recording of one segment, read back from the file it is written to, as the page reads one. */
    private fun recording(): Recording {
        val directory = File(context.cacheDir, "recording-facts-test").apply {
            deleteRecursively()
            mkdirs()
        }
        val startWallMs = 1795766523219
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
        val end = EndRecord(wallMs = startWallMs + 600_000, monoNs = 81_234_567_890_123 + 600_000_000_000, reason = "user_stop")
        File(directory, "${header.segment}.jsonl").writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
        return RecordingIndex.read(directory).recordings.single()
    }

    /**
     * In a window 229 dp wide the column beside the labels held five or six letters, and "Never", "Stopped",
     * and a length, "1h03m58s", broke inside, as "Neve" over "r" (an emulator, `wm size`). A word, a length
     * and a size never break (`docs/rules/ui.md`), nor does a date or a time, each one word (decision `0132`):
     * a fact goes under its label where any word of it would not fit whole beside it.
     */
    @Test
    fun inAWindowAsNarrowAsHalfAPhoneEveryFactIsWhole() {
        val recording = recording()
        window = 229.dp
        rule.setContent {
            JabjotjaiTheme {
                Box(Modifier.requiredWidth(window - 32.dp)) {
                    Facts(recording, isRunning = false, RecordingDropouts.Counted(Dropouts.NONE))
                }
            }
        }
        rule.assertUnbroken(
            "229 dp",
            RecordingText.weekdayDate(context, recording.startWallMs).replace('\u00A0', ' '),
            RecordingText.time(context, recording.startWallMs).replace('\u00A0', ' '),
            RecordingText.time(context, recording.lastWallMs).replace('\u00A0', ' '),
            Durations.short(context.resources, recording.durationMs),
            context.getString(R.string.recording_not_interrupted),
            context.getString(R.string.ending_stopped),
            RecordingText.size(context, recording.bytes).replace('\u00A0', ' '),
        )
    }

    /**
     * The sensor's address and id are identifiers, which never break (`docs/rules/ui.md`). At a text size of
     * 2.0 the address broke into "00:11:22", ":33:44:5" and "5" in the column beside the labels, on the test
     * phone's 411 dp and on a foldable's 466 dp cover screen (an emulator, `wm size` and `wm density`).
     */
    @Test
    fun theSensorsAddressAndIdAreWholeOnALineAtEveryTextSize() {
        val recording = recording()
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                JabjotjaiTheme {
                    // The page's margins of 16 dp each side.
                    Box(Modifier.requiredWidth(window - 32.dp)) {
                        Facts(recording, isRunning = false, RecordingDropouts.Counted(Dropouts.NONE))
                    }
                }
            }
        }
        // In a window 229 dp wide at a text size above the default the address is wider than the panel
        // itself, and is drawn smaller to fit whole (`UnbrokenText`, decision 0132).
        val cases = listOf(229.dp, 411.dp, 466.dp).flatMap { across -> listOf(1f, 1.3f, 2f).map { across to it } }
        for ((across, scale) in cases) {
            window = across
            fontScale = scale
            rule.assertUnbroken("$across at a text size of $scale", "00:11:22:33:44:55", "A0B1C2D3")
        }
    }

    /**
     * The facts take one layout together (decisions 0132 and 0135): every value beside its label where every
     * word of every value fits whole there, as on the test phone's 411 dp at the default text size, and every
     * value under its label where any one does not, as at 2.0 there, where the dates do not. Placed fact by
     * fact, at 2.0 the dates and the sensor went under their labels while the length, the interruptions and
     * the dropouts, over four lines, stayed beside theirs (an emulator, `wm size` and the text size).
     */
    @Test
    fun whereOneValueGoesUnderItsLabelEveryValueDoes() {
        val recording = recording()
        val dropouts = RecordingDropouts.Counted(Dropouts(count = 1, lostNs = 3_559_000_000_000))
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                JabjotjaiTheme {
                    // The page's margins of 16 dp each side.
                    Box(Modifier.requiredWidth(window - 32.dp)) {
                        Facts(recording, isRunning = false, dropouts)
                    }
                }
            }
        }
        val labels = listOf(
            R.string.recording_started,
            R.string.recording_last,
            R.string.recording_length,
            R.string.recording_sensor,
            R.string.recording_interruptions,
            R.string.recording_dropouts,
            R.string.recording_ended,
            R.string.recording_size,
        ).map { context.getString(it) }
        window = 411.dp
        for ((scale, under) in listOf(1f to false, 2f to true)) {
            fontScale = scale
            rule.waitForIdle()
            // Each label and then its value, in the order they are composed.
            val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            val case = "at a text size of $scale"
            assertEquals("$case: ${texts.map { it.config[SemanticsProperties.Text] }}", labels.size * 2, texts.size)
            for ((index, label) in labels.withIndex()) {
                val labelNode = texts[2 * index]
                assertEquals(case, label, labelNode.config[SemanticsProperties.Text].joinToString())
                val at = labelNode.boundsInRoot
                val value = texts[2 * index + 1].boundsInRoot
                if (under) {
                    assertTrue("$case: $label's value at $value does not start below its label at $at", value.top >= at.bottom - 1)
                } else {
                    assertTrue("$case: $label's value at $value is not beside its label at $at", value.left >= at.right && abs(value.top - at.top) <= 1)
                }
            }
        }
    }
}
