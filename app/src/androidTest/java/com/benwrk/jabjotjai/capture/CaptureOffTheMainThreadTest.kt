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
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HrRecord
import com.benwrk.jabjotjai.raw.RawDecoders
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawRecord
import com.benwrk.jabjotjai.recordings.RecordingStorage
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
     * on the main thread it held up every screen for that long. The main thread waits for it a short while
     * only, while the operating system still keeps the process as one executing a service (decision
     * `0119`). The file still gets its end, the notification goes, and the recording is published as ended.
     */
    @Test
    fun aServiceDestroyedMidSegmentEndsItWithoutHoldingTheMainThread() {
        val file = startRecording()
        await("heart rate in the file") { records(file).count { it is HrRecord }.takeIf { it >= 1 } }
        sensor.disconnectMs = ENDING_MS
        val watch = MainThreadWatch()
        val (stop, longestMs) = try {
            assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
            val end = await("the end record") { records(file).lastOrNull() as? EndRecord }
            assertEquals(CaptureService.STOP_SERVICE_DESTROYED, end.reason)
            await("the recording published as ended") { Capture.state.value.takeIf { it !is CaptureState.Running } }
            Log.i(TAG, watch.summary())
            // Seen, so that a watch that saw nothing, and so held nothing, cannot pass.
            val stop = watch.handled().lastOrNull { it.what == STOP_SERVICE }
                ?: throw AssertionError("the service's stop never reached the main thread: ${watch.summary()}")
            stop to watch.longestMs()
        } finally {
            watch.close()
        }
        val stopMs = stop.ns / 1_000_000
        assertTrue("the service's stop held the main thread $stopMs ms while the segment ended", stopMs < ENDING_WAIT_MS + WAIT_SLACK_MS)
        // Nor did any other message, as the ending moved back onto the main thread in a later step would.
        assertTrue("the main thread was held for $longestMs ms at once while the segment ended", longestMs < ENDING_MS / 2)
        await("the notification gone") { true.takeIf { notificationText() == null } }
    }

    /**
     * An ending that is not held up is over before the service's stop lets go of the main thread, while the
     * operating system still keeps the process as one executing a service: once it has let go, a process
     * with nothing on screen may be cached and its wake lock disabled, and the device may sleep part-way
     * through the ending (decision `0119`).
     */
    @Test
    fun aQuickEndingIsOverBeforeTheServicesStopLetsGoOfTheMainThread() {
        val file = startRecording()
        await("heart rate in the file") { records(file).count { it is HrRecord }.takeIf { it >= 1 } }
        val watch = MainThreadWatch()
        val (end, stop) = try {
            assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
            val end = await("the end record") { records(file).lastOrNull() as? EndRecord }
            await("the recording published as ended") { Capture.state.value.takeIf { it !is CaptureState.Running } }
            end to
                (
                    watch.handled().lastOrNull { it.what == STOP_SERVICE }
                        ?: throw AssertionError("the service's stop never reached the main thread: ${watch.summary()}")
                    )
        } finally {
            watch.close()
        }
        assertEquals(CaptureService.STOP_SERVICE_DESTROYED, end.reason)
        val letGoNs = stop.startedNs + stop.ns
        assertTrue("the end record came ${(end.monoNs - letGoNs) / 1_000_000} ms after the stop let go of the main thread", end.monoNs <= letGoNs)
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
     * A service destroyed while its start waits for an earlier ending leaves that ending to be waited for: a
     * start after it waits for the first ending too, not only for the second service's, which has nothing
     * to end.
     */
    @Test
    fun aStartAfterAServiceDestroyedWhileWaitingStillWaitsForTheFirstEnding() {
        val first = startRecording()
        await("heart rate in the file") { records(first).count { it is HrRecord }.takeIf { it >= 1 } }
        sensor.disconnectMs = ENDING_MS
        assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
        startAndDestroyWhileItWaits()
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val second = await("the next recording") { (Capture.state.value as? CaptureState.Running)?.file?.takeIf { it != first } }
        sensor.disconnectMs = 0L
        val last = records(first).last()
        assertTrue("the first segment had ended before $second began; its last record was $last", last is EndRecord)
    }

    /**
     * A start that waits for an earlier ending is in the foreground meanwhile, saying the recording is
     * starting, as the operating system requires of it; destroyed before it runs, it is said not to have
     * gone ahead, rather than dropped without a word.
     */
    @Test
    fun aStartDestroyedWhileItWaitsIsSaidNotToHaveGoneAhead() {
        val first = startRecording()
        await("heart rate in the file") { records(first).count { it is HrRecord }.takeIf { it >= 1 } }
        sensor.disconnectMs = ENDING_MS
        assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
        startAndDestroyWhileItWaits()
        val failed = await("the start said not to have gone ahead") { Capture.state.value as? CaptureState.Failed }
        sensor.disconnectMs = 0L
        assertEquals(context.getString(R.string.capture_failed_not_started), failed.message)
        assertTrue("the first segment ended", records(first).last() is EndRecord)
    }

    /**
     * A service destroyed before it began has no segment to end, so its stop does not hold the main thread
     * for the wait a segment's ending is given. Its ending first waits for the earlier one, whose last step
     * needs the main thread: such a wait could only run out, holding every screen for the whole of it.
     */
    @Test
    fun aServiceDestroyedBeforeItBeganDoesNotHoldTheMainThread() {
        val first = startRecording()
        await("heart rate in the file") { records(first).count { it is HrRecord }.takeIf { it >= 1 } }
        sensor.disconnectMs = ENDING_MS
        assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
        startWhileItWaits()
        val watch = MainThreadWatch()
        val stop = try {
            assertTrue("the waiting service was running", context.stopService(Intent(context, CaptureService::class.java)))
            // Said only once the first segment's ending is over, which is when the destroyed service's ending is.
            await("the start said not to have gone ahead") { Capture.state.value as? CaptureState.Failed }
            Log.i(TAG, watch.summary())
            watch.handled().lastOrNull { it.what == STOP_SERVICE }
                ?: throw AssertionError("the service's stop never reached the main thread: ${watch.summary()}")
        } finally {
            watch.close()
        }
        sensor.disconnectMs = 0L
        assertTrue("the first segment ended", records(first).last() is EndRecord)
        // A wait, which the earlier ending could not cut short while it held the main thread, would have run
        // its whole length, so anything shorter leaves room for a slow emulator.
        val stopMs = stop.ns / 1_000_000
        assertTrue("the stop of a service that never began held the main thread $stopMs ms", stopMs < ENDING_WAIT_MS)
    }

    /**
     * A Stop and then a start, both asked while a destroyed service's segment is still ending, as when Stop
     * is tapped then Resume on the notice that the recording stopped before that ending is over: the Stop
     * finds nothing running, and the start goes ahead as asked. Had the Stop stopped the service outright,
     * the start would begin its segment in a service about to be destroyed, which ends it at once as the
     * operating system's doing.
     */
    @Test
    fun aStopAndThenAStartWaitingForAnEndingLeaveTheNewRecordingRunning() {
        val first = startRecording()
        await("heart rate in the file") { records(first).count { it is HrRecord }.takeIf { it >= 1 } }
        sensor.disconnectMs = ENDING_MS
        assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
        val before = rawFiles()
        Capture.stop(context)
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val second = await("the next recording's file") { (rawFiles() - before).singleOrNull() }
        sensor.disconnectMs = 0L
        val outcome = await("the next recording to record heart rate, or to end") {
            val records = records(second)
            when {
                // A recording that ends with nothing recorded goes to the bin with its file.
                !second.isFile -> "ended, its file gone to the bin"
                records.any { it is EndRecord } -> "ended: ${records.last { it is EndRecord }}"
                records.count { it is HrRecord } >= 2 -> RUNNING
                else -> null
            }
        }
        assertEquals("the next recording", RUNNING, outcome)
        assertEquals("the recording published as running", second, (Capture.state.value as? CaptureState.Running)?.file)
    }

    /**
     * Starts the service while a destroyed one's segment is ending, waits until the start, waiting for that
     * ending, has put the service in the foreground, and destroys it then.
     */
    private fun startAndDestroyWhileItWaits() {
        startWhileItWaits()
        assertTrue("the waiting service was running", context.stopService(Intent(context, CaptureService::class.java)))
    }

    /**
     * Starts the service while a destroyed one's segment is ending, and waits until the start, waiting for
     * that ending, has put the service in the foreground.
     */
    private fun startWhileItWaits() {
        val starting = NotificationContent.STARTING.words(context).text
        // The destroyed service's notification first goes, so that it, saying the same while the recording
        // was starting, is not taken for this one's: a service stopped before it is in the foreground has
        // the app crashed by the operating system.
        await("the destroyed service's notification gone") { true.takeIf { notificationText() == null } }
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        await("the waiting start in the foreground, saying it is starting") { notificationText()?.takeIf { it == starting } }
    }

    /** The raw files there are now. */
    private fun rawFiles(): Set<File> = RecordingStorage.rawDirectory(context).listFiles().orEmpty().filter(RawFiles::isRawFile).toSet()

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

        /** How long the service's stop waits on the main thread for the ending (`CaptureService.ENDING_WAIT_MS`). */
        const val ENDING_WAIT_MS = 500L

        /** What the main thread may take of the service's stop beyond that wait, on a slow emulator. */
        const val WAIT_SLACK_MS = 1_000L

        /** The service's stop as the main thread handles it: `ActivityThread.H`'s STOP_SERVICE, 116 (SDK 37 source). */
        const val STOP_SERVICE = "ActivityThread.H 116"

        /**
         * The longest the main thread is held: under the 5 s an input event may wait before the app is
         * declared not responding (developer.android.com/topic/performance/vitals/anr, read 2026-11-30).
         */
        const val HOLD_MS = 4_500L

        /** How long each look made while the main thread is held waits: two of them fit in [HOLD_MS]. */
        const val HELD_LOOK_MS = 2_000L

        /** The recording's length as the notification counts it while the screen is on, to the second. */
        val COUNTED = Regex("""^(\d+m )?\d+s · """)

        /** What a recording still running after it has recorded heart rate is said to be. */
        const val RUNNING = "running"
    }
}
