package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The lock layer on its own, over a button and with the lock's place at the top right, as on the
 * monitor. Run on a device or an emulator; CI runs only the unit tests.
 */
@RunWith(AndroidJUnit4::class)
class LockLayerTest {

    @get:Rule
    val rule = createComposeRule()

    private var slot by mutableStateOf(Rect.Zero)
    private var button = Rect.Zero
    private var unlocks = 0
    private var buttonClicks = 0
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locked = context.getString(R.string.monitor_locked)
    private val hint = context.getString(R.string.monitor_unlock_hint)

    @Before
    fun setUp() {
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                Button(
                    onClick = { buttonClicks++ },
                    modifier = Modifier.align(Alignment.BottomStart).padding(24.dp).onGloballyPositioned { button = it.boundsInWindow() },
                ) { Text("Under the lock") }
                Box(Modifier.align(Alignment.TopEnd).padding(16.dp).size(40.dp).onGloballyPositioned { slot = it.boundsInWindow() })
                LockLayer(slot, onUnlock = { unlocks++ })
            }
        }
        rule.waitForIdle()
    }

    /** A point in the window, in the root's own coordinates, where touch input is given. */
    private fun inRoot(window: Offset): Offset = window - rule.onRoot().fetchSemanticsNode().positionInWindow

    private fun dp(value: Float): Float = value * context.resources.displayMetrics.density

    @Test
    fun slidingTheLockDownIntoTheRingUnlocks() {
        val lock = inRoot(slot.center)
        rule.onRoot().performTouchInput {
            down(lock)
            moveTo(lock + Offset(0f, dp(80f)))
            moveTo(lock + Offset(0f, dp(160f)))
            up()
        }
        rule.waitForIdle()
        assertEquals(1, unlocks)
    }

    @Test
    fun lettingGoShortOfTheRingDoesNotUnlock() {
        val lock = inRoot(slot.center)
        rule.onRoot().performTouchInput {
            down(lock)
            moveTo(lock + Offset(0f, dp(60f)))
            up()
        }
        rule.waitForIdle()
        assertEquals(0, unlocks)
    }

    /** Taken just below the lock, where a finger would, the slide still unlocks. */
    @Test
    fun theLockCanBeTakenJustBelowIt() {
        val below = inRoot(slot.center) + Offset(0f, dp(36f))
        rule.onRoot().performTouchInput {
            down(below)
            moveTo(below + Offset(0f, dp(80f)))
            moveTo(below + Offset(0f, dp(160f)))
            up()
        }
        rule.waitForIdle()
        assertEquals(1, unlocks)
    }

    @Test
    fun aTouchAnywhereElseReachesNothingUnderTheLock() {
        val target = inRoot(button.center)
        rule.onRoot().performTouchInput {
            down(target)
            up()
        }
        rule.onRoot().performTouchInput {
            down(target)
            moveTo(center)
            up()
        }
        rule.waitForIdle()
        assertEquals(0, buttonClicks)
        assertEquals(0, unlocks)
    }

    /** The way out shows on locking, goes after a while, and comes back at a touch. */
    @Test
    fun aTouchShowsTheWayOut() {
        rule.onNodeWithText(hint).assertExists()
        rule.mainClock.advanceTimeBy(5_000)
        rule.waitForIdle()
        rule.onNodeWithText(hint).assertDoesNotExist()
        rule.onRoot().performTouchInput {
            down(inRoot(button.center))
            up()
        }
        rule.waitForIdle()
        rule.onNodeWithText(hint).assertExists()
        assertEquals(0, unlocks)
    }

    @Test
    fun aScreenReaderCanUnlockDirectly() {
        rule.onNodeWithContentDescription(locked).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(1, unlocks)
    }
}
