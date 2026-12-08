package com.benwrk.jabjotjai.capture

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.CaptureTimeline
import com.benwrk.jabjotjai.monitor.EarlierDropouts
import com.benwrk.jabjotjai.monitor.EarlierTrends
import com.benwrk.jabjotjai.monitor.MonitorSnapshot
import com.benwrk.jabjotjai.monitor.after
import com.benwrk.jabjotjai.monitor.dropoutsAt
import com.benwrk.jabjotjai.monitor.dropoutsLostNs
import com.benwrk.jabjotjai.monitor.readEarlierTrends
import com.benwrk.jabjotjai.recordings.Dropouts
import com.benwrk.jabjotjai.recordings.RecordingDropouts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Whether a recording is being captured, as the rest of the app sees it. */
sealed interface CaptureState {
    data object Idle : CaptureState

    /**
     * Capturing a segment into [file]. What the sensor is doing is read from that file, not from
     * here.
     */
    data class Running(val file: File, val sensorId: String, val sensorName: String) : CaptureState

    /** The last recording stopped because of [message]. */
    data class Failed(val message: String) : CaptureState
}

/**
 * What the capture service's reader has read so far.
 *
 * @param snapshot the running segment as read so far, with [earlierDropouts] already in its dropouts
 * @param readError why the reader stopped, if the raw file could not be read
 * @param earlierDropouts what the segments the running one continues lost to dropouts, every one of
 *   them, once counted, or that one could not be read; null until then
 */
data class LiveReading(
    val snapshot: MonitorSnapshot,
    val readError: String?,
    val timeline: CaptureTimeline? = null,
    val earlierDropouts: EarlierDropouts? = null,
) {
    /**
     * What the running recording has lost to dropouts by [nowMonoNs], one going on counted up to then,
     * as a row says it of a finished one: being counted while the segments the running one continues
     * have not been yet, and not known where one of them could not be read, as a row whose file could
     * not be read says it.
     */
    fun dropouts(nowMonoNs: Long): RecordingDropouts = when (val earlier = earlierDropouts) {
        is EarlierDropouts.Failed -> RecordingDropouts.Failed(earlier.message)

        null -> if (snapshot.header?.continues != null) RecordingDropouts.Counting else counted(nowMonoNs)

        is EarlierDropouts.Counted -> counted(nowMonoNs)
    }

    private fun counted(nowMonoNs: Long) = RecordingDropouts.Counted(Dropouts(snapshot.dropoutsAt(nowMonoNs), snapshot.dropoutsLostNs(nowMonoNs)))

    companion object {
        val EMPTY = LiveReading(MonitorSnapshot.EMPTY, readError = null)

        /**
         * The running segment's reading, [own], with what [earlierDropouts] counted added to its
         * dropouts, so the count the monitor, the notification and Main's card show is the whole
         * recording's (decision `0064`), or as much of it as could be read.
         */
        fun of(own: MonitorSnapshot, readError: String?, timeline: CaptureTimeline?, earlierDropouts: EarlierDropouts?): LiveReading =
            LiveReading(own.after(earlierDropouts?.counted), readError, timeline, earlierDropouts)
    }
}

/** Starts and stops [CaptureService], and publishes its state for the screens. */
object Capture {

    private val mutableState = MutableStateFlow<CaptureState>(CaptureState.Idle)
    val state: StateFlow<CaptureState> = mutableState.asStateFlow()

    private val mutableLive = MutableStateFlow(LiveReading.EMPTY)

    /**
     * The running segment's raw file as read from its first line, by one reader in the capture
     * service. Connection, heart rate, battery, dropouts and beats come from here, so every part of the
     * app sees the same values whenever it starts looking; waveforms are read by the monitor itself.
     */
    val live: StateFlow<LiveReading> = mutableLive.asStateFlow()

    private val mutableMonitorVisible = MutableStateFlow(false)

    /** Whether the monitor is on screen, which the beat beep follows unless it is set to keep going. */
    val monitorVisible: StateFlow<Boolean> = mutableMonitorVisible.asStateFlow()

    private val mutableReplayBeats = MutableStateFlow<List<Long>?>(null)

    /**
     * While the monitor shows the past, the beats it is playing, already moved onto the real clock
     * at the playing speed, for the beep to sound; empty while that should be silent; null at live,
     * when the beep follows [live].
     */
    val replayBeats: StateFlow<List<Long>?> = mutableReplayBeats.asStateFlow()

    private val mutableBeepError = MutableStateFlow<String?>(null)

    /** Why the beat beep cannot sound, or null if nothing is stopping it. */
    val beepError: StateFlow<String?> = mutableBeepError.asStateFlow()

    internal fun publish(state: CaptureState) {
        mutableState.value = state
    }

    private val mutableEarlierTrends = MutableStateFlow<EarlierTrends>(EarlierTrends.None)

    /** The heart-rate and RR history of the segments the running one continues (see [readEarlierTrends]). */
    val earlierTrends: StateFlow<EarlierTrends> = mutableEarlierTrends.asStateFlow()

