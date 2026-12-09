package com.benwrk.jabjotjai.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawDecoders
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The capture service works off the main thread, which it shares with the screens: a screen that holds
 * the main thread up, as a frozen one does, holds up nothing the service does, and the service holds up
 * no screen. Each test holds the main thread itself and looks, from its own thread, for what must go on
 * meanwhile, so each fails if that work goes back to the main thread.
 */
@RunWith(AndroidJUnit4::class)
class CaptureOffTheMainThreadTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor

    @Before
    fun grantPermissionsAndWake() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        // The notification counts the recording's length to the second only while the screen is on (decision `0085`).
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
    }

    @After
    fun stopAnyRecording() {
        sensor.disconnectMs = 0L
        // The recording is published as no longer running only once its ending is done. Its end record is not
        // awaited: a recording stopped before anything was recorded in it goes to the bin with its file.
        if (Capture.state.value is CaptureState.Running) {
            Capture.stop(context)
            await("the service to finish") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        }
        // A segment the service did not end by Stop stays remembered, and said, for recovery to offer:
        // left so, it would be offered to every later test.
        CaptureRecovery.forget(context) { true }
        StoppedNotification.cancel(context)
    }

    /**
     * The reader behind [Capture.live], which Main's card, the beep and the notification read, and the
     * notification itself, which counts the recording's length to the second while the screen is on, both
     * go on while the main thread is held.
     */
    @Test
    fun whileTheMainThreadIsHeldTheLiveReadingAndTheNotificationGoOn() {
        val file = startRecording()
        await("heart rate in the file") { records(file).count { it is HrRecord }.takeIf { it >= 2 } }
        await("the notification counting the recording's length") { notificationText()?.takeIf { COUNTED.containsMatchIn(it) } }
        holdingTheMainThread {
            val reading = Capture.live.value
            val text = notificationText()
            await("a reading published while the main thread is held", HELD_LOOK_MS) { Capture.live.value.takeIf { it !== reading } }
            val _ = await("the notification posted again while the main thread is held", HELD_LOOK_MS) { notificationText()?.takeIf { it != text } }
        }
    }

    /**
     * The service destroyed mid-segment, as the operating system may stop it, ends the segment off the main
     * thread: the ending can take as long as the sensor takes to disconnect and its streams to drain, and
     * on the main thread it held up every screen for that long. The file still gets its end, the
     * notification goes, and the recording is published as ended.
     */
    @Test
    fun aServiceDestroyedMidSegmentEndsItWithoutHoldingTheMainThread() {
        val file = startRecording()
        await("heart rate in the file") { records(file).count { it is HrRecord }.takeIf { it >= 1 } }
        sensor.disconnectMs = ENDING_MS
        val watch = MainThreadWatch()
        val longestMs = try {
            assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
            val end = await("the end record") { records(file).lastOrNull() as? EndRecord }
            assertEquals(CaptureService.STOP_SERVICE_DESTROYED, end.reason)
            await("the recording published as ended") { Capture.state.value.takeIf { it !is CaptureState.Running } }
            watch.longestMs().also { Log.i(TAG, watch.summary()) }
        } finally {
            watch.close()
        }
        assertTrue("the main thread was held for $longestMs ms at once while the segment ended", longestMs < ENDING_MS / 2)
        await("the notification gone") { true.takeIf { notificationText() == null } }
    }

    /**
     * A start that comes while a destroyed service's segment is still ending waits for that ending, as it
     * did while the ending held the main thread. Started at once, its segment would be taken for the one
     * ending: what is remembered of it would be marked as ended, and recovery would look at it again while
     * it is captured.
     */
    @Test
    fun aStartWhileADestroyedServiceIsStillEndingItsSegmentWaitsForThatEnding() {
        val first = startRecording()
        await("heart rate in the file") { records(first).count { it is HrRecord }.takeIf { it >= 1 } }
        sensor.disconnectMs = ENDING_MS
        assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val second = await("the next recording") { (Capture.state.value as? CaptureState.Running)?.file?.takeIf { it != first } }
        sensor.disconnectMs = 0L
        val last = records(first).last()
        assertTrue("the first segment had ended before the next began; its last record was $last", last is EndRecord)
        assertEquals(CaptureService.STOP_SERVICE_DESTROYED, (last as EndRecord).reason)
        val remembered = RunningCaptureStore.load(context)
        assertEquals("the segment remembered", second.nameWithoutExtension, remembered?.segment)
        assertEquals("the running segment remembered as ended", null, remembered?.endReason)
        assertEquals("what recovery finds while a segment is captured", Recovery.None, CaptureRecovery.find(context))
    }

    /**
     * Runs [whileHeld] on the test's thread while the main thread is held, as a frozen screen holds it, for
     * at most [HOLD_MS]; fails if the main thread was let go before [whileHeld] had finished.
     */
    private fun holdingTheMainThread(whileHeld: () -> Unit) {
        val held = CountDownLatch(1)
        val letGo = CountDownLatch(1)
        val heldThroughout = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            held.countDown()
            if (letGo.await(HOLD_MS, TimeUnit.MILLISECONDS)) heldThroughout.countDown()
        }
        assertTrue("the main thread was never held", held.await(WAIT_MS, TimeUnit.MILLISECONDS))
        try {
            whileHeld()
        } finally {
            letGo.countDown()
        }
        assertTrue("the main thread was let go after $HOLD_MS ms, before the checks had finished", heldThroughout.await(WAIT_MS, TimeUnit.MILLISECONDS))
    }

    private fun startRecording(): File {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        return await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }
    }

    private fun notificationText(): String? = context.getSystemService(NotificationManager::class.java).activeNotifications
        .firstOrNull { it.notification.channelId == CaptureService.CHANNEL_ID }?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    private fun shell(command: String) {
        val _ = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    /** The file's records as written so far; a last line still being written is left out. */
    private fun records(file: File): List<RawRecord> {
        if (!file.isFile) return emptyList()
        val lines = file.readLines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val decode = RawDecoders.forHeaderLine(lines.first(), file)
        return lines.mapNotNull { (decode(it) as? RawLine.Record)?.record }
    }

    /** Waits for [found] to give something, failing after [waitMs] with what was awaited. */
    private fun <T : Any> await(what: String, waitMs: Long = WAIT_MS, found: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + waitMs
        while (true) {
            found()?.let { return it }
            if (SystemClock.elapsedRealtime() > deadline) fail("waited $waitMs ms for $what")
            SystemClock.sleep(POLL_MS)
        }
    }

    private companion object {
        const val TAG = "CaptureOffTheMainThread"
        const val WAIT_MS = 20_000L
        const val POLL_MS = 100L

        /** How long the fake sensor takes to disconnect, which draws a segment's ending out as much. */
        const val ENDING_MS = 3_000L

        /**
         * The longest the main thread is held: under the 5 s an input event may wait before the app is
         * declared not responding (developer.android.com/topic/performance/vitals/anr, read 2026-11-30).
         */
        const val HOLD_MS = 4_500L

        /** How long each look made while the main thread is held waits: two of them fit in [HOLD_MS]. */
        const val HELD_LOOK_MS = 2_000L

        /** The recording's length as the notification counts it while the screen is on, to the second. */
        val COUNTED = Regex("""^(\d+m )?\d+s · """)
    }
}
