package com.benwrk.jabjotjai.ui.monitor

import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import java.util.TimeZone

/**
 * The monitor's top bar as it squeezed the lock on an emulator: a US English date and time, which
 * is longer than most, the default text size, and Stop and a warning beside the lock. Run on a
 * device or an emulator; CI runs only the unit tests.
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

    /** The bar at [width], whatever the screen's own width, so a test can ask for a wider one. */
    private fun show(width: Dp) {
        val usEnglish = Configuration(context.resources.configuration).apply {
            setLocale(Locale.US)
            fontScale = 1f
        }
        val usContext = context.createConfigurationContext(usEnglish)
        val vitals = mutableStateOf(MonitorSnapshot.EMPTY)
        val frameClock = mutableLongStateOf(0L)
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalContext provides usContext, LocalDensity provides Density(density, fontScale = 1f)) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    MonitorTopBar(
                        sensorId = "A1B2C3D4",
                        sensorName = "Polar H10 A1B2C3D4",
                        live = null,
                        vitals = vitals,
                        frameClock = frameClock,
                        playheadNs = 0L,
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

    private fun clock(): String = rule.onNodeWithContentDescription(context.getString(R.string.tip_clock)).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString()

    private fun bounds(tip: Int): DpRect = rule.onNodeWithContentDescription(context.getString(tip)).getUnclippedBoundsInRoot()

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
        assertTrue("heart rate is beside Stop, though a phone has no room for one row", !bounds(R.string.tip_heart).isLevelWith(stop))
    }

    /** Wide enough for the old fixed threshold to choose one row, too narrow for the row to fit. */
    @Test
    fun justPastTheOldThresholdTheBarTakesTwoRowsAndKeepsStopAndTheLockWhole() {
        show(650.dp)
        assertWhole(R.string.monitor_stop_tip)
        assertWhole(R.string.monitor_lock_tip)
        assertTrue("heart rate is beside the lock, in a row too long for 650 dp", !bounds(R.string.tip_heart).isLevelWith(bounds(R.string.monitor_lock_tip)))
    }

    @Test
    fun whereEverythingFitsItIsOneRow() {
        show(1000.dp)
        assertWhole(R.string.monitor_stop_tip)
        assertWhole(R.string.monitor_lock_tip)
        assertTrue("heart rate is not on the lock's row", bounds(R.string.tip_heart).isLevelWith(bounds(R.string.monitor_lock_tip)))
        assertTrue("the clock is not on the lock's row", bounds(R.string.tip_clock).isLevelWith(bounds(R.string.monitor_lock_tip)))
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

        /** Stop's and the lock's circles. */
        val CONTROL_SIZE = 40.dp
    }
}
