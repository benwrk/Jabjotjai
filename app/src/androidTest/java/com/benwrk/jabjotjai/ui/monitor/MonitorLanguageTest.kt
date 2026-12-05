package com.benwrk.jabjotjai.ui.monitor

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.Playback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * The monitor's bars in a language written from right to left in digits the app's font does not have,
 * as on the test phone set to Arabic, Egypt, on 2026-12-01. Run on a device or an emulator; CI runs
 * only the unit tests.
 */
@RunWith(AndroidJUnit4::class)
class MonitorLanguageTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun left(resource: Int) = rule.onNodeWithContentDescription(context.getString(resource), substring = true).getUnclippedBoundsInRoot().left

    @Test
    fun theBarsRunLeftToRightInTheFontsOwnDigits() {
        val arabic = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag("ar-EG")) }
        val arabicContext = context.createConfigurationContext(arabic)
        // What makes the rest mean something: here a number is otherwise written in other digits.
        assertEquals("٨٧%", arabicContext.getString(R.string.monitor_percent, 87))
        val vitals = mutableStateOf(MonitorSnapshot.EMPTY.copy(batteryPercentage = 87))
        val frameClock = mutableLongStateOf(0L)
        rule.setContent {
            CompositionLocalProvider(
                LocalContext provides arabicContext,
                LocalConfiguration provides arabic,
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                MonitorText(height = 800.dp) {
                    Column(Modifier.requiredWidth(411.dp)) {
                        MonitorTopBar(
                            sensorId = "A1B2C3D4",
                            sensorName = "Polar H10 A1B2C3D4",
                            live = null,
                            vitals = vitals,
                            frameClock = frameClock,
                            playheadNs = 0L,
                            beepError = null,
                            onStop = {},
                            locked = false,
                            onLock = {},
                            onLockPlaced = {},
                        )
                        PlaybackBar(
                            playback = Playback.Live,
                            startNs = 0L,
                            nowNs = MINUTE_NS,
                            endNs = MINUTE_NS,
                            recordingSeconds = 60,
                            settings = DisplaySettings(),
                            onSettings = {},
                            onTogglePause = {},
                            onScrub = {},
                            onSeek = {},
                            onSpeed = {},
                            onLive = {},
                            onJump = {},
                            onOpenSettings = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()

        val shown = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text.trim() }
        // The sensor's battery, and under the playhead's time how long the recording has run.
        assertTrue("$shown", "87%" in shown && "0:01:00" in shown)
        // What a screen reader is told, in place of what is shown, keeps to the same digits.
        val told = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        assertTrue("$told", told.any { it.startsWith(context.getString(R.string.tip_clock)) })
        for (text in shown + told) {
            assertTrue("\"$text\" has digits the font does not", text.none { it.isDigit() && it !in '0'..'9' })
            assertTrue("\"$text\" has a mark that turns part of it round", text.none { it == '\u200F' || it == '\u200E' || it == '\u061C' })
        }

        assertTrue("Stop is not at the right", left(R.string.monitor_stop_tip) > left(R.string.tip_clock))
        assertTrue("the display settings are not at the right", left(R.string.display_open) > left(R.string.playback_pause))
    }

    private companion object {
        const val MINUTE_NS = 60_000_000_000L
    }
}
