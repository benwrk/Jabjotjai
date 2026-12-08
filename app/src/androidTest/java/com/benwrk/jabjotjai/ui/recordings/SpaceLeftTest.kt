package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Main looks at the space left again each time it comes back to the front, so space freed in another
 * app lets the offer's Resume be used (decision `0099`). Nothing looked again then, and Resume stayed
 * unavailable as too full until the list was read again, the app's own button to free space was used,
 * or the offer was dismissed.
 */
@RunWith(AndroidJUnit4::class)
class SpaceLeftTest {

    @get:Rule
    val rule = createComposeRule()

    /** The screen's lifecycle, moved by the test as the operating system moves the activity's. */
    private class Screen : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun spaceFreedInAnotherAppIsSeenOnComingBack() {
        // Under an hour of recording: too full to resume in.
        val freeBytes = AtomicLong(10_000_000)
        val looks = AtomicInteger()
        val screen = Screen()
        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.RESUMED }
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides screen) {
                val space = rememberSpaceLeft(nothingRecording = true, listed = Unit) {
                    looks.incrementAndGet()
                    freeBytes.get()
                }
                val shown by space.freeBytes.collectAsState()
                Text("$shown")
            }
        }
        awaitText("10000000")
        assertEquals("looked at once as it is first shown", 1, looks.get())

        // Away, as in the app where the space is freed: nothing is looked at.
        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.CREATED }
        freeBytes.set(5_000_000_000)
        rule.waitForIdle()
        rule.onNodeWithText("10000000").assertExists()
        assertEquals(1, looks.get())

        rule.runOnUiThread { screen.registry.currentState = Lifecycle.State.RESUMED }
        awaitText("5000000000")
        assertEquals(2, looks.get())
    }

    /** Waits for [text] on screen; the look is made off the main thread, which the rule does not wait for. */
    private fun awaitText(text: String) = rule.waitUntil(WAIT_MS) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
