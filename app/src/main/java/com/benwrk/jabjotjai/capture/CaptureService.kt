package com.benwrk.jabjotjai.capture

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.benwrk.jabjotjai.BuildConfig
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.CaptureTimeline
import com.benwrk.jabjotjai.monitor.DisplaySettingsStore
import com.benwrk.jabjotjai.monitor.EarlierDropouts
import com.benwrk.jabjotjai.monitor.EarlierTrends
import com.benwrk.jabjotjai.monitor.MonitorModel
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.RunningSegmentReader
import com.benwrk.jabjotjai.monitor.TrendSnapshot
import com.benwrk.jabjotjai.monitor.earlierDropouts
import com.benwrk.jabjotjai.monitor.malformedLineLogger
import com.benwrk.jabjotjai.monitor.readEarlierTrends
import com.benwrk.jabjotjai.raw.AppBuild
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.RawWriter
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.DropoutCounts
import com.benwrk.jabjotjai.recordings.Dropouts
import com.benwrk.jabjotjai.recordings.RecordingIndex
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.recordings.StartUpCounts
import com.benwrk.jabjotjai.recordings.UnwrittenEnds
import com.benwrk.jabjotjai.recordings.nothingRecorded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.milliseconds

/**
 * Captures one segment of a recording in the foreground, independent of any screen: it connects
 * to the sensor, writes the raw file, and keeps the CPU awake while it does. Type
 * `connectedDevice`, whose runtime prerequisite is a granted Bluetooth permission
 * (developer.android.com/develop/background-work/services/fgs/service-types, read 2026-11-27).
 */
class CaptureService : Service() {

    /** The capture thread: every call on the segment and on the SDK runs here, in order. */
    private val captureExecutor = Executors.newSingleThreadExecutor { Thread(it, "jabjotjai-capture") }
    private val captureDispatcher = captureExecutor.asCoroutineDispatcher()
    private val scope = CoroutineScope(
        SupervisorJob() + captureDispatcher + CoroutineExceptionHandler { _, error -> fail(error) },
    )

    /**
     * The intake thread: takes the streams' frames from the SDK and stamps them, and nothing else,
     * so that a write keeping the capture thread waiting cannot back up into the SDK, which drops
     * frames it cannot hand on (see [PolarH10Link]).
     */
    private val intakeExecutor = Executors.newSingleThreadExecutor { Thread(it, "jabjotjai-intake") }
    private val intakeDispatcher = intakeExecutor.asCoroutineDispatcher()

    /**
     * The live thread: everything that follows the recording rather than making it, the reader behind
     * [Capture.live], the notification and the notices that nothing is received. Off the main thread, so
     * a screen that holds the main thread up holds none of it up, and none of it holds up a screen. The
     * beat beep is the app's, not the service's, and follows [Capture.live]
     * ([com.benwrk.jabjotjai.monitor.BeatBeep], decision `0096`).
     */
    private val liveExecutor = Executors.newSingleThreadExecutor { Thread(it, "jabjotjai-live") }
    private val liveDispatcher = liveExecutor.asCoroutineDispatcher()

    /**
     * What runs on the live thread. Separate from [scope] because a failure here must not end the
     * recording: it is logged, and the rest carries on. [stopFollowing] cancels it on that one thread
     * before the notification is taken down, so a late update cannot put it back.
     */
    private val liveScope = CoroutineScope(
        SupervisorJob() + liveDispatcher + CoroutineExceptionHandler { _, error -> Log.e(TAG, "live reading failed", error) },
    )

    // Set only on the main thread, and read on the live thread too, before the notification is posted.
    @Volatile
    private var running = false

    // Touched only on the main thread.

    /**
     * Whether this service has begun a segment. One that has stops itself once the segment has ended, and,
     * destroyed, waits a while for its ending ([onDestroy]).
     */
    private var begun = false

    /** Whether a Stop is under way: from when it is asked for until the segment has ended. */
    private var stopping = false
    private var wakeLock: PowerManager.WakeLock? = null

    /**
     * Whether the operating system has destroyed this service: a command still waiting is then not run, and
     * a start among them is said not to have gone ahead ([onDestroy]).
     */
    private var destroyed = false

    /** One command the service was started with, as [onStartCommand] was given it. */
    private class Command(val intent: Intent?, val startId: Int)

    /** Commands that came while a segment of a service destroyed before this one was still ending, in the order they came. */
    private val waiting = ArrayDeque<Command>()
    private val main = Handler(Looper.getMainLooper())

    /**
     * When the recording started, as Main's card counts it: its first segment's start. Null until known.
     * Set on the live thread, and cleared on the main thread once that has stopped following the recording.
     */
    @Volatile
    private var recordingStartWallMs: Long? = null

    /**
     * Whether this service holds [CaptureRecovery] off the segment it is capturing: set on the main
     * thread when a segment starts, and taken on the capture thread as its ending begins, which lets
     * recovery go once the segment has ended.
     */
    private val holdingRecovery = AtomicBoolean(false)

    /**
     * How the segment ended, set on the capture thread once it has, and published on the main thread
     * only once the service has stopped itself ([finish]) or been destroyed ([onDestroy]). A start made
     * as the ending is seen, published any sooner, reached this service as it was stopping: its stopping
     * then took that start down with it, and the operating system crashed the app for a service started
     * in the foreground that never got there ("Bringing down service while still waiting for start
     * foreground", then ForegroundServiceDidNotStartInTimeException, on CI's API 36 emulator on
     * 2026-12-09); or the start ran first, and the stopping cut its segment off unended, the app still
     * saying it recorded (API 36 and 37 emulators, 2026-12-09). [stopSelf] waits for the system's answer
     * (`Service.stopSelfResult` returns it, SDK 37.0 source, read 2026-12-09), and a start made once it
     * has returned reached a service of its own in every run of the test that tries this, where before it
     * reached this one (two services started in the system's log against one, API 36 and 37 emulators,
     * 2026-12-09). That the system always does so is not documented.
     */
    private val ended = AtomicReference<CaptureState?>(null)

    // Touched only on the capture thread.

