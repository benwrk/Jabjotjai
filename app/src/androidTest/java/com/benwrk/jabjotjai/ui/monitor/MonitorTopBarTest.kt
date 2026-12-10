package com.benwrk.jabjotjai.ui.monitor

import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.HeartRate
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.raw.RawEvents
import com.benwrk.jabjotjai.ui.assertUnbroken
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import java.util.TimeZone

/**
 * The monitor's top bar as it squeezed the lock on an emulator: a US English date and time, which
 * is longer than most, the default text size, and Stop and a warning beside the lock.
 */
@RunWith(AndroidJUnit4::class)
class MonitorTopBarTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private var deviceClockSetting = ""

    /**
     * The 12-hour clock, which the bar reads from the device's own setting whatever the language:
     * the README screenshots set the emulator to 24 hours, and on 2026-11-30 that setting outlasted
     * them into this test. Put back afterwards as it was.
     */
    @Before
    fun twelveHourClock() {
        deviceClockSetting = shell("settings get system time_12_24")
        shell("settings put system time_12_24 12")
    }

    @After
    fun deviceClockAsItWas() {
        // "null" is how an unset setting reads, which only deleting it restores.
        shell(if (deviceClockSetting == "null") "settings delete system time_12_24" else "settings put system time_12_24 $deviceClockSetting")
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes().decodeToString().trim() }

    private var width by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)
    private var shownWallMs by mutableStateOf<Long?>(null)
    private var interrupted by mutableStateOf(false)

    /** The moment the bar shows, at a playhead of 0. */
    private val vitals = mutableStateOf(MonitorSnapshot.EMPTY)

    /** The bar at [across], whatever the screen's own width, so a test can ask for a wider one. */
    private fun show(across: Dp) {
        width = across
        val usEnglish = Configuration(context.resources.configuration).apply {
            setLocale(Locale.US)
            fontScale = 1f
        }
        val usContext = context.createConfigurationContext(usEnglish)
        val frameClock = mutableLongStateOf(0L)
        rule.setContent {
            val density = remember(fontScale) { densityAt(usContext, fontScale) }
            CompositionLocalProvider(LocalContext provides usContext, LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    MonitorTopBar(
                        sensorId = "A1B2C3D4",
                        sensorName = "Polar H10 A1B2C3D4",
                        vitals = vitals,
                        frameClock = frameClock,
                        playheadNs = 0L,
                        shownWallMs = shownWallMs,
                        interrupted = interrupted,
                        beepError = "no audio track",
                        onStop = {},
                        locked = false,
                        onLock = {},
                        onLockPlaced = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        // The clock's date and time are what made the row too long; check the bar shows the long form.
        val clock = clock()
        assertTrue("the clock reads \"$clock\", not a US English date and 12-hour time", clock.contains('/') && (clock.contains("AM") || clock.contains("PM")))
    }

    /** What a screen reader hears the clock say, which is what it shows. */
    private fun clock(): String = rule.onNodeWithContentDescription(context.getString(R.string.tip_clock), substring = true).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString()

    private fun bounds(tip: Int): DpRect = rule.onNodeWithContentDescription(context.getString(tip), substring = true).getUnclippedBoundsInRoot()

    private fun bar(): DpRect = rule.onNodeWithTag(BAR).getUnclippedBoundsInRoot()

    private fun assertWhole(tip: Int) {
        val control = bounds(tip)
        assertEquals("${context.getString(tip)} at $control", CONTROL_SIZE.value, (control.right - control.left).value, 0.5f)
        assertTrue("${context.getString(tip)} at $control, past the bar's right edge at ${bar().right}", control.right <= bar().right)
    }

    private fun DpRect.isLevelWith(other: DpRect) = top < other.bottom && bottom > other.top

    @Test
    fun onAPhoneStopAndTheLockKeepTheirSizeAndTheClockStaysClearOfThem() {
        show(411.dp)
        assertWhole(R.string.monitor_stop_tip)
        assertWhole(R.string.monitor_lock_tip)
        val clock = bounds(R.string.tip_clock)
        val stop = bounds(R.string.monitor_stop_tip)
        assertTrue("the clock at $clock runs under Stop at $stop", clock.right <= stop.left)
        assertTrue("heart rate is beside Stop, though a phone has no room for one row", !bounds(HEART_RATE).isLevelWith(stop))
    }

    /** Wide enough for the old fixed threshold to choose one row, too narrow for the row to fit. */
    @Test
    fun justPastTheOldThresholdTheBarTakesTwoRowsAndKeepsStopAndTheLockWhole() {
        show(650.dp)
        assertWhole(R.string.monitor_stop_tip)
        assertWhole(R.string.monitor_lock_tip)
        assertTrue("heart rate is beside the lock, in a row too long for 650 dp", !bounds(HEART_RATE).isLevelWith(bounds(R.string.monitor_lock_tip)))
    }

    @Test
    fun whereEverythingFitsItIsOneRow() {
        show(1000.dp)
        assertWhole(R.string.monitor_stop_tip)
        assertWhole(R.string.monitor_lock_tip)
        assertTrue("heart rate is not on the lock's row", bounds(HEART_RATE).isLevelWith(bounds(R.string.monitor_lock_tip)))
        assertTrue("the clock is not on the lock's row", bounds(R.string.tip_clock).isLevelWith(bounds(R.string.monitor_lock_tip)))
    }

    /** On the test phone at 2.0 on 2026-12-01 the clock broke every few characters, and icons took taps over 43 dp. */
    @Test
    fun everyControlTakesAFingerAndOnlyTheClockWrapsOnAPhoneAtEveryTextSize() {
        show(411.dp)
        for (scale in listOf(0.8f, 1f, 1.3f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                // The sensor, the clock, the warning, two pairs of vitals, heart rate, the device's battery, Stop and the lock.
                rule.assertEveryControlTakesAFinger(BAR, case, count = 9)
                rule.assertTextIsWhole(BAR, case, mayWrap = { it.contains('/') })
            }
        }
    }

    /**
     * The clock's date and time are each whole, from a window 229 dp wide, the narrowest the page check used,
     * to a phone on its side, at every text size: where the two do not fit on one line the line breaks
     * between them, and nowhere else (decision `0132`). At 229 dp and a larger text size the clock was
     * squeezed beside the device's battery, and its time broke inside. The sensor's id, squeezed at 229 dp
     * as well, is checked by [inAWindowAsNarrowAsHalfAPhoneTheSensorsIdIsWholeOnOneLine].
     */
    @Test
    fun theClocksDateAndTimeAreNeverBrokenInsideDownToAWindow229DpWide() {
        show(411.dp)
        shownWallMs = Calendar.getInstance().apply { set(2026, 10, 28, 22, 11, 48) }.timeInMillis
        for (scale in listOf(0.8f, 1f, 1.3f, 2f)) {
            for (across in listOf(229.dp, 300.dp) + PHONE_WIDTHS + 466.dp) {
                width = across
                fontScale = scale
                rule.waitForIdle()
                val case = "$across at a text size of $scale"
                val layout = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
                    .mapNotNull { node ->
                        val layouts = mutableListOf<TextLayoutResult>()
                        val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                        layouts.singleOrNull()
                    }.single { '/' in it.layoutInput.text.text }
                val text = layout.layoutInput.text.text
                val lines = (0 until layout.lineCount).map { text.substring(layout.getLineStart(it), layout.getLineEnd(it)) }
                val brokenInside = (0 until layout.lineCount - 1).filter { line ->
                    val end = layout.getLineEnd(line, visibleEnd = false)
                    end > 0 && !Character.isWhitespace(text[end - 1])
                }
                assertTrue("$case: the clock \"$text\" is broken inside its date or its time, as $lines", brokenInside.isEmpty())
                assertTrue("$case: the clock \"$text\" takes ${layout.lineCount} lines", layout.lineCount <= 2)
            }
        }
    }

    /**
     * In the past the clock gave the device's time now, beside the vitals of the moment shown, in the
     * same style. It gives the moment shown now, marked as such, and the device's battery, which is
     * about now, stands with the warning, Stop and the lock, a wider gap from the rest (decision `0062`).
     */
    @Test
    fun inThePastTheClockGivesTheMomentShownAndWhatIsAboutNowStandsApart() {
        show(1000.dp)
        shownWallMs = Calendar.getInstance().apply { set(2026, 10, 28, 4, 51, 7) }.timeInMillis
        rule.waitForIdle()
        val clock = rule.onNodeWithContentDescription(context.getString(R.string.tip_clock_shown), substring = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString()
        assertTrue("the clock reads \"$clock\"", clock.contains("4:51:07") && clock.contains("28"))
        assertEquals(0, rule.onAllNodesWithContentDescription(context.getString(R.string.tip_clock), substring = true).fetchSemanticsNodes().size)

        val heartRate = bounds(HEART_RATE)
        val warning = rule.onNodeWithContentDescription("no audio track", substring = true).getUnclippedBoundsInRoot()
        val battery = rule.onNodeWithContentDescription(context.getString(R.string.tip_device_battery, ""), substring = true).getUnclippedBoundsInRoot()
        val stop = bounds(R.string.monitor_stop_tip)
        assertTrue(
            "heart rate, the warning, the battery and Stop, left to right",
            heartRate.right < warning.left && warning.right < battery.left && battery.right < stop.left,
        )
        assertEquals("between the moment shown and now", 32f, (warning.left - heartRate.right).value, 0.5f)
        assertEquals("within what is about now", 16f, (battery.left - warning.right).value, 0.5f)
    }

    /**
     * While the sensor reports no skin contact, the heart rate and the last RR interval are a dash, and
     * are heard so, with contact OFF beside them (decision `0072`). They used to be the sensor's numbers,
     * dimmed, which then are not the heart's.
     */
    @Test
    fun withoutSkinContactTheHeartRateAndTheLastRrIntervalAreADash() {
        show(1000.dp)
        fun heard(text: String) = rule.onAllNodesWithContentDescription(text, substring = true).fetchSemanticsNodes().size
        val heartRate = context.resources.getQuantityString(R.plurals.spoken_heart_rate, 167, 167)
        val rr = context.getString(R.string.tip_rr, "690")
        val noRr = context.getString(R.string.tip_rr, context.getString(R.string.monitor_no_value))
        fun reported(contact: Boolean) {
            vitals.value = MonitorSnapshot.EMPTY.copy(heartRate = HeartRate(bpm = 167, lastRrMs = 690, contact = contact, receivedMonoNs = 0))
            rule.waitForIdle()
        }

        reported(contact = true)
        assertEquals("with contact: 167 bpm, 690 ms, no dash", listOf(1, 1, 0), listOf(heard(heartRate), heard(rr), heard(noRr)))
        reported(contact = false)
        assertEquals("without contact: no 167 bpm, no 690 ms, a dash", listOf(0, 0, 1), listOf(heard(heartRate), heard(rr), heard(noRr)))
        assertEquals(1, heard(context.getString(R.string.spoken_heart_rate_none)))
        assertEquals(1, heard(context.getString(R.string.monitor_contact_none)))
    }

    /**
     * Over an interruption between two segments the connection is said to be interrupted, whatever the
     * segment before it left it as (decision `0086`). It used to say that segment's last state, here
     * Connected, though nothing was connected then.
     */
    @Test
    fun overAnInterruptionTheConnectionIsInterruptedRatherThanTheLastStateBeforeIt() {
        vitals.value = MonitorSnapshot.EMPTY.copy(connection = RawEvents.CONNECTED)
        show(1000.dp)
        fun heard(state: Int) = rule.onAllNodesWithContentDescription(context.getString(state), substring = true).fetchSemanticsNodes().size
        assertEquals("before it", listOf(1, 0), listOf(heard(R.string.monitor_connected), heard(R.string.monitor_interrupted)))
        interrupted = true
        rule.waitForIdle()
        assertEquals("over it", listOf(0, 1), listOf(heard(R.string.monitor_connected), heard(R.string.monitor_interrupted)))
    }

    /**
     * In a window 229 dp wide, as a phone's screen split in two the long way gives, the sensor's id broke
     * over two lines, "A1B2" above "C3D4", squeezed beside Stop and the lock (an emulator, `wm size`); an
     * identifier never breaks (`docs/rules/ui.md`). Stop and the lock keep their size too.
     */
    @Test
    fun inAWindowAsNarrowAsHalfAPhoneTheSensorsIdIsWholeOnOneLine() {
        show(229.dp)
        rule.assertUnbroken("229 dp", "A1B2C3D4")
        assertWhole(R.string.monitor_stop_tip)
        assertWhole(R.string.monitor_lock_tip)
    }

    /** Neither was marked as a button, though a tap on each does what it says: both are a tip's anchor (`WithTip`). */
    @Test
    fun aScreenReaderHearsStopAndTheLockAsButtons() {
        show(411.dp)
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        rule.onNodeWithContentDescription(context.getString(R.string.monitor_stop_tip)).assert(button)
        rule.onNodeWithContentDescription(context.getString(R.string.monitor_lock_tip)).assert(button)
    }

    /** On the test phone on 2026-12-01 neither showed until the screen was rebuilt. */
    @Test
    fun theClockFollowsTheDevicesClockFormatAndTimeZoneWhileItShows() {
        show(1000.dp)
        shell("settings put system time_12_24 24")
        assertClockBecomes("a 24-hour time") { !it.contains("AM") && !it.contains("PM") }

        val before = TimeZone.getDefault()
        // Five and a half hours ahead of the device, so the minutes tell the two zones apart too.
        val ahead = SimpleTimeZone(before.getOffset(System.currentTimeMillis()) + 19_800_000, "ahead")
        try {
            TimeZone.setDefault(ahead)
            assertClockBecomes("the time in the new zone") { text ->
                val now = System.currentTimeMillis()
                listOf(now, now - 60_000).any { text.contains(SimpleDateFormat("HH:mm:", Locale.US).apply { timeZone = ahead }.format(Date(it))) }
            }
        } finally {
            TimeZone.setDefault(before)
        }
    }

    private fun assertClockBecomes(what: String, isIt: (String) -> Boolean) {
        repeat(5) {
            rule.mainClock.advanceTimeBy(1_000)
            rule.waitForIdle()
        }
        assertTrue("the clock reads \"${clock()}\", not $what", isIt(clock()))
    }

    private companion object {
        const val BAR = "bar"

        /** What heart rate says here, where none has come in. */
        val HEART_RATE = R.string.spoken_heart_rate_none

        /** Stop's and the lock's targets, around their circles. */
        val CONTROL_SIZE = 48.dp
    }
}
