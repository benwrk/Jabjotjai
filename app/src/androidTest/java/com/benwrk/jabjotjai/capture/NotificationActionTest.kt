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
import com.benwrk.jabjotjai.ResumeRequest
import com.benwrk.jabjotjai.ui.monitor.StopQuestion
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The notifications' Stop and Resume open the app through `NotificationAction`, an alias of the activity that is
 * not exported, and the activity takes their extras only from an intent to it (decision `0144`). The activity is
 * exported, as the launcher's entry, and took them from any intent: another app could put the question to stop
 * over the screen, or resume a stopped recording, with no tap of the user's. Through the activity's own name the
 * extras are now ignored, whether it is started or handed the intent while it shows; through the alias they work,
 * both ways, as an intent to an alias keeps the alias's name as its component.
 *
 * The app is driven through [OpenedApp], whose waits are bounded: the Stop tests open the monitor on a running
 * recording, which draws every frame (see `NotificationStopTest`).
 */
@RunWith(AndroidJUnit4::class)
class NotificationActionTest {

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
        ResumeRequest.asked.value?.let(ResumeRequest::done)
        if (Capture.state.value is CaptureState.Running) {
            Capture.stop(context)
            await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        }
        CaptureRecovery.forget(context) { true }
    }

    private fun throughTheActivity(): Intent = Intent(context, MainActivity::class.java)

    private fun throughTheAlias(): Intent = MainActivity.notificationAction(context)

    private fun recording(): File {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        return await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }
    }

    @Test
    fun theStopQuestionIsAskedThroughTheAliasAlone() {
        val file = recording()
        OpenedApp.open(context, throughTheActivity().putExtra(MainActivity.EXTRA_ASK_TO_STOP, true))
        assertNull("asked through the exported activity", StopQuestion.askedAbout.value)
        OpenedApp.close()
        OpenedApp.open(context, throughTheAlias().putExtra(MainActivity.EXTRA_ASK_TO_STOP, true))
        assertEquals("asked through the alias", file, StopQuestion.askedAbout.value)
    }

    /** Handed the intent while it shows, as the operating system hands a tap to the activity already open (`singleTop`). */
    @Test
    fun theStopQuestionIsAskedThroughTheAliasAloneWhileTheAppShows() {
        val file = recording()
        OpenedApp.open(context, throughTheActivity())
        context.startActivity(
            throughTheActivity().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_ASK_TO_STOP, true),
        )
        Thread.sleep(SETTLE_MS)
        assertNull("asked through the exported activity", StopQuestion.askedAbout.value)
        context.startActivity(
            throughTheAlias().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_ASK_TO_STOP, true),
        )
        await("the question asked through the alias") { StopQuestion.askedAbout.value }
        assertEquals(file, StopQuestion.askedAbout.value)
    }

    /**
     * A resume is taken through the alias alone. The app's look for the stopped recording is held, so that a request
     * taken waits to be acted on, and is seen; nothing is recording, and no recording is named, so nothing could
     * resume.
     */
    @Test
    fun aResumeIsTakenThroughTheAliasAlone() {
        whileTheAppsLookIsHeld {
            OpenedApp.open(context, throughTheActivity().putExtra(MainActivity.EXTRA_RESUME, SEGMENT))
            assertNull("taken through the exported activity", ResumeRequest.asked.value)
            context.startActivity(
                throughTheAlias().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_RESUME, SEGMENT),
            )
            assertEquals("taken through the alias", SEGMENT, await("the request taken") { ResumeRequest.asked.value }.segment)
        }
    }

    /** Runs [block] while the lock every look of the app's for a stopped recording takes is held (see `NoticeResumeTest`). */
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
        const val HOLD_MS = 30_000L

        /** Long enough for an intent handed to the activity to have been read. */
        const val SETTLE_MS = 2_000L

        /** A segment no recording has. */
        const val SEGMENT = "20261212T010000Z-0000"
    }
}
