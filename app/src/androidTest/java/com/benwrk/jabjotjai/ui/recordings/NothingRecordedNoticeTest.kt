package com.benwrk.jabjotjai.ui.recordings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.OpenedApp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.Capture
import com.benwrk.jabjotjai.capture.CaptureRecovery
import com.benwrk.jabjotjai.capture.CaptureState
import com.benwrk.jabjotjai.capture.FakeSensor
import com.benwrk.jabjotjai.capture.StoppedNotification
import com.benwrk.jabjotjai.raw.RawStreams
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.ui.monitor.StopQuestion
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A recording in which nothing was recorded goes to the bin when it stops, and says so with Restore
 * (`docs/spec.md` `nothing-recorded-to-bin`). Stopped on the monitor, it went with nothing said: its notice came as Main
 * appeared, and the effect Main had started for no notice showed it, was cancelled as the notice recomposed
 * Main, and let it go. That depended on timing this test does not reproduce: seen on every try on an emulator,
 * stopping on the monitor by hand. Let go as the activity is recreated too, as the device is turned, the
 * notice and its Restore were lost then, which this test does reproduce. In the bin, its row says nothing was
 * recorded, as Main's did.
 */
@RunWith(AndroidJUnit4::class)
class NothingRecordedNoticeTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor
    private val streams = listOf(RawStreams.ECG, RawStreams.ACC, RawStreams.HR)
    private val recorded = mutableListOf<String>()

    @Before
    fun startClean() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        CaptureRecovery.forget(context) { true }
        StopQuestion.answered()
        // Connected, with nothing sent: nothing is recorded.
        streams.forEach(sensor::hold)
    }

    @After
    fun stopAnyRecording() {
        StopQuestion.answered()
        OpenedApp.close()
        if (Capture.state.value is CaptureState.Running) {
            Capture.stop(context)
            await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        }
        streams.forEach(sensor::release)
        CaptureRecovery.forget(context) { true }
        StoppedNotification.cancel(context)
        val bin = RecordingStorage.bin(context)
        bin.list().filter { it.id in recorded }.forEach(bin::deletePermanently)
    }

    private fun recordingOfNothing(): File {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        return await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }.also { recorded += it.nameWithoutExtension }
    }

    private val said get() = context.getString(R.string.notice_nothing_recorded)

    private fun awaitShown(text: String, case: String) {
        try {
            rule.waitUntil(SHOWN_WITHIN_MS) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: Throwable) {
            throw AssertionError("$case: \"$text\" not shown within $SHOWN_WITHIN_MS ms", e)
        }
    }

    /**
     * The monitor's question is answered as its Stop does, from here: the monitor draws a frame whenever one
     * is due, so Compose's test rule, which waits for the screen to be idle, cannot tap while it shows. For
     * the same reason the app is opened and recreated through [OpenedApp], whose waits are bounded, rather
     * than `ActivityScenario`, whose waits for the app to be idle are not: opened onto the monitor, they are
     * what held a shard of CI's instrumented tests until its time ran out (see `NotificationStopTest`).
     */
    @Test
    fun stoppedOnTheMonitorItSaysSoAndStillDoesOnceTheDeviceIsTurned() {
        val file = recordingOfNothing()
        // The notification's Stop: the monitor, asking.
        val activity = OpenedApp.open(context, MainActivity.notificationAction(context).putExtra(MainActivity.EXTRA_ASK_TO_STOP, true))
        assertEquals("asked", file, StopQuestion.askedAbout.value)
        OpenedApp.onMain {
            StopQuestion.answered()
            Capture.stop(context)
        }
        await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        // Until the monitor has given way to Main.
        Thread.sleep(PAGE_CHANGE_MS)
        awaitShown(said, "after Stop on the monitor")
        rule.onNode(hasText(context.getString(R.string.notice_restore)) and hasClickAction()).assertExists()
        OpenedApp.recreate(activity)
        awaitShown(said, "once the activity was recreated")
    }

    @Test
    fun itsRowInTheBinSaysNothingWasRecorded() {
        val file = recordingOfNothing()
        Capture.stop(context)
        await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        await("the recording to go to the bin") { RecordingStorage.bin(context).list().firstOrNull { it.id == file.nameWithoutExtension } }
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            rule.waitUntil(SHOWN_WITHIN_MS) { rule.onAllNodes(hasContentDescription("Bin, ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            rule.onNode(hasContentDescription("Bin, ", substring = true)).performClick()
            awaitShown(context.getString(R.string.bin_hint), "the bin's page")
            rule.waitUntil(SHOWN_WITHIN_MS) {
                rule.onAllNodes(hasText(context.getString(R.string.main_nothing_recorded), substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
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
        const val SHOWN_WITHIN_MS = 10_000L

        /** Longer than the monitor takes to give way to Main once its recording has ended. */
        const val PAGE_CHANGE_MS = 2_000L
    }
}
