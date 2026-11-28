package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
 * The lock layer on its own, over a button, as over the monitor. Run on a device or an emulator; CI
 * runs only the unit tests.
 */
@RunWith(AndroidJUnit4::class)
class LockLayerTest {

    @get:Rule
    val rule = createComposeRule()

    private var button = Rect.Zero
    private var unlocks = 0
    private var buttonClicks = 0
    private val locked = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.monitor_locked)

    @Before
    fun setUp() {
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                Button(
                    onClick = { buttonClicks++ },
                    modifier = Modifier.align(Alignment.BottomStart).padding(24.dp).onGloballyPositioned { button = it.boundsInWindow() },
                ) { Text("Under the lock") }
                LockLayer(onUnlock = { unlocks++ })
            }
        }
        rule.waitForIdle()
    }

    /** A point in the window, in the root's own coordinates, where touch input is given. */
    private fun inRoot(window: Offset): Offset = window - rule.onRoot().fetchSemanticsNode().positionInWindow

    @Test
    fun slidingTheLockIntoTheMiddleUnlocks() {
        rule.onRoot().performTouchInput {
            val lock = lockRest(width.toFloat(), height.toFloat())
            down(lock)
            moveTo(lock + (center - lock) * 0.5f)
            moveTo(center)
            up()
        }
        rule.waitForIdle()
        assertEquals(1, unlocks)
    }

    @Test
    fun lettingGoShortOfTheMiddleDoesNotUnlock() {
        rule.onRoot().performTouchInput {
            val lock = lockRest(width.toFloat(), height.toFloat())
            down(lock)
            moveTo(lock + (center - lock) * 0.5f)
            up()
        }
        rule.waitForIdle()
        assertEquals(0, unlocks)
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

    @Test
    fun aScreenReaderCanUnlockDirectly() {
        rule.onNodeWithContentDescription(locked).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(1, unlocks)
    }
}