    /** The segment the one being started or captured continues, if it resumes a recording. */
    private var continues: String? = null
    private var file: File? = null
    private var segment: SegmentCapture? = null
    private var link: PolarH10Link? = null
    private var ending: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A segment of a service destroyed before this one may still be ending, on its own capture thread
        // ([onDestroy]). What is asked of this one waits for that, in the order asked, as it did while the
        // ending held the main thread: a start before it, or a look for a stop to resume, would find
        // recovery held off, or what is remembered half rewritten, by the segment still ending.
        val earlier = endingInProcess?.takeIf { it.isActive }
        when {
            waiting.isNotEmpty() -> waiting += Command(intent, startId)
            earlier != null -> {
                waiting += Command(intent, startId)
                earlier.invokeOnCompletion { main.post { runWaiting() } }
            }
            else -> handle(intent, startId)
        }
        // A start that waits is put in the foreground at once, saying it is starting, as the operating system
        // requires of a service started with startForegroundService however long it waits: one not in the
        // foreground when it is stopped or its time runs out crashes the app (see [ended]).
        if (intent?.action == ACTION_START && waiting.isNotEmpty()) enterForegroundStarting()
        // Re-created if its process is killed while it is started (Service.START_STICKY).
        return START_STICKY
    }

    /** Runs the commands that waited for an earlier ending, in the order they came, unless destroyed meanwhile. */
    private fun runWaiting() {
        while (!destroyed && waiting.isNotEmpty()) {
            val command = waiting.removeFirst()
            handle(command.intent, command.startId)
        }
    }

    /**
     * Puts the service in the foreground saying it is starting, for a start that waits. Not done without the
     * permissions it needs, as starting as a connected device without them throws; [start] says so when the
     * start runs. A refusal is left for [start] to meet in turn.
     */
    private fun enterForegroundStarting() {
        if (!CapturePermissions.REQUIRED.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) return
        DisplaySettingsStore.init(this)
        try {
            startForeground(
                NOTIFICATION_ID,
                notification(NotificationContent.STARTING.words(this), DisplaySettingsStore.settings.value.beep),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (e: IllegalStateException) {
            Log.w(TAG, "could not start in the foreground while waiting for an earlier ending", e)
        }
    }

    private fun handle(intent: Intent?, startId: Int) {
        when (intent?.action) {
            ACTION_START -> start(
                sensorId = requireNotNull(intent.getStringExtra(EXTRA_SENSOR_ID)),
                sensorName = requireNotNull(intent.getStringExtra(EXTRA_SENSOR_NAME)),
                sensorAddress = requireNotNull(intent.getStringExtra(EXTRA_SENSOR_ADDRESS)),
                continues = intent.getStringExtra(EXTRA_CONTINUES),
                resumedNotice = intent.getStringExtra(EXTRA_RESUMED_NOTICE),
            )

            ACTION_STOP -> stop(STOP_BY_USER, startId)
            // A null intent is the operating system re-creating the service after killing its
            // process (START_STICKY, below): resume if nobody chose that stop (decision 0013).
            //
            // ON_SCREEN asks a running service for nothing: the start itself was the point
            // ([Capture.appOnScreen]). One still on its way when the process is killed comes in the
            // null intent's place, which is sent only "if there are not any pending start commands to
            // be delivered to the service" (Service.START_STICKY, developer.android.com/reference/
            // android/app/Service, read 2026-12-05), so it resumes the recording too. A service ending
            // its segment is left to finish: stopped here, its notification would go while the segment is
            // still ending ([onDestroy]).
            null, ACTION_ON_SCREEN -> if (!begun) resumeAfterRestart(startId)
            else -> if (!running) stopSelf(startId)
        }
    }

    /**
     * Does at once what the watchdog would do once its alarm went off, 4 minutes later or more: resumes a
     * stop that resumes by itself, and says any other, or one it could not resume. A stop the watchdog
     * has said already is not said again; resumed, it is said to have resumed, as the watchdog's own
     * resumes are, where its notice used to go without a word.
     */
    private fun resumeAfterRestart(startId: Int) {
        when (val action = WatchdogAction.of(CaptureRecovery.find(this), mayStart = true)) {
            WatchdogAction.None -> Unit
            // Worded as the watchdog logs it, so that either finding a stop said can be told apart from
            // its never having looked.
            WatchdogAction.Said -> Log.i(TAG, "the stop found has been said already")
            is WatchdogAction.Resume -> {
                val previous = action.unclean.running
                // A start that does not go ahead with a notice to give says the recording could not be
                // resumed instead (see [start]).
                val notice = if (action.stopSaid) StoppedNotification.resumedText(this, action.unclean) else null
                start(previous.sensorId, previous.sensorName, previous.sensorAddress, continues = previous.segment, resumedNotice = notice)
                if (running) return
                if (notice == null) {
                    StoppedNotification.stopped(this, action.unclean)
                    CaptureRecovery.stopSaid(this, previous.segment)
                }
            }
            is WatchdogAction.Notify -> {
                StoppedNotification.stopped(this, action.unclean)
                CaptureRecovery.stopSaid(this, action.unclean.running.segment)
            }
            is WatchdogAction.NotifyUnknown -> {
                StoppedNotification.unknown(this)
                CaptureRecovery.stopSaid(this, action.segment)
            }
            is WatchdogAction.NotResumed -> {
                StoppedNotification.couldNotResume(this, action.segment)
                CaptureRecovery.stopSaid(this, action.segment)
            }
        }
        // Said, so the watchdog need not say it again.
        Watchdog.disarm(this)
        stopSelf(startId)
    }

    /**
     * @param continues the segment this one continues, if it resumes a recording
     * @param resumedNotice what to say once the segment has started, for a resume the watchdog or
     *   the boot receiver made (decision `0045`); if the start does not go ahead, the notice says the
     *   recording could not be resumed instead
     */
    private fun start(sensorId: String, sensorName: String, sensorAddress: String, continues: String? = null, resumedNotice: String? = null) {
        if (running) return
        // Without Bluetooth, starting in the foreground as a connected device throws a
        // SecurityException, which crashed the app on the test phone on 2026-12-01. Capture.start
        // and Capture.resume refuse first; this covers the operating system re-creating the service
        // to resume a recording once the app no longer has it. The segment stays remembered, so the
        // app offers to resume it, and Resume asks for Bluetooth.
        val missing = CapturePermissions.REQUIRED.filterNot { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            Log.w(TAG, "cannot start without $missing")
            Capture.publish(CaptureState.Failed(getString(R.string.capture_failed_no_bluetooth)))
            if (resumedNotice != null && continues != null) StoppedNotification.couldNotResume(this, continues)
            stopSelf()
            return
        }
        running = true
        begun = true
        // Until this segment has ended, recovery must not take it, or the one it continues, for a
        // segment the app did not end.
        holdingRecovery.set(true)
        CaptureRecovery.hold()
        DisplaySettingsStore.init(this)
        val clock = SystemDeviceClock
        val start = clock.stamp()
        retireOldChannel()
        // So that the settings show the notices' channel before the first notice comes (decision `0123`).
        StoppedNotification.createChannel(this)
        try {
            startForeground(
                NOTIFICATION_ID,
                notification(NotificationContent.STARTING.words(this), DisplaySettingsStore.settings.value.beep),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (e: IllegalStateException) {
            // The operating system refused to start it in the foreground from the background,
            // which battery optimisation may cause. The segment stays remembered, so the app offers
            // to resume the recording when next opened (decision 0013).
            Log.w(TAG, "could not start in the foreground", e)
            running = false
            if (holdingRecovery.getAndSet(false)) CaptureRecovery.release()
            if (resumedNotice != null && continues != null) StoppedNotification.couldNotResume(this, continues)
            stopSelf()
            return
        }
        // Keeps the CPU awake for as long as the segment is captured: taken with a timeout and
        // renewed by the capture loop below, so that if anything ever failed to release it, it would
        // lapse by itself within WAKE_LOCK_TIMEOUT_MS. Not reference-counted, so each renewal
        // replaces the pending timeout instead of adding a count
        // (`PowerManager.WakeLock.acquireLocked` removes the pending release when not
        // reference-counted, SDK 37 source, read 2026-11-28).
        val lock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Jabjotjai:capture")
            .apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        wakeLock = lock

        val api = sensorApi
        val segmentId = SegmentNames.newId(start.wallMs)
        val file = SegmentNames.rawFile(RecordingStorage.rawDirectory(this), segmentId)
        val header = header(segmentId, start, Sensor(id = sensorId, name = sensorName, address = sensorAddress), continues)
        // Read once, so that what is remembered of the segment and the count kept for it name the same start-up.
        val startUp = StartUp.count(this)
        // Kept apart from what is remembered, which the next resume replaces, for the battery suggestion
        // and the offer to resume to tell a restart by (decision `0120`).
        startUp?.let { StartUpCounts.started(this, segmentId, it) }
        // Remembered before its file is made, with the segment remembered until now kept beside it, so
        // that whether its process is killed or its file cannot be made before the header is written,
        // recovery remembers that one again, such as the stopped segment this one was to continue, and
        // offers it (decision `0111`).
        RunningCaptureStore.starting(
            this,
            RunningCapture(
                segmentId,
                file,
                sensorId,
                sensorName,
                sensorAddress,
                pid = Process.myPid(),
                capturingWallMs = start.wallMs,
                startUp = startUp,
            ),
            continues = continues,
        )
        // Kept ahead while this segment is captured, moved on by the capture loop below, so that its
        // stopping with nothing of the app left to notice is noticed (decision `0044`).
        Watchdog.arm(this)

        scope.launch {
            this@CaptureService.continues = continues
            // A file that cannot be made, or whose header cannot be written, fails the start (see [fail]),
            // and the look its ending makes, to say how it ended, remembers again what was remembered before.
            val newSegment = SegmentCapture.startIn(file, header) { RawWriter.create(it, clock::monoNs) }
            // The file exists from here on, which a tail needs.
            liveScope.launch { readLive(file) }
            liveScope.launch { recordingStartWallMs = startOfRecording(file, header) }
            liveScope.launch { keepNotificationCurrent() }
            liveScope.launch { sayWhenNothingIsReceived() }
            this@CaptureService.file = file
            segment = newSegment
            link = PolarH10Link(api, sensorId, sensorAddress, newSegment, clock, scope, intakeDispatcher).also { it.connect() }
            Capture.publish(CaptureState.Running(file, sensorId, sensorName))
            // Started: a notice of an earlier stop goes, or, for a resume the watchdog or the boot
            // receiver made, says it resumed, now that it has (decision `0045`).
            if (resumedNotice != null) StoppedNotification.resumed(this@CaptureService, resumedNotice) else StoppedNotification.cancel(this@CaptureService)
            var sinceRenewalMs = 0L
            var sinceWatchdogMs = 0L
            var sinceWriteTimesMs = 0L
            while (isActive && !newSegment.closed) {
                delay(SYNC_TICK_MS.milliseconds)
                newSegment.syncIfDue()
                // On the capture thread, as every write to the segment is.
                link?.checkSilence(clock.stamp())
                sinceWriteTimesMs += SYNC_TICK_MS
                if (sinceWriteTimesMs >= WRITE_TIMES_EVERY_MS) {
                    logWriteTimes(newSegment, file)
                    sinceWriteTimesMs = 0L
                }
                sinceRenewalMs += SYNC_TICK_MS
                // Renewed only until the segment starts ending, so it cannot be taken again after
                // the ending has released it.
                if (sinceRenewalMs >= WAKE_LOCK_RENEW_MS && ending == null) {
                    lock.acquire(WAKE_LOCK_TIMEOUT_MS)
                    sinceRenewalMs = 0L
                }
                // Moved on here, with the segment, under the same rule: never after it has started
                // ending, which cancels it.
                sinceWatchdogMs += SYNC_TICK_MS
                if (sinceWatchdogMs >= Watchdog.MOVE_EVERY_MS && ending == null) {
                    // First, since it needs no other process: arming waits for the system process, which
                    // can hang for a minute before it is restarted.
                    RunningCaptureStore.stillCapturing(this@CaptureService, clock.wallMs())
                    Watchdog.arm(this@CaptureService)
                    sinceWatchdogMs = 0L
                }
            }
        }
    }

    // The reason written into the end record is named where each stop is handled, though Stop is
    // the only caller today, which the IDE's SameParameterValue reports.
    @Suppress("SameParameterValue")
    private fun stop(reason: String, startId: Int) {
        // A second Stop leaves the first to finish, which stops the service. Stopped here, the service
        // would be destroyed, its notification gone while the segment is still ending ([onDestroy]).
        if (stopping) return
        if (!running) {
            // Only if nothing has been asked of the service since this Stop: "Stop the service if the most
            // recent time it was started was startId" (`Service.stopSelfResult`, developer.android.com/
            // reference/android/app/Service, read 2026-12-11). A start asked after it, both having waited for
            // an earlier ending ([onStartCommand]), would otherwise begin its segment in a service already
            // stopped, which the operating system then destroys, ending the new recording at once as
            // `service_destroyed`.
            stopSelf(startId)
            return
        }
        running = false
        stopping = true
        // Remembered before the ending starts, so that a process ended during it leaves the segment stopped
        // by the user, never resumed or offered; and the watchdog disarmed, so that it does not look while the
        // segment ends (decision `0139`).
        RunningCaptureStore.stopRequested(this)
        Watchdog.disarm(this)
        scope.launch {
            endCapture(reason)
            stopFollowing()
            withContext(Dispatchers.Main) { finish() }
        }
    }

    /**
     * Runs on the capture thread. Ends the segment once: a stop, a failure or the service being
     * destroyed while an ending is under way waits for that ending rather than starting another or
     * cutting it short.
     *
     * @param failure why capturing failed, if it did, which is published as [CaptureState.Failed]
     */
    private suspend fun endCapture(reason: String, failure: String? = null) {
        ending?.let {
            it.join()
            return
        }
        val done = Job().also { ending = it }
        try {
            endOnce(reason, failure)
        } finally {
            done.complete()
        }
    }

    private suspend fun endOnce(reason: String, failure: String?) {
        val currentLink = link
        val currentSegment = segment
        val currentFile = file
        link = null
        segment = null
        file = null
        // Whether this service began a segment: one that did not has nothing of its own to end, and publishes
        // nothing, which would put over a start's own failure.
        val holding = holdingRecovery.getAndSet(false)
        // Not published before the steps below are done, so the screen that replaces the monitor, which looks
        // for a segment to recover and lists the recordings, finds this one already ended; and not yet, but
        // once the service has stopped itself (see [ended]).
        publishEnd(failure, publish = { if (holding) ended.set(it) }) { outcome ->
            try {
                if (currentLink != null) {
                    currentLink.stop(reason)
                } else if (currentSegment != null && !currentSegment.closed) {
                    currentSegment.end(SystemDeviceClock.stamp(), reason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "could not end the segment", e)
                outcome.problem = outcome.problem ?: e.message ?: e.toString()
            } finally {
                // What the capture loop's last line did not cover, the closing sync among it.
                if (currentSegment != null && currentFile != null) logWriteTimes(currentSegment, currentFile)
                if (holding) {
                    val written = currentSegment?.ended == true
                    try {
                        // While recovery is still held off it: a recording on its way to the bin, released first,
                        // could be found by a look meanwhile and offered to resume.
                        // On the one thread that moves recordings, which Main's list is read and moved on too, so
                        // that a list is never read while this one is half moved.
                        if (written && currentFile != null) withContext(RecordingStorage.moves) { binIfNothingRecorded(currentFile) }
                    } finally {
                        when {
                            written && reason == STOP_BY_USER -> CaptureRecovery.stopped(this)
                            currentSegment != null && reason != STOP_BY_USER -> CaptureRecovery.ended(this, reason)
                            // A segment Stop could not end stays remembered, for recovery to note and offer.
                            currentSegment != null -> CaptureRecovery.stopUnwritten(this)
                            // A start that failed has nothing of its own to remember.
                            else -> CaptureRecovery.release()
                        }
                    }
                    // An end this process saw, Stop's or the app's own, is never put down to battery
                    // optimisation, so the count kept for that (decision `0120`) goes. One Stop could not write
                    // stays, for recovery to note.
                    if (currentFile != null && (written || reason != STOP_BY_USER)) StartUpCounts.forget(this, listOf(currentFile.nameWithoutExtension))
                    // Why, beside the segment, for the recording's row and any reader of the files (decision `0140`).
                    if (!written && currentFile != null && reason != STOP_BY_USER) UnwrittenEnds.save(this, currentFile, reason, currentSegment?.endedAt)
                    // This process saw the ending, so the watchdog need not; any end but Stop is said
                    // here, as the watchdog would say it, a start that failed before its segment was made
                    // among them (decision `0045`).
                    Watchdog.disarm(this)
                    if (reason != STOP_BY_USER) {
                        val notice = EndedNotice.of(CaptureRecovery.find(this), startFailed = currentSegment == null, continues)
                        StoppedNotification.ended(this, reason, notice)
                        // Marked said, as the watchdog and the re-created service mark what they say, so that a
                        // later start that finds the service gone, the app's on coming on screen or the
                        // operating system's creating it again, does not say it again (decision `0045`).
                        notice.resume?.let { CaptureRecovery.stopSaid(this, it) }
                    }
                }
            }
        }
    }

    /**
     * Logs how long [segment]'s write calls and syncs took since the last such line, for measuring on a
     * device how long a frame can wait for the capture thread behind them; up to app 0.8.0 that wait
     * also made its stamps late (`docs/raw-format.md`, "Notes for a reader"). The line is at debug level
     * under [WRITE_TIMES_TAG], and quiet until the tag is turned up with `adb shell setprop
     * log.tag.CaptureWrites DEBUG`: "The default level of any tag is set to INFO" (`Log.isLoggable`,
     * developer.android.com/reference/android/util/Log, read 2026-12-09). The times are taken whether
     * or not the line is logged, so each line covers only the time since the one before.
     */
    private fun logWriteTimes(segment: SegmentCapture, file: File) {
        val times = segment.takeWriteTimes()
        if (Log.isLoggable(WRITE_TIMES_TAG, Log.DEBUG)) Log.d(WRITE_TIMES_TAG, "${file.name}: ${times.describe()}")
    }

    /**
     * Moves the recording that [file] ends to the bin if nothing was recorded in it, and says so
     * (`docs/spec.md` `nothing-recorded-to-bin`). If whether anything was recorded cannot be told, it
     * stays. The recording is found from [file]'s header and those beside it, as Main lists it
     * ([RecordingIndex.chainOf]), where reading the end of every recording on the device would cost far
     * more at every Stop.
     */
    private fun binIfNothingRecorded(file: File) {
        try {
            val directory = file.parentFile ?: return
            val header = RawReader(file).header() ?: return
            val recording = RecordingIndex.recordingOf(RecordingIndex.chainOf(directory, header), UnwrittenEnds.held(this)) ?: return
            if (!nothingRecorded(recording)) return
            val deleted = RecordingStorage.bin(this).delete(recording)
            Log.i(TAG, "nothing was recorded in ${recording.id}, so it went to the bin")
            Capture.publishNothingRecorded(deleted.id)
        } catch (e: IOException) {
            Log.w(TAG, "could not tell whether anything was recorded in $file, so it stays", e)
        }
    }

    /** Any failure on the capture thread ends the recording, loudly: it is published, never swallowed. */
    private fun fail(error: Throwable) {
        Log.e(TAG, "capturing failed", error)
        scope.launch {
            endCapture(STOP_ON_ERROR, failure = error.message ?: error.toString())
            stopFollowing()
            withContext(Dispatchers.Main) {
                running = false
                finish()
            }
        }
    }

    /** Takes the notification down and stops the service, once the segment has ended and nothing follows it. */
    private fun finish() {
        stopping = false
        letGo()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        publishEnded()
    }

    /** Publishes how the segment ended, kept in [ended] until the service has stopped itself, once. */
    private fun publishEnded() {
        ended.getAndSet(null)?.let(Capture::publish)
    }

    /**
     * Stops following the recording: the readers, the notification's updates and the notices that nothing
     * is received. Done on the live thread, which runs nothing else, so none of them is part-way through a
     * step. A cancelled coroutine can still be resumed once more, as when what it waited for failed, so
     * each checks that it is still active just before it posts ([keepNotificationCurrent],
     * [sayWhenNothingIsReceived]), on this same thread: none can post the notification or a notice once
     * this has returned. The beep stops following the recording as it is no longer published as running.
     */
    private suspend fun stopFollowing() = withContext(liveDispatcher) {
        liveScope.coroutineContext.cancelChildren()
        StoppedNotification.cancelNothingReceived(this@CaptureService)
        Capture.publishLive(LiveReading.EMPTY)
    }

    /** Lets go of the wake lock once the segment has ended and nothing follows it. */
    private fun letGo() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        recordingStartWallMs = null
    }

    override fun onDestroy() {
        running = false
        destroyed = true
        // Commands still waiting for an earlier ending are not run in a destroyed service. A start among them
        // is said not to have gone ahead, once the endings before it are done, so that their own news does
        // not take its place.
        val notStarted = waiting.mapNotNull { command -> command.intent?.takeIf { it.action == ACTION_START } }
        waiting.clear()
        val earlier = endingInProcess?.takeIf { it.isActive }
        val segmentEnded = CompletableDeferred<Unit>()
        // The operating system destroying the service mid-segment, or while a Stop is still ending it: the
        // segment is ended properly, or that ending is let finish, on the capture thread, which then goes
        // away with the others. A service started meanwhile waits for it ([onStartCommand]). The wake lock is
        // let go only once it is done.
        val endingJob = scope.launch {
            try {
                // After any ending before it, so that a service started next waits for every one of them.
                earlier?.join()
                // Before the ending, so that nothing posts again the notification a foreground service's
                // stop cancels: it stays "posted until the service is fully stopped, at which time it will
                // automatically be cancelled" (`Service.stopForeground`, SDK 37 source, read 2026-12-09).
                // One posted between that and this is cancelled here. In a try of its own, so that a failure
                // here cannot keep the segment from its ending.
                try {
                    stopFollowing()
                    getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "could not stop following the recording", e)
                }
                // With no segment, there is nothing to end and this returns at once.
                endCapture(STOP_SERVICE_DESTROYED)
            } finally {
                segmentEnded.complete(Unit)
                // Already stopped: the ending, or a Stop's ending let finish, is published here, a Stop's own
                // finish being cancelled with [scope] below (see [ended]). A start made as it is seen still
                // waits for this ending, which is not over until this block is.
                withContext(NonCancellable + Dispatchers.Main) {
                    publishEnded()
                    for (start in notStarted) sayNotStarted(start)
                    letGo()
                }
                scope.cancel()
                liveScope.cancel()
                captureExecutor.shutdown()
                intakeExecutor.shutdown()
                liveExecutor.shutdown()
            }
        }
        endingInProcess = endingJob
        // Let go of once done, so that it keeps this destroyed service no longer.
        endingJob.invokeOnCompletion { main.post { if (endingInProcess === endingJob) endingInProcess = null } }
        // Waited for here, on the main thread, for at most ENDING_WAIT_MS, and never cut short: while a
        // service's onDestroy runs, the operating system keeps its process as one executing a service, and
        // once it has returned a process with nothing on screen may be cached and its partial wake lock
        // disabled, so the device could sleep part-way through the ending (decision `0119`). An ending is
        // usually over within the wait; one that takes longer carries on as before.
        //
        // Not for a service that never began a segment, which has nothing to end: its ending waits first for
        // any earlier one, whose last step needs the main thread this wait holds, so the wait could only run
        // out, holding every screen for nothing.
        if (begun) runBlocking { withTimeoutOrNull(ENDING_WAIT_MS.milliseconds) { segmentEnded.await() } }
        super.onDestroy()
    }

    /**
     * Says that [start], a start that waited for an earlier ending, did not go ahead, as the service was
     * destroyed first: as a start that cannot go ahead says it ([start]), and published as failed, so the
     * screen does not stand idle as if nothing had been asked.
     */
    private fun sayNotStarted(start: Intent) {
        Log.w(TAG, "a start waiting for an earlier ending did not go ahead: the service was destroyed first")
        val continues = start.getStringExtra(EXTRA_CONTINUES)
        if (start.getStringExtra(EXTRA_RESUMED_NOTICE) != null && continues != null) StoppedNotification.couldNotResume(this, continues)
        Capture.publish(CaptureState.Failed(getString(R.string.capture_failed_not_started)))
    }

    private fun header(segmentId: String, start: Stamp, sensor: Sensor, continues: String?): HeaderRecord {
        val packageInfo = packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        return HeaderRecord(
            schema = RAW_SCHEMA,
            segment = segmentId,
            app = "${packageInfo.versionName} (${packageInfo.longVersionCode})",
            // BuildConfig's two fields are written by the build from git (app/build.gradle.kts, decision 0104).
            build = AppBuild.of(BuildConfig.COMMIT, BuildConfig.UNCOMMITTED_CHANGES),
            sdk = PolarApi.sdkVersion,
            device = Device(make = Build.MANUFACTURER, model = Build.MODEL, android = Build.VERSION.RELEASE, api = Build.VERSION.SDK_INT),
            start = start,
            // The process's default zone, which follows a change of the device's zone while it runs
            // (docs/observations/the-0.13-build-on-the-test-phone.md, the monitor's clock in Asia/Tokyo).
            timeZone = ZoneId.systemDefault().id,
            sensor = sensor,
            sensorEpoch = "2000-01-01",
            continues = continues,
        )
    }

    /**
     * Reads the heart-rate and RR history of the segments [file]'s segment continues, in the
     * background, publishing its progress and then the history (see [EarlierTrends]); the
     * segment's own reading, the monitor and the notification never wait for it. It stops when the
     * segment's reading stops, and all it publishes is tagged with the segment's id, so a late
     * result cannot stand for another segment. A failure is logged and published as an earlier
     * segment that could not be read, never thrown into the segment's own reading.
     */
    private suspend fun readEarlierTrendsOf(file: File) {
        val header = runCatching { RawReader(file).header() }.getOrNull()
        val directory = file.parentFile
        if (header == null || directory == null) {
            // The file's own header names the segment it continues; without it, the earlier segments
            // cannot be found, which is shown as a failure rather than as a segment that continues
            // nothing.
            Capture.publishEarlierTrends(EarlierTrends.Read(file.nameWithoutExtension, TrendSnapshot.EMPTY, TrendSnapshot.EMPTY, unreadable = 1))
            return
        }
        val segment = header.segment
        val context = currentCoroutineContext()
        val startedNs = SystemClock.elapsedRealtimeNanos()
        val earlier = MonitorModel(keepNs = 0)
        try {
            val read = readEarlierTrends(
                earlier,
                directory,
                header,
                onProgress = { fraction -> if (context.isActive) Capture.publishEarlierTrends(EarlierTrends.Reading(segment, fraction)) },
                keepGoing = { context.isActive },
                onMalformed = malformedLineLogger(TAG),
            )
            if (!read.finished || !context.isActive) return
            if (read.segments == 0) {
                Capture.publishEarlierTrends(EarlierTrends.None)
                return
            }
            val ms = (SystemClock.elapsedRealtimeNanos() - startedNs) / 1_000_000
            Log.i(
                TAG,
                "read the trends of ${read.segments} earlier segments, ${read.bytes / 1_000_000} MB, in $ms ms; " +
                    "${read.unreadable} could not be read, and ${read.malformedLines} lines",
            )
            val snapshot = earlier.snapshot()
            val trends = EarlierTrends.Read(segment, snapshot.heartRateTrend, snapshot.rrTrend, read.unreadable, read.read, read.malformedLines)
            Capture.publishEarlierTrends(trends)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "cannot read the trends of the segments this one continues", e)
            if (context.isActive) Capture.publishEarlierTrends(EarlierTrends.Read(segment, TrendSnapshot.EMPTY, TrendSnapshot.EMPTY, unreadable = 1))
        }
    }

    /**
     * Reads the raw file from its first line, as it grows, and publishes what it has read as
     * [Capture.live]: the one reader behind the notification, the beat beep, and the monitor's
     * connection, heart rate, battery, dropouts and beats (see [RunningSegmentReader]). Reading the
     * file, not the capturing, means a segment that stops being written shows as one.
     */
    private suspend fun readLive(file: File) = coroutineScope {
        // The heart-rate and RR history of the segments this one continues, read alongside, so the
        // trend rows reach back through a resumed recording (`docs/spec.md` `trend-rows-reach-back`).
        Capture.publishEarlierTrends(EarlierTrends.None)
        launch(Dispatchers.IO) { readEarlierTrendsOf(file) }
        // Mapped as it is read, so the monitor can jump back to any moment.
        val logMalformed = malformedLineLogger(TAG)
        val reader = RunningSegmentReader(file, pollIntervalMs = LIVE_TAIL_POLL_MS, onMalformed = { offset -> logMalformed(file, offset) })
        val live = LivePublisher(reader.timeline)
        live.read(MonitorSnapshot.EMPTY, readError = null)
        // What the segments this one continues lost to dropouts, counted alongside, so the count
        // shown is the whole recording's (decision 0064).
        launch(Dispatchers.IO) {
            val earlier = countEarlierDropoutsOf(file)
            // Not once the recording has ended, which cancels this: then a count still reading stops
            // part-way, and one that has just finished is not published.
            if (isActive) live.earlier(earlier)
        }
        try {
            reader.read { snapshot -> live.read(snapshot, readError = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "cannot read the raw file", e)
            live.read(reader.snapshot(), readError = e.message ?: e.toString())
        }
    }

    /**
     * Publishes the running segment's reading as [Capture.live], with what the segments it continues
     * lost to dropouts added once they have been counted (see [LiveReading.of]). The reader and the
     * counting each tell it from a thread of their own, so it publishes from one place at a time.
     */
    private class LivePublisher(private val timeline: CaptureTimeline) {
        private var own = MonitorSnapshot.EMPTY
        private var readError: String? = null
        private var earlier: EarlierDropouts? = null

        @Synchronized
        fun read(snapshot: MonitorSnapshot, readError: String?) {
            own = snapshot
            this.readError = readError
            Capture.publishLive(LiveReading.of(own, this.readError, timeline, earlier))
        }

        @Synchronized
        fun earlier(dropouts: EarlierDropouts) {
            earlier = dropouts
            Capture.publishLive(LiveReading.of(own, readError, timeline, earlier))
        }
    }

    /**
     * What the segments [file]'s segment continues lost to dropouts, every one back to the
     * recording's first, each read once and then kept (see [DropoutCounts], [earlierDropouts]);
     * none for a segment that continues nothing. A segment that cannot be read, or [file]'s own
     * header, so that its earlier segments cannot be found, is a failure, which Main's card and the
     * recording's page say as dropouts not known. A failure here is never thrown into the
     * segment's own reading, which it would end. Once the recording ends, a file still being counted
     * is left part-way, and nothing is kept of it (see [DropoutCounts.of]).
     */
    private suspend fun countEarlierDropoutsOf(file: File): EarlierDropouts = try {
        val header = RawReader(file).header() ?: throw IOException("${file.name} has no complete first line")
        val directory = file.parentFile ?: throw IOException("${file.name} has no directory to find its earlier segments in")
        if (header.continues == null) {
            EarlierDropouts.Counted(Dropouts.NONE)
        } else {
            val counts = RecordingStorage.dropoutCounts(this)
            val context = currentCoroutineContext()
            val startedNs = SystemClock.elapsedRealtimeNanos()
            val earlier = earlierDropouts(directory, header) { segment -> counts.of(segment) { context.isActive } }
            val ms = (SystemClock.elapsedRealtimeNanos() - startedNs) / 1_000_000
            Log.i(TAG, "counted the dropouts of the earlier segments in $ms ms: $earlier")
            earlier
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "cannot count the dropouts of the segments ${file.name} continues", e)
        EarlierDropouts.Failed(Dropouts.NONE, e.message ?: e.toString())
    }

    /**
     * Keeps the notification showing [Capture.live]. The operating system "might drop updates"
     * posted "many in less than one second"
     * (developer.android.com/develop/ui/views/notifications/build-notification, read 2026-11-27),
     * so it posts at most once a second, and only when what it says has changed;
     * see [NotificationContent.of] for what is left out while the screen is off. It looks just after
     * each whole second of the recording's length, which the notification counts to the second while
     * the screen is on (decision `0085`), so the length is never seen to skip one; and at once when
     * the beep is muted or unmuted, which its action beside Stop follows (decision `0097`), more often
     * only where the beep is set more than once in a second.
     *
     * While the user hides the heart rate on the lock screen, what it says there is posted in place of the
     * rest for as long as the lock screen shows, and already while the screen is off, so that it is there
     * when the screen wakes. Marking the notification private would leave that to a setting of the
     * device's, whether the user "has allowed notifications to be shown atop a securely locked screen in
     * their full "private" form" (`Settings.Secure.LOCK_SCREEN_ALLOW_PRIVATE_NOTIFICATIONS`, SDK 37
     * source, read 2026-12-05): where they are allowed, the heart rate would show.
     */
    private suspend fun keepNotificationCurrent() {
        val manager = getSystemService(NotificationManager::class.java)
        val power = getSystemService(PowerManager::class.java)
        val keyguard = getSystemService(KeyguardManager::class.java)
        // What was posted: its words, and whether the beep was on, which its action beside Stop says.
        var shown: Pair<NotificationWords, Boolean>? = null
        var couldShow = true
        // Every minute (DiskSpace.CHECK_EVERY_MS) the space left is looked at and published for
        // Main's card too.
        var spaceLookedAtMonoNs: Long? = null
        everyPass(onFirstFailure = { Log.e(TAG, "a pass keeping the notification current failed; the next goes on", it) }) {
            val live = Capture.live.value
            val nowMonoNs = SystemDeviceClock.monoNs()
            val lookedAtMonoNs = spaceLookedAtMonoNs
            if (lookedAtMonoNs == null || nowMonoNs - lookedAtMonoNs >= DiskSpace.CHECK_EVERY_MS * 1_000_000) {
                Capture.publishFreeSpace(withContext(Dispatchers.IO) { DiskSpace.allocatableBytes(this@CaptureService) })
                spaceLookedAtMonoNs = nowMonoNs
            }
            // From the recording's first segment's start, on the wall clock, as Main's card counts it.
            val lengthMs = recordingStartWallMs?.let { SystemDeviceClock.wallMs() - it }
            val content = NotificationContent.of(live.snapshot, nowMonoNs, live.readError != null, power.isInteractive, Capture.freeSpace.value, lengthMs)
            // `isKeyguardLocked` "Returns whether the lock screen (also known as Keyguard) is showing",
            // whether or not it asks for a PIN (`KeyguardManager`, SDK 37 source, read 2026-12-05).
            val hidden = DisplaySettingsStore.settings.value.hideHeartRateOnLockScreen && (!power.isInteractive || keyguard.isKeyguardLocked)
            val words = if (hidden) content.wordsOnLockScreen(this) else content.words(this)
            // Posted again once notifications can show again, as after Turn on (decision `0046`):
            // one posted while they could not was dropped, and the words may not change for a while,
            // as while the sensor is connecting.
            val showable = manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
            if (showable && !couldShow) shown = null
            couldShow = showable
            val beep = DisplaySettingsStore.settings.value.beep
            val posting = words to beep
            if (posting != shown && running) {
                // Not once the recording is no longer followed ([stopFollowing]).
                currentCoroutineContext().ensureActive()
                manager.notify(NOTIFICATION_ID, notification(words, beep))
                shown = posting
            }
            // Or at once when the beep is muted or unmuted, from the notification or the monitor, so that
            // the action beside Stop says what a tap on it will do within a moment (decision `0097`).
            withTimeoutOrNull(RunningFor.untilNextSecondMs(lengthMs).milliseconds) { DisplaySettingsStore.settings.first { it.beep != beep } }
        }
    }

    /**
     * When the recording whose newest segment is [file], with [header], started: its first segment's
     * start, found from the headers beside [file] as Main lists it ([RecordingIndex.chainOf]). Null if
     * that cannot be read.
     */
    private suspend fun startOfRecording(file: File, header: HeaderRecord): Long? = if (header.continues == null) {
        header.start.wallMs
    } else {
        withContext(Dispatchers.IO) {
            try {
                file.parentFile?.let { RecordingIndex.chainOf(it, header).segments.first().second.start.wallMs }
            } catch (e: IOException) {
                Log.w(TAG, "cannot find when the recording of ${file.name} started", e)
                null
            }
        }
    }

    /**
     * Says, heard, that the recording receives nothing, that its sensor reports no skin contact, or that
     * some of its streams send nothing, once that has gone on for [NothingReceived.SAY_AFTER_NS]; and says
     * it again in other words as the streams missing change, heard only when more are (decision `0095`).
     */
    private suspend fun sayWhenNothingIsReceived() {
        val watch = NothingReceived()
        everyPass(onFirstFailure = { Log.e(TAG, "a pass saying what is not received failed; the next goes on", it) }) {
            val nowMonoNs = SystemDeviceClock.monoNs()
            fun wallMsAt(monoNs: Long) = SystemDeviceClock.wallMs() - (nowMonoNs - monoNs) / 1_000_000
            val step = watch.look(Capture.live.value, nowMonoNs)
            // Nothing is said once the recording is no longer followed ([stopFollowing]).
            currentCoroutineContext().ensureActive()
            when (step) {
                is NothingReceived.Step.SayNothingReceived -> {
                    val sinceWallMs = wallMsAt(step.sinceMonoNs)
                    Log.w(TAG, "nothing received since $sinceWallMs, connected: ${step.connected}, Bluetooth off: ${step.bluetoothOff}, heard: ${step.heard}")
                    StoppedNotification.nothingReceived(this, sinceWallMs, step.connected, step.bluetoothOff, step.heard)
                }

                is NothingReceived.Step.SayNoContact -> {
                    val sinceWallMs = wallMsAt(step.sinceMonoNs)
                    Log.w(TAG, "no skin contact since $sinceWallMs, heard: ${step.heard}")
                    StoppedNotification.noSkinContact(this, sinceWallMs, step.heard)
                }

                is NothingReceived.Step.SayStreamsMissing -> {
                    val sinceWallMs = wallMsAt(step.sinceMonoNs)
                    Log.w(TAG, "nothing of ${step.streams} since $sinceWallMs, heard: ${step.heard}")
                    StoppedNotification.streamsMissing(this, step.streams, sinceWallMs, step.heard)
                }

                NothingReceived.Step.TakeBack -> StoppedNotification.cancelNothingReceived(this)
                null -> Unit
            }
            delay(NOTHING_RECEIVED_CHECK_MS.milliseconds)
        }
    }

    /**
     * Deletes the low-importance channel the notification was posted on until decision `0105`, which would
     * otherwise stay in the app's notification settings beside the one that took its place, with nothing
     * posted on it. Whatever the user set on it is not carried over.
     *
     * Android keeps a deleted channel, with its settings, for 30 days, and "If you create a new channel with
     * this same id, the deleted channel will be un-deleted with all of the same settings it had"
     * (`NotificationManager.deleteNotificationChannel`, SDK 37 source; `PreferencesHelper`
     * `NOTIFICATION_CHANNEL_DELETION_RETENTION_DAYS`, AOSP android16-release, read 2026-12-09), so its id is
     * never used again. Deleting one that does not exist does nothing, and deleting one a foreground
     * service's notification is posted on throws a `SecurityException`
     * (`NotificationManagerService.deleteNotificationChannel`, same branch). Nothing posts on it now, so that
     * should not happen; should it, it is logged rather than let stop the recording.
     */
    private fun retireOldChannel() {
        try {
            getSystemService(NotificationManager::class.java).deleteNotificationChannel(RETIRED_CHANNEL_ID)
        } catch (e: SecurityException) {
            Log.w(TAG, "could not delete the retired channel $RETIRED_CHANNEL_ID", e)
        }
    }

    /** The recording's notification, saying [words], with Mute beep while the [beep] is on and Unmute beep while it is off. */
    private fun notification(words: NotificationWords, beep: Boolean): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        // Default, so that the notification is not a silent one, whose status-bar icon and place on the
        // lock screen the user can hide; with no sound and no vibration, since what has to be heard goes
        // on StoppedNotification's channel (decision 0105). With neither, Android logs each post as "not
        // audible" and plays nothing (`notification_alert` mute reason 32, MUTE_REASON_NOT_AUDIBLE in
        // AOSP's NotificationAttentionHelper, android16-release; seen on API 36 and 37 emulators on
        // 2026-12-09). Of an existing channel, only a lower importance is taken, and "All other fields
        // are ignored" (NotificationManager.createNotificationChannel, SDK 37 source, read 2026-12-09),
        // so any change to these needs a new channel id.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.capture_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        // Stop opens the app to ask first, as the monitor's own stop does, so a stray tap in the
        // notification shade cannot end a recording; through the name only the app can open, the only one
        // the app takes the question from (decision `0144`).
        val stop = PendingIntent.getActivity(
            this,
            STOP_REQUEST_CODE,
            MainActivity.notificationAction(this).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_ASK_TO_STOP, true),
            PendingIntent.FLAG_IMMUTABLE,
        )
        // Sets the beep as its label says, at once and without opening the app: muting ends nothing,
        // and a tap on a notification posted before the beep changed cannot do the opposite (decision
        // `0097`). Each label its own intent's action, so each its own pending intent.
        val setBeep = PendingIntent.getBroadcast(this, BEEP_REQUEST_CODE, BeepReceiver.intent(this, on = !beep), PendingIntent.FLAG_IMMUTABLE)
        val beepLabel = getString(if (beep) R.string.capture_notification_mute else R.string.capture_notification_unmute)
        val icon = words.bpm?.let { HeartRateIcon.create(this, it) } ?: Icon.createWithResource(this, R.drawable.ic_stat_capture)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(words.title)
            .setContentText(words.text)
            // No time and no chronometer. One UI drew the chronometer against the end of the title, as
            // "HR 72 bpm06:52" (seen 2026-11-27), and it counts from `when`, which is not the start
            // (below). How long the recording has run is written in the text instead, by the app
            // (NotificationContent, decision 0085).
            .setShowWhen(false)
            // `when` is the time of what the notification shows, not the recording's start. One UI's
            // default "Sort notifications: By time" puts the newest first, and with the start time
            // every later notification sorted ahead of this one, until its icon fell behind the
            // three the status bar shows (seen 2026-11-27).
            .setWhen(SystemDeviceClock.wallMs())
            // Heart rate shows on the lock screen, unless the user hides it there, when what is posted
            // leaves it out. PUBLIC is documented as "Show this notification in its
            // entirety on all lockscreens" (Notification.VISIBILITY_PUBLIC, SDK 37 source, read
            // 2026-11-27).
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build())
            .addAction(Notification.Action.Builder(null, beepLabel, setBeep).build())
            .apply { requestLiveUpdate(this, words) }
            .apply { keepOutOfAndroid16sGroups(this) }
            // So that the status bar keeps the heart while a notice shows (decision `0131`).
            .inAGroupOfItsOwn(NOTIFICATION_ID)
            .build()
    }

    /**
     * On Android 16 before QPR2 (API 36.0), asks for the notification to be colorized, which keeps it out
     * of the groups Android 16 makes of an app's notifications, so that the app's notices are still heard
     * while it shows (decision `0105`).
     *
     * Android 16 groups an app's ungrouped notifications of the same section, alerting or silent, once two
     * show (`GroupHelper`, `config_autoGroupAtCount` 2), and its first release marks every notification it
     * so groups silent (`NotificationManagerService.addAutogroupKeyLocked`: `flags |= FLAG_SILENT`, AOSP
     * android16-release, read 2026-12-09). At default importance this notification is in the alerting
     * section with the notices, so a notice posted while it showed was grouped with it, marked `SILENT` and
     * not heard: mute reason 2048, `MUTE_REASON_FLAG_SILENT`, on the API 36 emulator image
     * `BE2A.250530.026.D1` (seen 2026-12-09). QPR1 marks only notifications the app grouped (commit
     * 831d5dc, "Set FLAG_SILENT only for autogrouping updates"), and on the API 37 image the notice was
     * heard though grouped; but QPR1 cannot be told from the first release by its API level.
     *
     * A foreground service's colorized notification is never grouped so (`GroupHelper.isNotificationGroupable`,
     * `isColorizedFGS`, android16-release), whatever its color: `isColorized` is "true for the purposes of
     * ranking" even with the default color (`Notification.isColorized`, SDK 37 source). With it, the notice
     * was heard, ungrouped, on the API 36 image. The notification is then drawn filled with a color, and
     * SystemUI puts it in its foreground-service section, above the alerting one (`ColorizedFgsCoordinator`,
     * android16-release). From 36.1 it is not colorized: a Live Update "Must NOT setColorized to TRUE"
     * (developer.android.com/develop/ui/views/notifications/live-update, read 2026-12-09).
     */
    private fun keepOutOfAndroid16sGroups(builder: Notification.Builder) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA || Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) return
        builder.setColorized(true)
    }

    /**
     * Asks for the notification to be a promoted ongoing one (a "Live Update"), which the operating
     * system may show as a chip in the status bar, with the heart rate as its text. Whether it is
     * promoted is the operating system's and the user's choice: meeting the requirements "does not
     * guarantee" it (`Notification.hasPromotableCharacteristics`, SDK 37 source, read 2026-11-27).
     * The request needs Android 16 QPR2 (API 36.1), and the chip text API 36 (`api-versions.xml`,
     * SDK 37).
     *
     * On the test phone (Galaxy S25, Android 17, One UI 9) the notification was promoted (its flags
     * gained `PROMOTED_ONGOING`) and shown in the shade open, with its Stop action, where without
     * promotion it was folded to one line; it was not always first, and the status bar drew no chip
     * (seen 2026-11-27).
     *
     * A custom view would rule promotion out (`containsCustomViews`), so the notification has none and
     * says its readings in words, with no icons (decision `0065`).
     */
    private fun requestLiveUpdate(builder: Notification.Builder, words: NotificationWords) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return
        builder.setShortCriticalText(words.bpm?.let { getString(R.string.capture_notification_chip, it) })
        if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) builder.setRequestPromotedOngoing(true)
    }

    companion object {
        private const val TAG = "CaptureService"
        private const val ACTION_START = "com.benwrk.jabjotjai.action.START_CAPTURE"
        private const val ACTION_STOP = "com.benwrk.jabjotjai.action.STOP_CAPTURE"
        private const val ACTION_ON_SCREEN = "com.benwrk.jabjotjai.action.ON_SCREEN"
        private const val STOP_REQUEST_CODE = 1
        private const val BEEP_REQUEST_CODE = 2
        private const val EXTRA_SENSOR_ID = "sensor_id"
        private const val EXTRA_SENSOR_NAME = "sensor_name"
        private const val EXTRA_SENSOR_ADDRESS = "sensor_address"
        private const val EXTRA_CONTINUES = "continues"
        private const val EXTRA_RESUMED_NOTICE = "resumed_notice"

        /** The running recording's notification channel, which Main says is off when it is. */
        const val CHANNEL_ID = "recording"

        /** The channel the notification was posted on at low importance, until decision `0105`. */
        const val RETIRED_CHANNEL_ID = "capture"
        private const val NOTIFICATION_ID = 1
        private const val SYNC_TICK_MS = 1_000L

        /** The tag of the line that says how long the writes and syncs took, and how often it is logged (see [logWriteTimes]). */
        private const val WRITE_TIMES_TAG = "CaptureWrites"
        private const val WRITE_TIMES_EVERY_MS = 60_000L

        /** How long the wake lock holds without being renewed, and how often capturing renews it. */
        private const val WAKE_LOCK_TIMEOUT_MS = 10 * 60_000L
        private const val WAKE_LOCK_RENEW_MS = 60_000L

        private const val NOTHING_RECEIVED_CHECK_MS = 1_000L

        /**
         * How often the live reader looks for new lines. A beat reported after its slot is sounded
         * when read, and is passed over if read more than 150 ms late, so this stays well under that.
         */
        private const val LIVE_TAIL_POLL_MS = 50L

        /**
         * The ending of the service last destroyed in this process while it is under way on its capture
         * thread, null once it is done ([onDestroy]). Each ending waits first for the one before it, so a
         * service started meanwhile, waiting for this one, waits for all of them. Touched only on the main
         * thread.
         */
        private var endingInProcess: Job? = null

        /**
         * How long [onDestroy] waits on the main thread for the segment's ending, which is never cut short:
         * long enough for one that is not held up, as one was written 11 ms after the operating system
         * stopped the service (decision `0047`), and a tenth of the 5 s after which a touch left waiting has
         * the app declared not responding.
         */
        private const val ENDING_WAIT_MS = 500L

        const val STOP_BY_USER = "user_stop"
        const val STOP_ON_ERROR = "error"
        const val STOP_SERVICE_DESTROYED = "service_destroyed"

        fun startIntent(
            context: Context,
            sensorId: String,
            sensorName: String,
            sensorAddress: String,
            continues: String? = null,
            resumedNotice: String? = null,
        ): Intent =
            Intent(context, CaptureService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_SENSOR_ID, sensorId)
                .putExtra(EXTRA_SENSOR_NAME, sensorName)
                .putExtra(EXTRA_SENSOR_ADDRESS, sensorAddress)
                .putExtra(EXTRA_CONTINUES, continues)
                .putExtra(EXTRA_RESUMED_NOTICE, resumedNotice)

        fun stopIntent(context: Context): Intent = Intent(context, CaptureService::class.java).setAction(ACTION_STOP)

        /** Asks nothing of the service: [Capture.appOnScreen] says what starting it again is for. */
        fun onScreenIntent(context: Context): Intent = Intent(context, CaptureService::class.java).setAction(ACTION_ON_SCREEN)
    }
}
