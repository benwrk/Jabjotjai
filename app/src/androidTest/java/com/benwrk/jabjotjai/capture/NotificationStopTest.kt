package com.benwrk.jabjotjai.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.OpenedApp
import com.benwrk.jabjotjai.ui.monitor.StopQuestion
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The notification's Stop opens the app to ask before stopping, once for each tap. Opened again from Recents,
 * which hands the activity the intent its task was started with, or restored by the operating system, which
 * hands it the intent it was first given, the app asked "Stop recording?" again after it had been answered.
 *
 * The tap opens the monitor on the recording being made, which draws every frame, so the activity is driven
 * through [OpenedApp] rather than `ActivityScenario`, whose waits for the app to be idle have no time limit.
 */
@RunWith(AndroidJUnit4::class)
class NotificationStopTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor

    @Before
    fun startClean() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        CaptureRecovery.forget(context) { true }
        StopQuestion.answered()
    }

    @After
    fun stopAnyRecording() {
        StopQuestion.answered()
        OpenedApp.close()
        if (Capture.state.value is CaptureState.Running) {
            Capture.stop(context)
            await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        }
        CaptureRecovery.forget(context) { true }
        StoppedNotification.cancel(context)
    }

    /** What the tap opens the app with, as the notification builds it; the recording being made. */
    private fun stopTap(): Intent = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ASK_TO_STOP, true)

    private fun recording(): File {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        return await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }
    }

    /** The tap itself asks, which shows the cases below are not quiet for want of a recording or a tap. */
    @Test
    fun theTapAsks() {
        val file = recording()
        OpenedApp.open(context, stopTap())
        assertEquals(file, StopQuestion.askedAbout.value)
    }

    @Test
    fun reopenedFromRecentsItDoesNotAskAgain() {
        recording()
        OpenedApp.open(context, stopTap().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertNull("asked again", StopQuestion.askedAbout.value)
    }

    /**
     * Restored, the activity is handed the intent the operating system kept, which still has the tap's extra
     * (see `NoticeResumeTest`); recreated in place, it is handed its own, which this process took the extra
     * out of, so the extra is put back first.
     */
    @Test
    fun restoredAfterTheQuestionWasAnsweredItDoesNotAskAgain() {
        val file = recording()
        val activity = OpenedApp.open(context, stopTap())
        assertEquals(file, StopQuestion.askedAbout.value)
        // Answered: Cancel.
        StopQuestion.answered()
        OpenedApp.onMain { activity.intent.putExtra(MainActivity.EXTRA_ASK_TO_STOP, true) }
        OpenedApp.recreate(activity)
        assertNull("asked again", StopQuestion.askedAbout.value)
    }

    private fun <T : Any> await(what: String, check: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        while (true) {
            check()?.let { return it }
            if (SystemClock.elapsedRealtime() > deadline) fail("waited $WAIT_MS ms for $what; the state is ${Capture.state.value}")
            Thread.sleep(POLL_MS)
        }
    }

    private companion object {
        const val WAIT_MS = 20_000L
        const val POLL_MS = 100L
    }
}
