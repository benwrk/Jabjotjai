package com.benwrk.jabjotjai.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.ui.monitor.StopQuestion
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The notification's Stop opens the app to ask before stopping, once for each tap. Opened again from Recents,
 * which hands the activity the intent its task was started with, or restored by the operating system, which
 * hands it the intent it was first given, the app asked "Stop recording?" again after it had been answered.
 *
 * The tap opens the monitor on the recording being made, which draws every frame, so the activity is driven
 * here rather than through `ActivityScenario`, which waits for the app to be idle before and after each step,
 * in `Instrumentation.waitForIdleSync`, with no time limit. Driven through the scenario, the recreating test
 * took 28 s to 100 s on a local API 36 emulator drawing in software on two host processors, where it took under
 * 4 s unslowed, and a thread dump showed its thread in `waitForIdleSync` under `ActivityScenario.recreate` while
 * the main thread drew the monitor's frames (2026-12-12). The shard of CI's instrumented tests that holds it gave
 * no output until the job's 45 minutes ran out (run 48893063221).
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
        closeTheApp()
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
        open(stopTap())
        assertEquals(file, StopQuestion.askedAbout.value)
    }

    @Test
    fun reopenedFromRecentsItDoesNotAskAgain() {
        recording()
        open(stopTap().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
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
        val activity = open(stopTap())
        assertEquals(file, StopQuestion.askedAbout.value)
        // Answered: Cancel.
        StopQuestion.answered()
        onMain { activity.intent.putExtra(MainActivity.EXTRA_ASK_TO_STOP, true) }
        recreate(activity)
        assertNull("asked again", StopQuestion.askedAbout.value)
    }

    /**
     * Opens the app with [intent] in a task of its own, as `ActivityScenario` did, and gives its activity once
     * resumed, by which time it has read the intent in `onCreate`.
     */
    private fun open(intent: Intent): MainActivity {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        return await("the app's activity to be resumed") { onMain { inStage(Stage.RESUMED).singleOrNull() } }
    }

    /** Recreates [activity] in place, as the operating system does when the device is turned, and waits until the new one is resumed. */
    private fun recreate(activity: MainActivity) {
        onMain { activity.recreate() }
        val _ = await("the app's activity to be recreated and resumed") { onMain { inStage(Stage.RESUMED).singleOrNull { it !== activity } } }
    }

    /** Finishes every activity of the app's not yet destroyed, and waits until they are. */
    private fun closeTheApp() {
        onMain { alive().forEach(MainActivity::finish) }
        await("the app's activities to be destroyed") { true.takeIf { onMain { alive().isEmpty() } } }
    }

    private fun alive(): List<MainActivity> = Stage.entries.filter { it != Stage.DESTROYED }.flatMap(::inStage)

    /** The app's activities in [stage]; asked on the main thread, as the registry requires. */
    private fun inStage(stage: Stage): List<MainActivity> =
        ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage).filterIsInstance<MainActivity>()

    /**
     * What [block] gives, run on the main thread without waiting for the app to be idle, as
     * `Instrumentation.runOnMainSync` runs it, but failing rather than waiting on where the main thread has not
     * run it within [WAIT_MS].
     */
    private fun <T> onMain(block: () -> T): T {
        val task = FutureTask(block)
        Handler(Looper.getMainLooper()).post(task)
        return try {
            task.get(WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            throw AssertionError("the main thread did not run a task within $WAIT_MS ms", e)
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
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
