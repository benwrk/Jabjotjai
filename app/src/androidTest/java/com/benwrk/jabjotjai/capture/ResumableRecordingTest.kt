package com.benwrk.jabjotjai.capture

import android.Manifest
import android.app.ApplicationExitInfo
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.RECORDED_STREAMS
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.recordings.RecordingStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A recording that ended by any way but Stop can be resumed, whatever else fails (decision `0058`). */
@RunWith(AndroidJUnit4::class)
class ResumableRecordingTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sensor: FakeSensor get() = (context.applicationContext as FakeSensorApplication).fakeSensor
    private val rawDirectory = RecordingStorage.rawDirectory(context)

    @Before
    fun startClean() {
        for (permission in listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)
        }
        CaptureRecovery.forget(context) { true }
    }

    @After
    fun stopAnyRecording() {
        rawDirectory.setWritable(true)
        if (Capture.state.value is CaptureState.Running) {
            Capture.stop(context)
            await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        }
        CaptureRecovery.forget(context) { true }
        StoppedNotification.cancel(context)
    }

    /** As One UI's Restricted battery setting does a minute after the app leaves the screen (decision `0047`). */
    @Test
    fun oneWhoseServiceTheOperatingSystemStoppedIsOfferedAndResumesIntoTheSameRecording() {
        val first = startRecording()
        stopService()
        assertEquals(CaptureService.STOP_SERVICE_DESTROYED, endReason(first))

        val found = CaptureRecovery.find(context) as Recovery.Found
        assertEquals(first.nameWithoutExtension, found.unclean.running.segment)
        assertEquals(StopCause.SERVICE_STOPPED, found.unclean.cause)
        val notice = await("a notice that it stopped") { stoppedNotices().singleOrNull() }
        assertEquals(listOf(context.getString(R.string.resume_resume)), notice.actions.orEmpty().map { it.title.toString() })

        Capture.resume(context, found.unclean.running)
        val second = awaitRunning()
        assertEquals(first.nameWithoutExtension, RawReader(second).header()?.continues)
        // Stop leaves nothing to resume, of either segment.
        Capture.stop(context)
        await("the recording to stop") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        assertEquals(Recovery.None, CaptureRecovery.find(context))
    }

    /**
     * As on a full device: the segment it was to continue must not be forgotten for one that was never made,
     * and the notice says that the recording could not be resumed, with Resume. It used to give the earlier
     * stop's why and when again, as though no resume had been tried.
     */
    @Test
    fun oneWhoseResumeCannotMakeItsFileIsStillOffered() {
        val first = startRecording()
        stopService()
        val stopped = (CaptureRecovery.find(context) as Recovery.Found).unclean.running
        StoppedNotification.cancel(context)
        await("the notice of the stop to go") { true.takeIf { stoppedNotices().isEmpty() } }

        val files = rawDirectory.list().orEmpty().toSet()
        assertTrue("the raw directory made read-only", rawDirectory.setWritable(false))
        Capture.resume(context, stopped)
        await("the resume to fail") { Capture.state.value as? CaptureState.Failed }
        rawDirectory.setWritable(true)

        assertEquals(files, rawDirectory.list().orEmpty().toSet())
        assertEquals(first.nameWithoutExtension, CaptureRecovery.find(context).running?.segment)
        val notice = await("the notice of the resume") { stoppedNotices().singleOrNull() }
        assertEquals(context.getString(R.string.stopped_not_resumed_text), notice.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(listOf(context.getString(R.string.resume_resume)), notice.actions.orEmpty().map { it.title.toString() })
    }

    /**
     * A process killed once the capture service has remembered the segment it starts, and before that
     * segment's file holds its first line, leaves the segment remembered before it remembered and offered,
     * as a start whose file cannot be made does, and no file behind (decision `0111`). It used to leave
     * nothing offered, the new segment forgotten as one never made, or, with its file made and still empty,
     * to offer that empty file. Both are tried before either is checked, so each is seen.
     */
    @Test
    fun aRecordingStaysOfferedWhenTheProcessResumingItIsKilledBeforeItsFileHoldsItsFirstLine() {
        val stopped = rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_CRASH)
        val found = listOf(false, true).associateWith { made ->
            val startWallMs = System.currentTimeMillis()
            val segment = SegmentNames.newId(startWallMs)
            val file = SegmentNames.rawFile(rawDirectory, segment)
            // Remembered as the capture service remembers the segment it starts, before its capture thread
            // makes the file.
            RunningCaptureStore.starting(
                context,
                RunningCapture(
                    segment,
                    file,
                    sensor.deviceId,
                    sensor.name,
                    sensor.address,
                    pid = Process.myPid(),
                    capturingWallMs = startWallMs,
                    startUp = StartUp.count(context),
                ),
                continues = stopped,
            )
            // Made and still empty, as RawWriter.create leaves it until the header is written.
            if (made) assertTrue("the file made", file.createNewFile())
            // The process is killed here, and recovery looks.
            CaptureRecovery.find(context).running?.segment to file.exists()
        }
        assertEquals(mapOf(false to (stopped to false), true to (stopped to false)), found)
    }

    /**
     * The operating system re-creates the service seconds after a crash, with no intent; an intent with no
     * action is taken the same way. What stopped must be said then, not once the watchdog's alarm goes off.
     * The stop is one nothing has said, as a crash leaves it: one the service ended, it has said itself.
     * It is a crash straight after another, which is offered (decision `0139`); a first crash, which this
     * test used until then, now resumes by itself.
     */
    @Test
    fun oneThatDoesNotResumeByItselfIsSaidAsSoonAsTheServiceIsCreatedAgain() {
        rememberCrashStraightAfterACrash()
        context.startService(Intent(context, CaptureService::class.java))
        await("a notice that it stopped") { stoppedNotices().singleOrNull() }
        assertFalse("nothing was resumed", Capture.state.value is CaptureState.Running)
    }

    /**
     * Said once by the service the operating system re-created, a stop is not said again: not by the
     * service re-created once more, nor by the watchdog's alarm, which can find the same stop minutes later.
     * Each said it, heard each time. Both are seen, in what they log, to have found the stop said before
     * nothing is taken to have been said again: a wait alone passed as well with neither having run.
     */
    @Test
    fun aStopSaidByTheReCreatedServiceIsNotSaidAgain() {
        // As a crash leaves it: nothing has said it. One straight after another, which is not resumed
        // (decision `0139`), as a first crash, which this test used until then, now is.
        rememberCrashStraightAfterACrash()
        context.startService(Intent(context, CaptureService::class.java))
        await("a notice that it stopped") { stoppedNotices().singleOrNull() }
        // The service posts the notice, then marks the stop said (`CaptureService.resumeAfterRestart`),
        // so the notice can be listed a moment before the mark is saved: on CI's API 36 emulator it was.
        await("the stop to be marked said") { true.takeIf { RunningCaptureStore.load(context)?.stopSaid == true } }

        // As the user's swipe takes it away.
        StoppedNotification.cancel(context)
        await("the notice to go") { true.takeIf { stoppedNotices().isEmpty() } }
        val sinceWallMs = System.currentTimeMillis()
        context.startService(Intent(context, CaptureService::class.java))
        context.sendBroadcast(Intent(context, WatchdogReceiver::class.java))
        await("the service, created again, to find the stop said") { true.takeIf { SAID_ALREADY in logged(SERVICE_TAG, sinceWallMs) } }
        await("the watchdog to find the stop said") { true.takeIf { SAID_ALREADY in logged(WATCHDOG_TAG, sinceWallMs) } }
        // A notice posted by either would still take a moment to be listed.
        SystemClock.sleep(SAID_AGAIN_WAIT_MS)
        assertEquals("said again", emptyList<Notification>(), stoppedNotices())
        assertFalse("nothing was resumed", Capture.state.value is CaptureState.Running)
    }

    /**
     * A stop the capture service said as it ended the recording, here as the operating system stopped its
     * service, is not said again by a start that reaches the service once it has gone: the one the app sends
     * as it comes on screen (decision `0056`), or the operating system creating the service again with no
     * intent. Either said it again, heard. An error's end is said by the same step.
     */
    @Test
    fun aStopTheServiceSaidAsItEndedIsNotSaidAgainByALaterStart() {
        startRecording()
        stopService()
        await("the notice that it stopped") { stoppedNotices().singleOrNull() }
        val starts: List<Pair<String, () -> Unit>> = listOf(
            "as the app comes on screen" to { Capture.appOnScreen(context) },
            "by the operating system with no intent" to { val _ = context.startService(Intent(context, CaptureService::class.java)) },
        )
        for ((how, start) in starts) {
            assertEquals("started $how", emptyList<String>(), whatIsSaid(SERVICE_TAG, SAID_ALREADY, start))
        }
        assertFalse("nothing was resumed", Capture.state.value is CaptureState.Running)
    }

    /**
     * A resume killed once the capture service has remembered its new segment, and before that segment's
     * file holds its first line, is said as one that could not be made, as a resume whose file cannot be
     * made is: by the service the operating system creates again, and then not again by the watchdog the
     * start armed. Where the earlier stop had been said, nothing was said, so the recording seemed to have
     * resumed while nothing recorded; where it had not, its why and when were said again as though new.
     * Both are tried before either is checked, so each is seen.
     */
    @Test
    fun aResumeKilledBeforeItsFileHoldsItsFirstLineIsSaidAsNotResumed() {
        val notResumed = "${context.getString(R.string.stopped_title)}: ${context.getString(R.string.stopped_not_resumed_text)}"
        val said = listOf(true, false).associateWith { stopSaid ->
            val stopped = rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_USER_REQUESTED, startedAgoMs = HOUR_MS)
            // Found, as Main finds it to offer it, and said already, as the watchdog says it, or not.
            assertEquals(stopped, CaptureRecovery.find(context).running?.segment)
            if (stopSaid) CaptureRecovery.stopSaid(context, stopped)
            val startWallMs = System.currentTimeMillis()
            val segment = SegmentNames.newId(startWallMs)
            // Its Resume, remembered as the capture service remembers the segment it starts; the process is
            // then killed before the segment's file is made.
            RunningCaptureStore.starting(
                context,
                RunningCapture(
                    segment,
                    SegmentNames.rawFile(rawDirectory, segment),
                    sensor.deviceId,
                    sensor.name,
                    sensor.address,
                    pid = Process.myPid(),
                    capturingWallMs = startWallMs,
                    startUp = StartUp.count(context),
                ),
                continues = stopped,
            )
            val byService = whatIsSaid(SERVICE_TAG, SAID_ALREADY) { val _ = context.startService(Intent(context, CaptureService::class.java)) }
            val byWatchdog = whatIsSaid(WATCHDOG_TAG, SAID_ALREADY) { context.sendBroadcast(Intent(context, WatchdogReceiver::class.java)) }
            byService to byWatchdog
        }
        assertEquals(mapOf(true to (listOf(notResumed) to emptyList<String>()), false to (listOf(notResumed) to emptyList())), said)
    }

    /**
     * A stop remembered by version 0.12 or earlier, which kept no start-up count, is not said by the boot
     * broadcast that comes as the app is opened after a force-stop, once the app has found it already: the
     * offer to resume says it then. It was taken for a stop new to the start-up, and said, heard, beside the
     * offer. The broadcast is handed to the receiver directly, since only the system may send it.
     */
    @Test
    fun aStopAnEarlierVersionRememberedIsNotSaidByTheBroadcastAfterAForceStopOnceFound() {
        val stopped = rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_USER_REQUESTED)
        // As Main finds it when the app is opened, or the receiver of the update to this version.
        assertEquals(stopped, CaptureRecovery.find(context).running?.segment)
        assertNoticeOfTheBroadcast(said = false)
    }

    /**
     * Where the boot broadcast is the first to find such a stop, as after a restart of the device, it still
     * says it, once: the start-up it has acted on is kept as for any segment.
     */
    @Test
    fun aStopAnEarlierVersionRememberedIsSaidByTheBroadcastThatFindsItFirst() {
        rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_USER_REQUESTED)
        assertNoticeOfTheBroadcast(said = true)
        // Acted on, it is not said by the broadcast again.
        assertNoticeOfTheBroadcast(said = false)
    }

    /** Hands the boot broadcast to its receiver, and checks that it was or was not [said]. */
    private fun assertNoticeOfTheBroadcast(said: Boolean) {
        if (said) {
            StoppedNotification.cancel(context)
            await("no notice") { true.takeIf { stoppedNotices().isEmpty() } }
            BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
            await("a notice that it stopped") { stoppedNotices().singleOrNull() }
        } else {
            assertEquals(emptyList<String>(), whatIsSaid(BOOT_TAG, NOTHING_NEW) { BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED)) })
        }
    }

    /**
     * What is said, with no notice left on the channel first, once [start] has set something looking for a
     * stopped recording: the notices on the channel, each its title and text; or none, once it has logged
     * [foundNothingToSay] under [tag] and a notice posted after all would have been listed. A wait alone
     * would pass as well with nothing having looked.
     */
    private fun whatIsSaid(tag: String, foundNothingToSay: String, start: () -> Unit): List<String> {
        // As the user's swipe takes it away.
        StoppedNotification.cancel(context)
        await("no notice") { true.takeIf { stoppedNotices().isEmpty() } }
        val sinceWallMs = System.currentTimeMillis()
        start()
        val said = await("$tag to say something, or to log \"$foundNothingToSay\"") {
            noticesSaid().takeIf { it.isNotEmpty() || foundNothingToSay in logged(tag, sinceWallMs) }
        }
        if (said.isNotEmpty()) return said
        SystemClock.sleep(SAID_AGAIN_WAIT_MS)
        return noticesSaid()
    }

    /** What the notices that a recording stopped say, each its title and text, as a failure is best read. */
    private fun noticesSaid(): List<String> = stoppedNotices().map {
        "${it.extras.getCharSequence(Notification.EXTRA_TITLE)}: ${it.extras.getCharSequence(Notification.EXTRA_TEXT)}"
    }

    /**
     * A recording in which nothing was recorded goes to the bin as it ends, and is not offered to resume on
     * its way there: a look while it is being moved finds nothing. It was let go to recovery just before the
     * move, so a look then found it and offered it. The move is held up where it writes the bin's note, by a
     * named pipe put there in its place, which nothing opens to read until the look has been made; the
     * thread that moves recordings is seen to be in the move before the look is made, since a look made
     * before the ending reached the move would find nothing either way. That thread is the one Main's list
     * is read and moved on ([RecordingStorage.moves]), no longer the capture thread.
     */
    @Test
    fun aRecordingInWhichNothingWasRecordedIsNotOfferedOnItsWayToTheBin() {
        RECORDED_STREAMS.forEach(sensor::hold)
        val notes = File(context.filesDir, "held-notes").apply { mkdirs() }
        var segment: String? = null
        try {
            Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
            val started = awaitRunning().nameWithoutExtension.also { segment = it }
            // Where the bin puts the recording, named after its first segment (RecordingStorage, RecordingBin).
            val note = File(File(context.filesDir, "bin/$started").apply { mkdirs() }, "deleted.json")
            Os.mkfifo(note.path, OsConstants.S_IRUSR or OsConstants.S_IWUSR)
            val held = File(notes, started)
            try {
                stopServiceWithoutWaiting()
                await("the move of the recording to the bin held up") { true.takeIf { aThreadIsIn("RecordingBin", "delete") } }
                val found = CaptureRecovery.find(context)
                assertFalse("found on its way to the bin: $found", found is Recovery.Found)
            } finally {
                // Moved away, so nothing more opens it there; opened to read, it lets the capture thread write
                // into it and go on, and is kept open until the recording has ended, so nothing writes to it
                // with no reader. The note is lost, which the bin can do without.
                assertTrue("the pipe moved aside", note.renameTo(held))
                val reading = Os.open(held.path, OsConstants.O_RDONLY or OsConstants.O_NONBLOCK, 0)
                try {
                    await("the recording to end") { Capture.state.value.takeIf { it !is CaptureState.Running } }
                } finally {
                    Os.close(reading)
                }
            }
            assertEquals("went to the bin", started, Capture.nothingRecorded.value)
            assertEquals(Recovery.None, CaptureRecovery.find(context))
        } finally {
            RECORDED_STREAMS.forEach(sensor::release)
            Capture.clearNothingRecorded()
            notes.deleteRecursively()
            segment?.let { File(context.filesDir, "bin/$it").deleteRecursively() }
        }
    }

    /**
     * The service takes a wake lock of its own only once it has started, and until then nothing else
     * keeps the device awake for a resume made while it slept.
     */
    @Test
    fun theDeviceIsKeptAwakeFromAskingForTheServiceUntilItHasStarted() {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val held = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("dumpsys power")).bufferedReader()
            .useLines { lines -> lines.filter { "PARTIAL_WAKE_LOCK" in it && "Jabjotjai" in it }.toList() }
        assertTrue("wake locks held: $held", held.any { Capture.START_WAKE_LOCK in it })
        awaitRunning()
    }

    /**
     * The operating system creates the service again seconds after a crash, and the recording resumes by
     * itself, into a segment that continues the one that crashed (decision `0139`). A crash was offered,
     * never resumed, so a crash of a screen at night left the recording stopped until morning.
     */
    @Test
    fun aFirstCrashIsResumedByTheServiceCreatedAgain() {
        val stopped = rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_CRASH)
        context.startService(Intent(context, CaptureService::class.java))
        val resumed = awaitRunning()
        assertEquals(stopped, RawReader(resumed).header()?.continues)
    }

    /**
     * A Stop is remembered before its ending starts, so that a process ended during the ending leaves the
     * recording stopped by the user (decision `0139`). The ending is held where the recording, in which
     * nothing was recorded, waits for the one thread that moves recordings to the bin; the mark is looked
     * for while it waits, as the end of the ending forgets the segment and its mark with it.
     */
    @Test
    fun aStopIsRememberedBeforeItsEndingStarts() {
        RECORDED_STREAMS.forEach(sensor::hold)
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        var segment: String? = null
        try {
            Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
            segment = awaitRunning().nameWithoutExtension
            CoroutineScope(RecordingStorage.moves).launch {
                holding.countDown()
                release.await()
            }
            assertTrue("the mover was never held", holding.await(5, TimeUnit.SECONDS))
            Capture.stop(context)
            await("the stop to be remembered") { true.takeIf { RunningCaptureStore.load(context)?.stopRequested == true } }
            assertTrue("the recording ended before it was looked for", Capture.state.value is CaptureState.Running)
        } finally {
            release.countDown()
            RECORDED_STREAMS.forEach(sensor::release)
        }
        await("the recording to end") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        assertEquals("forgotten with its mark once its ending is done", null, RunningCaptureStore.load(context))
        Capture.clearNothingRecorded()
        File(context.filesDir, "bin/$segment").deleteRecursively()
    }

    /**
     * As a process ended during a Stop's ending leaves it: the segment remembered, marked as stopped by the
     * user, without its `end` record. Here the operating system ended the process to free memory, a stop
     * that otherwise resumes by itself. It is neither resumed nor offered, and is forgotten (decision
     * `0139`); it was resumed, a recording the user had stopped going on by itself.
     */
    @Test
    fun aSegmentWhoseStopWasAskedIsNeitherResumedNorOfferedAfterItsProcessEnded() {
        rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_LOW_MEMORY)
        RunningCaptureStore.stopRequested(context)
        // The service the operating system creates again, as after the process ended, looks first.
        context.startService(Intent(context, CaptureService::class.java))
        await("the service to look, and forget the segment") { true.takeIf { RunningCaptureStore.load(context) == null } }
        assertFalse("resumed", Capture.state.value is CaptureState.Running)
        assertEquals(Recovery.None, CaptureRecovery.find(context))
    }

    /**
     * The service moves a recording in which nothing was recorded to the bin on the one thread that moves
     * recordings, which Main's list reads and moves on, so that a list read while it moves never finds it
     * half moved: the move waits while that thread is busy. It was made on the capture thread, whatever
     * the list was doing.
     */
    @Test
    fun aRecordingWithNothingRecordedWaitsForTheMoverToGoToTheBin() {
        RECORDED_STREAMS.forEach(sensor::hold)
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        var file: File? = null
        try {
            Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
            file = awaitRunning()
            CoroutineScope(RecordingStorage.moves).launch {
                holding.countDown()
                release.await()
            }
            assertTrue("the mover was never held", holding.await(5, TimeUnit.SECONDS))
            Capture.stop(context)
            // Long enough for a move made at once to have been made: it took milliseconds.
            SystemClock.sleep(SAID_AGAIN_WAIT_MS)
            assertTrue("moved while the mover was held", file.exists())
            assertTrue("ended without waiting for the mover", Capture.state.value is CaptureState.Running)
        } finally {
            release.countDown()
            RECORDED_STREAMS.forEach(sensor::release)
        }
        await("the recording to end") { Capture.state.value.takeIf { it !is CaptureState.Running } }
        assertEquals("went to the bin", file.nameWithoutExtension, Capture.nothingRecorded.value)
        assertFalse("still among the recordings", file.exists())
        Capture.clearNothingRecorded()
        File(context.filesDir, "bin/${file.nameWithoutExtension}").deleteRecursively()
    }

    private fun startRecording(): File {
        Capture.start(context, sensor.deviceId, sensor.name, sensor.address)
        val file = awaitRunning()
        // Without a frame, the recording would go to the bin when it ends.
        await("a frame") { file.readLines().firstOrNull { it.startsWith("{\"type\":\"ecg\"") } }
        return file
    }

    private fun awaitRunning(): File = await("the recording to start") { (Capture.state.value as? CaptureState.Running)?.file }

    /** Stops the service without the app's own Stop, as the operating system does to one it finds idle. */
    private fun stopService() {
        stopServiceWithoutWaiting()
        await("the recording to end") { Capture.state.value.takeIf { it !is CaptureState.Running } }
    }

    private fun stopServiceWithoutWaiting() {
        assertTrue("the service was running", context.stopService(Intent(context, CaptureService::class.java)))
    }

    /** Whether any thread is, at this moment, in [method] of the app's class named [simpleName]. */
    private fun aThreadIsIn(simpleName: String, method: String): Boolean = Thread.getAllStackTraces().values
        .any { stack -> stack.any { it.className.substringAfterLast('.') == simpleName && it.methodName.startsWith(method) } }

    /** A segment stopped by a crash straight after one stopped by a crash, as recovery finds it. */
    private fun rememberCrashStraightAfterACrash() {
        val earlier = rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_CRASH, startedAgoMs = 120_000L)
        rememberStoppedSegment(context, sensor, ApplicationExitInfo.REASON_CRASH, continues = earlier)
    }

    private fun endReason(file: File): String? = RawReader(file).lastLines().firstNotNullOfOrNull {
        ((it.decoded as? RawLine.Record)?.record as? EndRecord)?.reason
    }

    /**
     * The app's notices that a recording stopped. A summary the system posts on their channel, from Android
     * 16, for a group it makes of them and the recording's notification, is not one (decision `0105`).
     */
    private fun stoppedNotices(): List<Notification> = context.getSystemService(NotificationManager::class.java).activeNotifications
        .map { it.notification }.filter { it.channelId == StoppedNotification.CHANNEL_ID && it.flags and Notification.FLAG_GROUP_SUMMARY == 0 }

    /**
     * What this process has logged under [tag] since [sinceWallMs], read from logcat's buffer, whose
     * `-T` takes a time as seconds and milliseconds since the epoch.
     */
    private fun logged(tag: String, sinceWallMs: Long): String {
        val since = "${sinceWallMs / 1000}.${(sinceWallMs % 1000).toString().padStart(3, '0')}"
        val command = "logcat -d -T $since --pid=${Process.myPid()} -s $tag:I"
        return ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    }

    /** Waits for [check] to give something, failing after [WAIT_MS] with what was awaited. */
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

        /** How long to wait for a notice that must not come, once what would post it has run, before taking it that none does. */
        const val SAID_AGAIN_WAIT_MS = 3_000L

        /** How long before a resume the recording it resumes began: long enough that its stop is old news. */
        const val HOUR_MS = 3_600_000L

        /** What the capture service and the watchdog's receiver each log on finding a stop already said, under their tags. */
        const val SAID_ALREADY = "the stop found has been said already"
        const val SERVICE_TAG = "CaptureService"
        const val WATCHDOG_TAG = "CaptureWatchdog"

        /** What the boot receiver logs, under its tag, when it finds nothing new to act on. */
        const val NOTHING_NEW = "nothing new stopped before this start-up"
        const val BOOT_TAG = "CaptureBoot"
    }
}
