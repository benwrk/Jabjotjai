package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.SimpleTimeZone
import java.util.TimeZone

/**
 * The monitor's clock and the viewer's title follow the device's time settings, looked at once a
 * second while the screen is started, and not at all while it is not: nothing is read for the monitor
 * while it is not on screen (`docs/spec.md` `monitor-not-read-offscreen`). The time zone stands for both settings
 * here, being one the test can change without touching the device's.
 */
@RunWith(AndroidJUnit4::class)
class TimeSettingsTest {

    @get:Rule
    val rule = createComposeRule()

    private val before: TimeZone = TimeZone.getDefault()

    @After
    fun putTheTimeZoneBack() {
        TimeZone.setDefault(before)
    }

    /** The screen's lifecycle, moved by the test as the operating system moves the activity's. */
    private class Screen : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private fun seconds(count: Int) = repeat(count) {
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    @Test
    fun theyAreLookedAtEachSecondOnlyWhileTheScreenIsStarted() {
        val screen = Screen()
        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.RESUMED }
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides screen) { Text("zone ${rememberTimeSettings().timeZone}") }
        }
        rule.onNodeWithText("zone ${before.id}").assertExists()

        // On screen, a change is seen within a second or two: what makes the silence below mean something.
        TimeZone.setDefault(SimpleTimeZone(0, "on screen"))
        seconds(2)
        rule.onNodeWithText("zone on screen").assertExists()

        // In the background, as with the screen off overnight: looked at once a second, it would show.
        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.CREATED }
        rule.waitForIdle()
        TimeZone.setDefault(SimpleTimeZone(0, "in the background"))
        seconds(5)
        rule.onNodeWithText("zone on screen").assertExists()

        // Back on screen, it is looked at again at once.
        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.RESUMED }
        rule.waitForIdle()
        rule.onNodeWithText("zone in the background").assertExists()
    }
}
