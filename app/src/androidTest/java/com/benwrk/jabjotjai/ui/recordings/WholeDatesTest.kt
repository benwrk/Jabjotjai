package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.monitor.densityAt
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import com.benwrk.jabjotjai.ui.theme.spacing
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The date and time that name a recording are never broken inside, nor cut (decision `0132`): on its page,
 * in its title and its facts, and on its row in the bin, in British English, whose day "Sat, 28/11/2026" is
 * as long as most, with the 12-hour clock, whose "10:11 pm" is longer than "22:11". At the widths a narrow
 * phone, the test phone and a Galaxy Z Fold8's cover screen give, and the 229 dp of the narrowest window the
 * page check used, each at the default text size, a larger one and the largest. A day and a time may each go
 * on a line of their own: each is one word, and only a line that ends inside a word broke one.
 *
 * On the test phone at the default text size the page's title was cut to "Sat, 28/11/2026 22…"; at the
 * largest its facts broke inside the year, "28/11/20" over "26"; in a window 229 dp wide its facts read
 * "28/1", "1/20", "26", and the bin's "28/11/2" over "026" (page check screenshots, branch head 5aab4a78).
 */
@RunWith(AndroidJUnit4::class)
class WholeDatesTest {

    @get:Rule
    val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val british = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.UK) })
    private var clockSetting = ""

    private var width by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)

    /** Saturday 28 November 2026 at 22:11 where the device is: a two-digit day and month. */
    private val startWallMs = ZonedDateTime.of(2026, 11, 28, 22, 11, 0, 0, ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val lengthMs = 3_838_000L
    private val segment = "${DateTimeFormatter.ofPattern(
        "yyyyMMdd'T'HHmmss'Z'",
    ).format(java.time.Instant.ofEpochMilli(startWallMs).atOffset(ZoneOffset.UTC))}-d47e"
    private val file = File(RecordingStorage.rawDirectory(context).apply { mkdirs() }, "$segment.jsonl")

    /** The 12-hour clock, put back afterwards as it was. */
    @Before
    fun twelveHourClock() {
        clockSetting = shell("settings get system time_12_24")
        shell("settings put system time_12_24 12")
    }

    @After
    fun asItWas() {
        file.delete()
        // "null" is how an unset setting reads, which only deleting it restores.
        shell(if (clockSetting == "null") "settings delete system time_12_24" else "settings put system time_12_24 $clockSetting")
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
        .use { it.readBytes().decodeToString().trim() }

    /** A finished recording of one segment, written where the app keeps them, with a long sensor address as the real one has. */
    private fun writeRecording(into: File) {
        val header = HeaderRecord(
            schema = RAW_SCHEMA,
            segment = segment,
            app = "test",
            sdk = "9.0.0",
            device = Device(make = "samsung", model = "SM-S931B", android = "16", api = 36),
            start = Stamp(wallMs = startWallMs, monoNs = 81_234_567_890_123),
            sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
            sensorEpoch = "2000-01-01",
        )
        val end = EndRecord(wallMs = startWallMs + lengthMs, monoNs = 81_234_567_890_123 + lengthMs * 1_000_000, reason = "user_stop")
        into.writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
    }

    private val sizes = listOf(229.dp, 360.dp, 411.dp, 466.dp).flatMap { across -> listOf(1f, 1.3f, 2f).map { across to it } }

    /**
     * Every text on the page is shown whole and broken only between words: the title, whose day and time take
     * two lines at most, as Material asks of a medium top app bar's headline, and the facts, whose started and
     * last moments are a day and a time too, and whose sensor address is one word.
     */
    @Test
    fun onItsPageTheDayAndTimeAreWholeInTheTitleAndTheFacts() {
        writeRecording(file)
        val viewModel = RecordingsViewModel(context.applicationContext as Application)
        rule.setContent {
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalContext provides british, LocalDensity provides density) {
                JabjotjaiTheme {
                    Box(Modifier.requiredWidth(width)) {
                        RecordingScreen(viewModel, recordingId = segment, running = null, onBack = {}, onOpenMonitor = {}, onView = {})
                    }
                }
            }
        }
        val named = RecordingText.weekdayDateAndTime(british, startWallMs)
        rule.waitUntil(READ_MS) { rule.onAllNodes(hasText(named)).fetchSemanticsNodes().isNotEmpty() }
        val title = RecordingText.weekdayDate(british, startWallMs)
        for ((across, scale) in sizes) {
            width = across
            fontScale = scale
            val case = "$across at a text size of $scale"
            rule.assertBrokenOnlyBetweenWords(case) { true }
            rule.assertBrokenOnlyBetweenWords(case, mostLines = 2) { it.startsWith(title) }
        }
    }

    /**
     * On its row in the bin, in the list's margins, beside the bin's two buttons or, where the row is too narrow
     * for them, above them, the date and the time it started and its length are each whole, and both buttons are
     * on the row.
     */
    @Test
    fun onItsRowInTheBinTheDateTimeAndLengthAreWhole() {
        val directory = File(context.cacheDir, "whole-dates-test").apply {
            deleteRecursively()
            mkdirs()
        }
        writeRecording(File(directory, "$segment.jsonl"))
        val recording: Recording = RecordingIndex.read(directory).recordings.single()
        rule.setContent {
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalContext provides british, LocalDensity provides density) {
                JabjotjaiTheme {
                    // The window's width, less the list's margins, which Main and the bin keep on either side.
                    Box(Modifier.requiredWidth(width).padding(horizontal = MaterialTheme.spacing.large).testTag(ROW)) {
                        RecordingRow(
                            recording,
                            RecordingDropouts.Counted(Dropouts.NONE),
                            onOpen = null,
                            withDate = true,
                            trailing = {
                                IconActionButton(R.drawable.ic_restore, RESTORE, onClick = {})
                                IconActionButton(R.drawable.ic_delete_permanently, DELETE, onClick = {}, destructive = true)
                            },
                        )
                    }
                }
            }
        }
        val started = RecordingText.dateAndTime(british, startWallMs)
        val length = Durations.short(british.resources, lengthMs)
        for ((across, scale) in sizes) {
            width = across
            fontScale = scale
            val case = "$across at a text size of $scale"
            rule.assertBrokenOnlyBetweenWords(case) { it == started || it == length }
            val row = rule.onNodeWithTag(ROW).fetchSemanticsNode().boundsInRoot
            for (button in listOf(RESTORE, DELETE)) {
                val at = rule.onAllNodesWithContentDescription(button).fetchSemanticsNodes().single().boundsInRoot
                assertTrue("$case: $button at $at is off the row at $row", at.left >= row.left - 1 && at.right <= row.right + 1 && !at.isEmpty)
            }
        }
    }

    private companion object {
        const val READ_MS = 10_000L
        const val ROW = "row"
        const val RESTORE = "Restore the recording"
        const val DELETE = "Delete the recording permanently"
    }
}
