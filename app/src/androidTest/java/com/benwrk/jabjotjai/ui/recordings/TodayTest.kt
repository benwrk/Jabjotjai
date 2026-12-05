package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

/**
 * Main's "Today" follows the day: a day that started while the app was in the background is today
 * once the app comes back, as after a night recording with the app left open, where a day computed
 * once headed the day before's recordings "Today".
 */
@RunWith(AndroidJUnit4::class)
class TodayTest {

    @get:Rule
    val rule = createComposeRule()

    /** The screen's lifecycle, moved by the test as the operating system moves the activity's. */
    private class Screen : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun aDayThatStartedWhileTheAppWasAwayIsTodayOnceItComesBack() {
        val zone = ZoneId.systemDefault()
        val tuesday = LocalDate.of(2026, 12, 1)
        var nowMs = tuesday.atTime(23, 0).atZone(zone).toInstant().toEpochMilli()
        val screen = Screen()
        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.RESUMED }
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides screen) { Text(rememberToday { nowMs }.toString()) }
        }
        rule.onNodeWithText("2026-12-01").assertExists()

        // Left for the night with the screen off, and opened again the next morning.
        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.CREATED }
        nowMs = tuesday.plusDays(1).atTime(7, 0).atZone(zone).toInstant().toEpochMilli()
        rule.waitForIdle()
        rule.onNodeWithText("2026-12-01").assertExists()
        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.RESUMED }
        rule.onNodeWithText("2026-12-02").assertExists()
    }
}