    internal fun publishEarlierTrends(trends: EarlierTrends) {
        mutableEarlierTrends.value = trends
    }

    internal fun publishLive(reading: LiveReading) {
        mutableLive.value = reading
    }

    private val mutableFreeSpace = MutableStateFlow<Long?>(null)

    /**
     * The bytes left where recordings are kept, as the capture service last looked during a
     * recording, every [DiskSpace.CHECK_EVERY_MS]; null before it has, or if it could not tell.
     */
    val freeSpace: StateFlow<Long?> = mutableFreeSpace.asStateFlow()

    internal fun publishFreeSpace(bytes: Long?) {
        mutableFreeSpace.value = bytes
    }

    internal fun publishBeepError(message: String?) {
        mutableBeepError.value = message
    }

    private val mutableNothingRecorded = MutableStateFlow<String?>(null)

    /**
     * The id of the last recording that went to the bin when it stopped because nothing was
     * recorded in it, until Main has said so ([clearNothingRecorded]).
     */
    val nothingRecorded: StateFlow<String?> = mutableNothingRecorded.asStateFlow()

    internal fun publishNothingRecorded(recording: String) {
        mutableNothingRecorded.value = recording
    }

    fun clearNothingRecorded() {
        mutableNothingRecorded.value = null
    }

    fun setReplayBeats(beats: List<Long>?) {
        mutableReplayBeats.value = beats
    }

    fun setMonitorVisible(visible: Boolean) {
        mutableMonitorVisible.value = visible
    }

    /**
     * Starts a recording, unless the app no longer holds what capturing needs ([CapturePermissions]),
     * when it reports that as the reason instead.
     *
     * @param sensorAddress the Bluetooth address the sensor was seen advertising from in the scan
     */
    fun start(context: Context, sensorId: String, sensorName: String, sensorAddress: String) {
        startIfPermitted(context, CaptureService.startIntent(context, sensorId, sensorName, sensorAddress))
    }

    /**
     * Starts a new segment with [previous]'s sensor, whose file names [previous] as the segment it
     * continues, unless the app no longer holds what capturing needs, as [start]. With
     * [resumedNotice], the capture service says it once the new segment has started (decision
     * `0045`). Returns whether the start went ahead; false if the app lacks Bluetooth, or if the
     * operating system refused a start from the background.
     */
    fun resume(context: Context, previous: RunningCapture, resumedNotice: String? = null): Boolean = startIfPermitted(
        context,
        CaptureService.startIntent(
            context,
            previous.sensorId,
            previous.sensorName,
            previous.sensorAddress,
            continues = previous.segment,
            resumedNotice = resumedNotice,
        ),
    )

    private fun startIfPermitted(context: Context, intent: Intent): Boolean {
        var started = false
        CapturePermissions.ifPermitted(
            granted = { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED },
            start = {
                stayAwakeToStart(context)
                started = try {
                    context.startForegroundService(intent)
                    true
                } catch (e: IllegalStateException) {
                    // ForegroundServiceStartNotAllowedException, an IllegalStateException: the
                    // operating system refused a start from the background.
                    Log.w(TAG, "the operating system refused to start the capture service", e)
                    false
                }
            },
            refuse = { missing ->
                Log.w(TAG, "not starting the capture service: missing $missing")
                publish(CaptureState.Failed(context.getString(R.string.capture_failed_no_bluetooth)))
            },
        )
        return started
    }

    /**
     * Keeps the CPU awake until the capture service has had time to start and take a wake lock of its
     * own. Nothing else does once a receiver that resumes a recording returns: "it is possible that the
     * phone will sleep before the requested service is launched. To prevent this, your BroadcastReceiver
     * and Service will need to implement a separate wake lock policy" (`AlarmManager`, SDK 37 source,
     * read 2026-12-05).
     */
    private fun stayAwakeToStart(context: Context) {
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, START_WAKE_LOCK)
            .acquire(START_WAKE_LOCK_MS)
    }

    fun stop(context: Context) {
        context.startService(CaptureService.stopIntent(context))
    }

    /**
     * Starts the running capture service once more, now that the app is on screen, so that the beat
     * beep can be heard once the app is left. Nothing about the recording changes.
     *
     * Android 17 silences what an app targeting it plays in the background unless it runs a
     * foreground service "started in response to a user-initated operation or while the app is
     * visible to the user" (developer.android.com/about/versions/17/changes/bg-audio, read
     * 2026-12-05). The service of a recording that resumed by itself was started in the background;
     * started again now, it counts as started on screen (decision `0056`).
     */
    fun appOnScreen(context: Context) {
        try {
            context.startService(CaptureService.onScreenIntent(context))
        } catch (e: IllegalStateException) {
            // Refused as a start from the background, the app having been left meanwhile. Only the
            // beep in the background is at stake, and a crash would stop the recording.
            Log.w(TAG, "the operating system refused to start the capture service again", e)
        }
    }

    internal const val START_WAKE_LOCK = "Jabjotjai:start"
    private const val START_WAKE_LOCK_MS = 30_000L

    private const val TAG = "Capture"
}
