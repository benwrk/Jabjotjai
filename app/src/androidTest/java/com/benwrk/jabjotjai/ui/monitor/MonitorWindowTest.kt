package com.benwrk.jabjotjai.ui.monitor

import android.content.pm.ActivityInfo
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What the monitor asks of its window: the screen kept on, and the orientation held while locked,
 * each only while asked and never once the monitor has gone. Run on a device or an emulator; CI
 * runs only the unit tests.
 */
@RunWith(AndroidJUnit4::class)
class MonitorWindowTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var asked by mutableStateOf(false)
    private var shown by mutableStateOf(true)

    private fun requested() = rule.activity.requestedOrientation

    @Test
    fun theOrientationIsHeldOnlyWhileAsked() {
        rule.setContent { HoldOrientationWhile(asked) }
        rule.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, requested())

        asked = true
        rule.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, requested())

        asked = false
        rule.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, requested())
    }

    @Test
    fun leavingTheMonitorWhileHeldLetsTheScreenTurnAgain() {
        asked = true
        rule.setContent { if (shown) HoldOrientationWhile(asked) }
        rule.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, requested())

        shown = false
        rule.waitForIdle()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, requested())
    }

    @Test
    fun theScreenIsKeptOnOnlyWhileAsked() {
        lateinit var view: View
        rule.setContent {
            view = LocalView.current
            if (shown) KeepScreenOnWhile(asked)
        }
        rule.waitForIdle()
        assertEquals(false, view.keepScreenOn)

        asked = true
        rule.waitForIdle()
        assertEquals(true, view.keepScreenOn)

        asked = false
        rule.waitForIdle()
        assertEquals(false, view.keepScreenOn)

        asked = true
        rule.waitForIdle()
        shown = false
        rule.waitForIdle()
        assertEquals(false, view.keepScreenOn)
    }
}
