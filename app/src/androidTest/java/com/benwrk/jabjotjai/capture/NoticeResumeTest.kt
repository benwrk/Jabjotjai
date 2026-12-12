package com.benwrk.jabjotjai.capture

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.ResumeRequest
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.ui.recordings.RecordingsViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Resume in the notice that a recording stopped resumes it, through the activity it opens (decisions
 * `0044` and `0045`). The effect that acts on it let go of the request before looking for the stopped
 * recording, which changed its own key, and the recomposition that followed cancelled it during the
 * look: the app opened on Main with the offer still there and nothing recording, and a recording the
 * user had asked to resume stayed stopped.
 *
 * Each test stops a recording on the fake sensor by stopping its service, as the operating system can,
 * so that it is found to resume, then opens the app as the notice's Resume does.
 */
@RunWith(AndroidJUnit4::class)
class NoticeResumeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor

    @Before
    fun startClean() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        // The notice's Resume asks for Bluetooth to be turned on first, with the operating system's own
        // dialog, which nothing here would answer.
        shell("cmd bluetooth_manager enable")
        await("Bluetooth to be on") { true.takeIf { context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true } }
        CaptureRecovery.forget(context) { true }
    }

    @After
    fun stopAnyRecording() {
        if (Capture.state.value is CaptureState.Running) {
            Capture.stop(context)
            await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        }
        CaptureRecovery.forget(context) { true }
        StoppedNotification.cancel(context)
    }

    /** From the notice with the app not open, as after a night: the activity starts with the tap's intent. */
    @Test
    fun theNoticesResumeResumesTheRecordingItNames() {
        val stopped = stoppedRecording()
        ActivityScenario.launch<MainActivity>(noticesResume(stopped)).use {
            assertEquals("resumed into a segment continuing the one stopped", stopped, resumedSegmentContinues())
        }
    }

    /**
     * The activity recreated while the app looks for the stopped recording, as when the device is turned
     * just after the tap: the new activity looks again and resumes it. The look is kept under way by
     * holding the lock every look for a stopped recording takes, until the activity has been recreated.
     */
    @Test
    fun aResumeUnderWayOutlivesTheActivityBeingRecreated() {
        val stopped = stoppedRecording()
        // Opened through the notification's own name of the app, with nothing asked: the scenario follows the
        // activity by its intent, which the tap's replaces, and stops following it where the two differ in their
        // action, categories or component, as the launcher's intent and one naming `MainActivity` would
        // (`ActivityScenario.activityMatchesIntent`, androidx.test core 1.7.0 source, read 2026-12-09 and
        // 2026-12-12).
        ActivityScenario.launch<MainActivity>(MainActivity.notificationAction(context)).use { scenario ->
            // The request waits for the recordings to be read, which looks for the stopped one too.
            await("the recordings to be read") {
                val loaded = AtomicBoolean()
                scenario.onActivity { loaded.set(ViewModelProvider(it)[RecordingsViewModel::class.java].loaded.value) }
                true.takeIf { loaded.get() }
            }
            val holding = CountDownLatch(1)
            val letGo = CountDownLatch(1)
            // On a thread of its own, so that if the main thread ever waited on the lock too, the hold
            // would still end, and the test fail rather than hang.
            val holder = thread(name = "holding recovery") {
                synchronized(CaptureRecovery.guard) {
                    holding.countDown()
                    letGo.await(HOLD_MS, TimeUnit.MILLISECONDS)
                }
            }
            holding.await()
            try {
                // As the operating system delivers the tap to the activity already open.
                scenario.onActivity { instrumentation.callActivityOnNewIntent(it, noticesResume(stopped)) }
                await("the app's look for the stopped recording to wait on the lock") { true.takeIf { appLookWaiting() } }
                scenario.recreate()
            } finally {
                letGo.countDown()
                holder.join()
            }
            assertEquals("resumed into a segment continuing the one stopped", stopped, resumedSegmentContinues())
        }
    }

    /**
     * A tap the activity finishes before acting on goes with it: the app opened again from the launcher, in
     * the same process, does not resume the recording with no new tap, and the recording stays offered.
     * Back on Main finishes an activity the notice opened, its process living on: the operating system moves
     * the app to the back instead only where the home screen opened it and was the last to bring it to the
     * front (decision `0121`). Here the activity is finished as Back finishes it, while the app's look for
     * recordings is held, so that the tap waits to be acted on.
     */
    @Test
    fun aTapTheActivityFinishesBeforeActingOnIsNotActedOnWhenTheAppIsOpenedAgain() {
        val stopped = stoppedRecording()
        whileTheAppsLookIsHeld {
            val scenario = ActivityScenario.launch<MainActivity>(noticesResume(stopped))
            assertNotNull("the tap taken", ResumeRequest.asked.value)
            // Finishes it, as Back does: closing the scenario calls the activity's `finish`
            // (`InstrumentationActivityInvoker.finishActivity`, androidx.test core 1.7.0 source, read 2026-12-09).
            scenario.close()
        }
        assertNotResumedWhenOpenedFromTheLauncher(stopped)
    }

    /**
     * The same for an activity the operating system destroyed without finishing it, its process living on,
     * and then restored: the restored one takes the tap over, so that its finishing lets the tap go too. It
     * used to take nothing, its intent's tap counted as taken already, and the tap outlived both. Here the
     * activity's view models are cleared and it is then recreated, as the operating system's destroying it
     * clears them and restoring it recreates it with what it saved (`ComponentActivity`, activity 1.13.0
     * source, read 2026-12-09). "Don't keep activities", which would destroy it so, did not take effect set
     * from a shell: an activity left with Home stayed stopped (an API 37 emulator, 2026-12-09).
     *
     * Recreated in place, an activity is handed the intent this process already took the tap's extra out
     * of, so the extra is put back first. Restored, it is handed the system's copy, which still has it: the
     * activity's record in `dumpsys activity activities` still said "has extras", the extra the only one,
     * once the app had taken it out of its own (an API 37 emulator, 2026-12-09). That the system hands that
     * copy to an activity it restores is not documented.
     */
    @Test
    fun aTapAnActivityRestoredInItsPlaceFinishesBeforeActingOnIsNotActedOnWhenTheAppIsOpenedAgain() {
        val stopped = stoppedRecording()
        whileTheAppsLookIsHeld {
            val scenario = ActivityScenario.launch<MainActivity>(noticesResume(stopped))
            assertNotNull("the tap taken", ResumeRequest.asked.value)
            scenario.onActivity {
                it.viewModelStore.clear()
                it.intent.putExtra(MainActivity.EXTRA_RESUME, stopped)
            }
            scenario.recreate()
            scenario.close()
        }
        assertNotResumedWhenOpenedFromTheLauncher(stopped)
    }

    /**
     * Runs [block] while the lock every look of the app's for a stopped recording takes is held, so that a
     * tap waits to be acted on.
     */
    private fun whileTheAppsLookIsHeld(block: () -> Unit) {
        val holding = CountDownLatch(1)
        val letGo = CountDownLatch(1)
        val holder = thread(name = "holding recovery") {
            synchronized(CaptureRecovery.guard) {
                holding.countDown()
                letGo.await(HOLD_MS, TimeUnit.MILLISECONDS)
            }
        }
        holding.await()
        try {
            block()
        } finally {
            letGo.countDown()
            holder.join()
        }
    }

    /**
     * Opens the app from the launcher, in the same process, and checks that the recording of [stopped] is not
     * resumed with no new tap, and stays offered.
     */
    private fun assertNotResumedWhenOpenedFromTheLauncher(stopped: String) {
        val launchers = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, MainActivity::class.java)
        ActivityScenario.launch<MainActivity>(launchers).use { scenario ->
            await("the recordings to be read") {
                val loaded = AtomicBoolean()
                scenario.onActivity { loaded.set(ViewModelProvider(it)[RecordingsViewModel::class.java].loaded.value) }
                true.takeIf { loaded.get() }
            }
            val deadline = SystemClock.elapsedRealtime() + RESUME_WAIT_MS
            while (SystemClock.elapsedRealtime() < deadline) {
                assertFalse("resumed with no new tap", Capture.state.value is CaptureState.Running)
                Thread.sleep(POLL_MS)
            }
        }
        assertEquals("still offered", stopped, (CaptureRecovery.find(context) as? Recovery.Found)?.unclean?.running?.segment)
    }

    /**
     * Records on the fake sensor, then stops its service as the operating system can, leaving a recording
     * to resume; its segment.
     */
    private fun stoppedRecording(): String {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val file = await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }
        // Without a frame, the recording would go to the bin when it ends.
        await("a frame") { file.readLines().firstOrNull { it.startsWith("{\"type\":\"ecg\"") } }
        context.stopService(Intent(context, CaptureService::class.java))
        await("the recording to end") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        val segment = file.nameWithoutExtension
        assertEquals("the stopped recording is found to resume", segment, (CaptureRecovery.find(context) as? Recovery.Found)?.unclean?.running?.segment)
        return segment
    }

    /** The intent the notice's Resume opens the app with, as `StoppedNotification` builds it. */
    private fun noticesResume(segment: String): Intent =
        MainActivity.notificationAction(context).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_RESUME, segment)

    /** Whether a look of the app's, from its activity, waits for the lock that [CaptureRecovery.guard] holds. */
    private fun appLookWaiting(): Boolean = Thread.getAllStackTraces().any { (thread, frames) ->
        thread.state == Thread.State.BLOCKED &&
            frames.any { it.className == RecoveryGuard::class.java.name } &&
            frames.any { it.className.startsWith(MainActivity::class.java.name) }
    }

    /** The segment the recording resumed into continues, once one is recording; fails if none does within [RESUME_WAIT_MS]. */
    private fun resumedSegmentContinues(): String? {
        val deadline = SystemClock.elapsedRealtime() + RESUME_WAIT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            (Capture.state.value as? CaptureState.Running)?.file?.let { file: File -> return RawReader(file).header()?.continues }
            Thread.sleep(POLL_MS)
        }
        fail("nothing resumed within $RESUME_WAIT_MS ms; the state is ${Capture.state.value}")
        return null
    }

    private fun shell(command: String) {
        val _ = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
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

        /** How long the resume is given to start, from the app being opened or the lock let go. */
        const val RESUME_WAIT_MS = 15_000L

        /** The longest the lock is held, should the main thread ever wait on it as well. */
        const val HOLD_MS = 10_000L
    }
}
