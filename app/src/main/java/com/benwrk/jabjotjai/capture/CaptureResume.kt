package com.benwrk.jabjotjai.capture

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.content.edit
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.raw.receivedAt
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.recordings.StartUpCounts
import java.io.File
import java.io.IOException

/**
 * The segment being captured, as remembered across the app's process dying (decision `0013`), or the
 * last one, if its recording can be resumed.
 *
 * @param pid the process capturing it, so the operating system's record of that process's own exit
 *   can be found among the app's ([exitOf]); null when it was remembered before the pid was
 * @param endReason why the app ended it itself, other than Stop, as the `end` record has it; null
 *   while it is captured, and for one the app did not end
 * @param capturingWallMs when it was last known to be captured, kept up every minute, since its file
 *   gets no new line for as long as its sensor stays away
 * @param startUp the device's start-up it was captured in, or the latest the boot receiver has acted on
 *   since ([StartUp.count])
 * @param noticedStartUp the start-up in which the app first noticed that it had stopped, or could not
 *   tell; null until it does
 * @param stopSaid whether its stop has been said, by the watchdog or by the capture service the operating
 *   system re-created, whichever came first, so that the other does not say it again
 * @param previous the segment remembered before this one, kept beside it from its start until its first
 *   minute or its end, so that a process killed before its file holds its first line leaves that one
 *   remembered, and offered, as a start that cannot make its file does (decision `0111`)
 * @param resumeFailed whether a resume of it was started and never made its segment, so that what is said
 *   of it next is that it could not be resumed, whether or not its stop had been said. Set on the copy kept
 *   beside the resuming segment as its [previous], so that it holds once recovery remembers that copy
 *   again, and cleared once said ([CaptureRecovery.stopSaid]).
 * @param stopRequested whether Stop was asked for it, written before its ending started, so that a process
 *   ended before the ending was done leaves it stopped by the user, never resumed or offered (decision
 *   `0139`)
 */
data class RunningCapture(
    val segment: String,
    val file: File,
    val sensorId: String,
    val sensorName: String,
    val sensorAddress: String,
    val pid: Int? = null,
    val endReason: String? = null,
    val capturingWallMs: Long? = null,
    val startUp: Int? = null,
    val noticedStartUp: Int? = null,
    val stopSaid: Boolean = false,
    val previous: RunningCapture? = null,
    val resumeFailed: Boolean = false,
    val stopRequested: Boolean = false,
)

/** Remembers the segment being captured in shared preferences, from its start until Stop ends it, or its recording is declined or resumed. */
object RunningCaptureStore {
    private const val PREFERENCES_FILE = "capture"

    /**
     * The key the segment is stored under: its name before decision `0022`, kept because a
     * recording may be running on a device that stored it so.
     */
    private const val SEGMENT = "session"

    private const val FILE = "file"
    private const val SENSOR_ID = "sensor_id"
    private const val SENSOR_NAME = "sensor_name"
    private const val SENSOR_ADDRESS = "sensor_address"

    /** The capturing process's id; absent from what an earlier version remembered. */
    private const val PID = "pid"

    private const val END_REASON = "end_reason"
    private const val CAPTURING_WALL_MS = "capturing_wall_ms"
    private const val START_UP = "start_up"
    private const val NOTICED_START_UP = "noticed_start_up"
    private const val STOP_SAID = "stop_said"
    private const val RESUME_FAILED = "resume_failed"
    private const val STOP_REQUESTED = "stop_requested"

    /** Before each key of the segment kept as [RunningCapture.previous]. */
    private const val PREVIOUS = "previous_"

    private val KEYS = listOf(
        SEGMENT,
        FILE,
        SENSOR_ID,
        SENSOR_NAME,
        SENSOR_ADDRESS,
        PID,
        END_REASON,
        CAPTURING_WALL_MS,
        START_UP,
        NOTICED_START_UP,
        STOP_SAID,
        RESUME_FAILED,
        STOP_REQUESTED,
    )

    fun save(context: Context, running: RunningCapture) {
        // Written at once (commit, not apply): the process may be killed a moment later, which is
        // the point.
        context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).edit(commit = true) {
            // So that nothing of an earlier segment is left among this one's: "the clear is done first"
            // (SharedPreferences.Editor.clear, SDK 37 source, read 2026-12-05).
            clear()
            put(running, prefix = "")
            // One level only: what was kept beside the previous one is not kept again.
            running.previous?.let { put(it, prefix = PREVIOUS) }
        }
    }

    private fun SharedPreferences.Editor.put(running: RunningCapture, prefix: String) {
        putString(prefix + SEGMENT, running.segment)
        putString(prefix + FILE, running.file.path)
        putString(prefix + SENSOR_ID, running.sensorId)
        putString(prefix + SENSOR_NAME, running.sensorName)
        putString(prefix + SENSOR_ADDRESS, running.sensorAddress)
        running.pid?.let { putInt(prefix + PID, it) }
        running.endReason?.let { putString(prefix + END_REASON, it) }
        running.capturingWallMs?.let { putLong(prefix + CAPTURING_WALL_MS, it) }
        running.startUp?.let { putInt(prefix + START_UP, it) }
        running.noticedStartUp?.let { putInt(prefix + NOTICED_START_UP, it) }
        if (running.stopSaid) putBoolean(prefix + STOP_SAID, true)
        if (running.resumeFailed) putBoolean(prefix + RESUME_FAILED, true)
        if (running.stopRequested) putBoolean(prefix + STOP_REQUESTED, true)
    }

    /**
     * Remembers [running], a segment starting, with the segment remembered until now kept beside it as its
     * [RunningCapture.previous], in the one commit, so that no moment has the one remembered without the
     * other. Where [running] resumes that segment ([continues] it), the copy kept is marked
     * [RunningCapture.resumeFailed]: remembered again, it is a resume that did not happen.
     */
    fun starting(context: Context, running: RunningCapture, continues: String?) {
        val kept = load(context)?.let { it.copy(previous = null, resumeFailed = it.segment == continues) }
        save(context, running.copy(previous = kept))
    }

    /**
     * The remembered segment is still being captured, at [wallMs]. Written in the background (apply),
     * so a slow write does not hold up the capture thread, which calls it every minute; one lost leaves
     * the minute before. The segment kept beside it from its start goes with the first: by then its file
     * has long held its header, synced within about two seconds of being written (`RawWriter`).
     */
    fun stillCapturing(context: Context, wallMs: Long) {
        context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).edit {
            putLong(CAPTURING_WALL_MS, wallMs)
            for (key in KEYS) remove(PREVIOUS + key)
        }
    }

    /**
     * Stop was asked for the remembered segment, the one being captured: written at once (commit), before
     * its ending starts, as the process may end during it (decision `0139`).
     */
    fun stopRequested(context: Context) {
        context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).edit(commit = true) { putBoolean(STOP_REQUESTED, true) }
    }

    fun load(context: Context): RunningCapture? {
        val preferences = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)
        return preferences.running(prefix = "")?.copy(previous = preferences.running(prefix = PREVIOUS))
    }

    private fun SharedPreferences.running(prefix: String): RunningCapture? = RunningCapture(
        segment = getString(prefix + SEGMENT, null) ?: return null,
        file = File(getString(prefix + FILE, null) ?: return null),
        sensorId = getString(prefix + SENSOR_ID, null) ?: return null,
        sensorName = getString(prefix + SENSOR_NAME, null) ?: return null,
        sensorAddress = getString(prefix + SENSOR_ADDRESS, null) ?: return null,
        pid = intOrNull(prefix + PID),
        endReason = getString(prefix + END_REASON, null),
        capturingWallMs = if (contains(prefix + CAPTURING_WALL_MS)) getLong(prefix + CAPTURING_WALL_MS, 0) else null,
        startUp = intOrNull(prefix + START_UP),
        noticedStartUp = intOrNull(prefix + NOTICED_START_UP),
        stopSaid = getBoolean(prefix + STOP_SAID, false),
        resumeFailed = getBoolean(prefix + RESUME_FAILED, false),
        stopRequested = getBoolean(prefix + STOP_REQUESTED, false),
    )

    private fun SharedPreferences.intOrNull(key: String): Int? = if (contains(key)) getInt(key, 0) else null

    fun clear(context: Context) {
        context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).edit(commit = true) { clear() }
    }
}

/**
 * The names an ending note stores for Android's reasons for a process ending
 * (`ApplicationExitInfo.REASON_*`): each constant's name without its `REASON_` prefix, as
 * `docs/raw-format.md` defines. Android has no public way to name a reason
 * (`ApplicationExitInfo.reasonCodeToString` is `@hide`, SDK 37 source, read 2026-11-28), so the
 * names are written out here, once, each beside the constant it names.
 */
object ExitReasons {
    /** The stored name of reason [code], or `UNKNOWN_<code>` for one this build cannot name. */
    fun name(code: Int): String = when (code) {
        ApplicationExitInfo.REASON_UNKNOWN -> "UNKNOWN"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        ApplicationExitInfo.REASON_FREEZER -> "FREEZER"
        ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> "PACKAGE_STATE_CHANGE"
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "PACKAGE_UPDATED"
        ApplicationExitInfo.REASON_MEMORY_LIMITER -> "MEMORY_LIMITER"
        ApplicationExitInfo.REASON_ANOMALY -> "ANOMALY"
        else -> "UNKNOWN_$code"
    }
}

/**
 * How a segment that Stop did not end was stopped, as far as the operating system's record of the
 * process exit tells, or the `end` record the app wrote itself, and whether it [resumesByItself]: when
 * the operating system ended the process for its own reasons, for an update, and for a crash or an ANR,
 * which [UncleanEnd.resumesByItself] holds back straight after another (decision `0139`). Everything
 * else (Force stop or removal from Recents, a stopped device user, a revoked permission, an end the app
 * wrote itself, or no record at all) is offered instead: the user chose it, resuming could repeat it, or
 * the cause is unknown.
 */
enum class StopCause(val resumesByItself: Boolean) {
    /**
     * The operating system ended the process for its own reasons: a signal, low memory, excessive or
     * anomalous resource use, the freezer, or Android 17's limit on an app's memory. The limit and the
     * anomaly are API 37.2's `REASON_MEMORY_LIMITER`, "killed because it exceeded the system memory
     * limits", and `REASON_ANOMALY`, "violated a system resource anomaly rule and was terminated"
     * (developer.android.com/reference/android/app/ApplicationExitInfo, read 2026-12-05). Like
     * excessive resource use, an anomaly may come again after a resume, but each resume keeps what
     * is recorded until then, where not resuming loses the rest of the night.
     */
    OPERATING_SYSTEM(true),

    /** The app was updated. */
    UPDATED(true),

    /**
     * The user stopped the app (`USER_REQUESTED`): "clicked the "Force stop" button of the
     * application in the Settings, or removed the application away from Recents"
     * (`ApplicationExitInfo`, SDK 37 source, read 2026-12-01). Before Android 14 the same reason was
     * also given for an update ("Prior to" Android 14, "one of the uses of this reason was to indicate
     * that an app was killed due to it being updated", same), so there an update reads as this, and
     * is offered rather than resumed.
     */
    FORCE_STOPPED(false),

    /**
     * The device's user the app ran as was stopped (`USER_STOPPED`): "the user it is running as on
     * devices with multiple users, was stopped" (same). Not the task manager, as this was once taken
     * to be: removing the app from Recents is [FORCE_STOPPED].
     */
    DEVICE_USER_STOPPED(false),

    /**
     * One of the app's runtime permissions changed (`PERMISSION_CHANGE`): "killed due to a runtime
     * permission change" (`ApplicationExitInfo`, SDK 37 source, read 2026-12-01). Seen on the test
     * phone on 2026-12-01 when Bluetooth was revoked during a recording.
     */
    PERMISSION_CHANGED(false),

    /**
     * The app was put to sleep or disabled (`PACKAGE_STATE_CHANGE`): "killed because the app was
     * disabled, or any of its component states have changed without DONT_KILL_APP"
     * (`ApplicationExitInfo`, SDK 37 source, read 2026-12-01). One UI 9 gave this reason, described
     * as "change com.benwrk.jabjotjai", when the app was put in Deep sleeping apps during a recording
     * on the test phone on 2026-12-01; the app changes no component state of its own. Not resumed:
     * the app stays asleep until it is opened (decision `0047`).
     */
    PUT_TO_SLEEP(false),

    /**
     * A crash, a native crash or an ANR, which the user may have closed through Android's dialog. It
     * resumes by itself once, since the screens share the process with capture and a crash of any of them
     * ends the recording, but not straight after another, which would make a loop (decision `0139`).
     */
    CRASHED(true),

    /** The app ended the segment itself when capturing failed, such as when a write did. */
    CAPTURING_FAILED(false),

    /**
     * The operating system stopped the capture service, and the app ended the segment: One UI's
     * Restricted battery setting does this a minute after the app leaves the screen (decision `0047`).
     */
    SERVICE_STOPPED(false),

    /** Any other reason, one this build cannot name, or no record of the exit at all. */
    UNKNOWN(false),
    ;

    companion object {
        /**
         * The cause [exit] records, decided on [ProcessExit.reasonCode], the number the operating
         * system delivered, rather than on the name this app stored beside it.
         */
        fun of(exit: ProcessExit?): StopCause = when (exit?.reasonCode) {
            ApplicationExitInfo.REASON_SIGNALED, ApplicationExitInfo.REASON_LOW_MEMORY -> OPERATING_SYSTEM
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE, ApplicationExitInfo.REASON_FREEZER -> OPERATING_SYSTEM
            ApplicationExitInfo.REASON_MEMORY_LIMITER, ApplicationExitInfo.REASON_ANOMALY -> OPERATING_SYSTEM
            ApplicationExitInfo.REASON_OTHER -> if (exit.description.orEmpty().contains(MEMORY_LIMITER)) OPERATING_SYSTEM else UNKNOWN

            ApplicationExitInfo.REASON_PACKAGE_UPDATED -> UPDATED
            ApplicationExitInfo.REASON_USER_REQUESTED -> FORCE_STOPPED
            ApplicationExitInfo.REASON_USER_STOPPED -> DEVICE_USER_STOPPED
            ApplicationExitInfo.REASON_PERMISSION_CHANGE -> PERMISSION_CHANGED
            ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> PUT_TO_SLEEP
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR -> CRASHED
            else -> UNKNOWN
        }

        /** The cause of an end the app wrote itself for [reason], as the `end` record has it, other than Stop. */
        fun ofEnd(reason: String): StopCause = if (reason == CaptureService.STOP_SERVICE_DESTROYED) SERVICE_STOPPED else CAPTURING_FAILED

        /**
         * What marks a stop for going over the app's memory limit before API 37.2 gave it a reason of
         * its own: "`getReason()` returns `REASON_OTHER` and `getDescription()` contains
         * `"MemoryLimiter:AnonSwap"` along with other information" (developer.android.com/about/
         * versions/17/behavior-changes-all, read 2026-12-05). Only its first word is looked for, as a
         * description comes with "no guarantees that the format is stable"
         * (`ApplicationExitInfo.getDescription`, read the same day).
         */
        private const val MEMORY_LIMITER = "MemoryLimiter"
    }
}

/**
 * A segment that ended by any way but Stop, whose recording can be resumed: without its `end` record,
 * as noted afterwards, or ended by the app itself, for [RunningCapture.endReason].
 *
 * @param note the ending note beside the segment's file; for one with its `end` record, which has
 *   none, what that record says in its place, written nowhere ([of])
 * @param continuesCrash whether the segment it continues ended by a crash or an ANR too, which for one that
 *   did so itself makes two in a row ([CaptureRecovery.continuesCrash])
 */
data class UncleanEnd(val running: RunningCapture, val note: EndingNote, val continuesCrash: Boolean = false) {
    val cause: StopCause get() = running.endReason?.let(StopCause::ofEnd) ?: StopCause.of(note.exit)

    /**
     * Whether the app resumes it by itself: as its cause does, but for a crash straight after another, or one
     * whose resume never made its segment, as when the resumed start crashed too: either would make a loop
     * (decision `0139`).
     */
    val resumesByItself: Boolean get() = cause.resumesByItself && !(cause == StopCause.CRASHED && (continuesCrash || running.resumeFailed))

    /**
     * When it is last known to have been captured: at its last line or, while it waited for its sensor
     * and wrote none, at the minute kept up meanwhile. Null if neither is known.
     */
    val capturedUntilWallMs: Long? get() = listOfNotNull(note.lastLine?.wallMs, running.capturingWallMs).maxOrNull()

    /** How the segment ended, for saying so. */
    val ending: SegmentEnding get() = running.endReason?.let(SegmentEnding::Ended) ?: SegmentEnding.Noted(note)

    companion object {
        /** [running] as ended by its `end` record [end]: null if Stop ended it, which leaves nothing to resume. */
        fun of(running: RunningCapture, end: EndRecord): UncleanEnd? = if (end.reason == CaptureService.STOP_BY_USER) {
            null
        } else {
            UncleanEnd(
                running.copy(endReason = end.reason),
                EndingNote(segment = running.segment, notedWallMs = end.wallMs, lastLine = Stamp(end.wallMs, end.monoNs)),
            )
        }
    }
}

/** What looking for a segment that ended by any way but Stop found. */
sealed interface Recovery {
    /** The remembered segment it is about, or null for [None]. */
    val running: RunningCapture?

    /** None is remembered, Stop ended it, or this process is capturing it. */
    data object None : Recovery {
        override val running get() = null
    }

    /** A segment whose recording can be resumed, its note written if it has no `end` record. */
    data class Found(val unclean: UncleanEnd) : Recovery {
        override val running get() = unclean.running
    }

    /**
     * Whether the remembered segment ended could not be told: [message] says what could not be read
     * or written, and [noteUnwritten] whether it was the note of how it ended that could not be
     * written, as on a device too full for it, rather than its file or its note that could not be read.
     */
    data class Failed(val message: String, override val running: RunningCapture, val noteUnwritten: Boolean = false) : Recovery
}

/**
 * Keeps a look for an unfinished segment away from the segment this process is capturing. Such a
 * look takes the remembered segment for one the app did not end whenever its file has no `end`
 * record, which is just as true while a segment is starting, being captured or being ended. From
 * [hold], before the segment is remembered, until [release], once it has ended, [unlessHeld] does
 * nothing. One lock covers all three, so a look already under way when [hold] is called finishes
 * before it returns, and the segment is remembered only after.
 */
internal class RecoveryGuard {
    private var held = false

    @Synchronized
    fun hold() {
        held = true
    }

    /** Runs [then], such as forgetting the segment, before a look can see it again. */
    @Synchronized
    fun release(then: () -> Unit = {}) {
        then()
        held = false
    }

    @Synchronized
    fun <T : Any> unlessHeld(look: () -> T?): T? = if (held) null else look()
}

/**
 * Looks for a remembered segment that Stop did not end. One whose file has no `end` record gets a
 * note beside it of how it ended (`docs/raw-format.md`, "The ending note"). While this process is
 * capturing a segment, from [hold] to [release], [find] finds nothing.
 */
object CaptureRecovery {
    private const val TAG = "CaptureRecovery"

    /** Visible to tests, which hold its lock to keep a look under way for as long as they need. */
    @VisibleForTesting
    internal val guard = RecoveryGuard()

    fun ending(file: File): File = RawFiles.endingNote(file)

    /** A segment is starting in this process: [find] finds nothing until [release]. */
    fun hold() = guard.hold()

    /** This process captures no segment any more: it did not start one, or [stopped] or [ended] says how it ended. */
    fun release() = guard.release()

    /**
     * Stop could not write the `end` record of the segment this process captured: it stays remembered, for
     * [find] to note and offer, as before decision `0139`: its mark that Stop was asked for goes.
     */
    fun stopUnwritten(context: Context) = guard.release {
        // As one this process did not end, not as stopped by the user, which [find] lets go: its ending ran,
        // and only the `end` record could not be written.
        RunningCaptureStore.load(context)?.takeIf { it.stopRequested }?.let { RunningCaptureStore.save(context, it.copy(stopRequested = false)) }
    }

    /** Stop ended the segment this process captured, its `end` record written: it is forgotten. */
    fun stopped(context: Context) = guard.release { RunningCaptureStore.clear(context) }

    /**
     * The segment this process captured ended for [reason], other than Stop: it stays remembered, for
     * [find] to offer. The reason is kept with it, since a full disk can keep it out of the file. It was
     * captured, so the segment kept beside it from its start goes.
     */
    fun ended(context: Context, reason: String) = guard.release {
        RunningCaptureStore.load(context)?.let { RunningCaptureStore.save(context, it.copy(endReason = reason, previous = null)) }
    }

    /**
     * Forgets the remembered segment if it is the one [declined], and returns whether it did. Asked
     * of the segment remembered now, not taken from what a screen last read: the recording may have
     * been resumed since, and forgetting the new segment would leave its own stop unnoticed. While
     * one is being captured, nothing is forgotten.
     */
    fun forget(context: Context, declined: (RunningCapture) -> Boolean): Boolean = guard.unlessHeld {
        RunningCaptureStore.load(context)?.takeIf(declined)?.let { RunningCaptureStore.clear(context) }
    } != null

    /** The start-up [count] has been acted on for the remembered segment: a boot broadcast yet to come in it is no start-up. */
    fun actedOn(context: Context, count: Int?) {
        guard.unlessHeld { RunningCaptureStore.load(context)?.let { RunningCaptureStore.save(context, it.copy(startUp = count)) } }
    }

    /**
     * The stop of [segment] has been said, by the watchdog or by the capture service the operating system
     * re-created ([RunningCapture.stopSaid]), if it is still the segment remembered. Both run on the main
     * thread of the one process, so one has said it before the other looks. A resume of it that did not
     * happen ([RunningCapture.resumeFailed]) has been said with it.
     */
    fun stopSaid(context: Context, segment: String) {
        guard.unlessHeld {
            RunningCaptureStore.load(context)?.takeIf { it.segment == segment }?.let {
                RunningCaptureStore.save(context, it.copy(stopSaid = true, resumeFailed = false))
            }
        }
    }

    /**
     * The segment that ended by any way but Stop, its note written if it needs one and has none yet;
     * [Recovery.None] if there is none, or while this process is running one; [Recovery.Failed] if
     * its file or note could not be read or written, so whether it ended cannot be told.
     */
    fun find(context: Context): Recovery = guard.unlessHeld { look(context) } ?: Recovery.None

    private fun look(context: Context): Recovery {
        // Nothing is being captured, so a notice that a recording receives nothing (decision `0052`) was
        // left by a process killed while it showed, and would pass that recording off as still running.
        StoppedNotification.cancelNothingReceived(context)
        val remembered = segmentRemembered(context) ?: return Recovery.None
        // Stop was asked for it and its process ended before the ending was done: stopped by the user.
        if (remembered.stopRequested) return stoppedByUser(context, remembered)
        val startUp = StartUp.count(context)
        val changed = when {
            // Found for the first time. It holds its first line, so nothing need be kept beside it any longer.
            remembered.noticedStartUp == null -> remembered.copy(noticedStartUp = startUp, previous = null)
            // Remembered by version 0.12 or earlier, which kept no start-up count, and found already. It
            // stopped before this version was installed, so no start-up since made its stop, and it is
            // taken as captured in the start-up it was first found in. Without that, the boot broadcast
            // that comes as the app is opened after a force-stop took it for a stop new to that start-up,
            // and said it again beside the offer.
            remembered.startUp == null -> remembered.copy(startUp = remembered.noticedStartUp)
            else -> null
        }
        changed?.let { RunningCaptureStore.save(context, it) }
        val running = changed ?: remembered
        // The start-up a new note is written in is kept beside the segment's start-up, not in the note
        // (decision `0120`), once the note is whole.
        val writeNote: (File, String) -> Unit = { note, text ->
            note.writeText(text)
            if (startUp != null) StartUpCounts.noted(context, running.segment, startUp)
        }
        return when (val inspected = inspect(running.file, running.segment, System.currentTimeMillis(), writeNote) { lastExit(context, it, running.pid) }) {
            is Inspection.Ended -> {
                val unclean = UncleanEnd.of(running, inspected.end)
                // Stop ended it after all, and only forgetting it was cut short.
                if (unclean == null) RunningCaptureStore.clear(context)
                unclean?.let { Recovery.Found(it) } ?: Recovery.None
            }

            is Inspection.Unclean -> {
                Log.i(TAG, "${running.segment} ended without its end record: ${inspected.note.exit?.reason ?: "no exit record"}")
                Recovery.Found(unclean(running, inspected.note))
            }

            is Inspection.Failed -> {
                Log.w(TAG, "cannot tell how ${running.segment} ended: ${inspected.message}")
                Recovery.Failed(inspected.message, running, inspected.noteUnwritten)
            }
        }
    }

    /**
     * The remembered segment, if its file holds one. One whose file is missing or holds no complete first
     * line holds nothing recorded: it stopped before its header was written, its process killed or its
     * start failed, or its file has gone since. A file left with no complete first line is deleted, as a
     * start that cannot write its header deletes it (`SegmentCapture.startIn`), and the segment kept beside
     * it ([RunningCapture.previous]) is remembered again and looked at in its place, as a resume that did
     * not happen where the start was its resume ([RunningCapture.resumeFailed]); with none kept, nothing is
     * remembered (decision `0111`).
     */
    private fun segmentRemembered(context: Context): RunningCapture? {
        val remembered = RunningCaptureStore.load(context) ?: return null
        if (SegmentCapture.isSegment(remembered.file)) return remembered
        if (remembered.file.isFile && !remembered.file.delete()) Log.w(TAG, "cannot delete ${remembered.file.name}, which holds no first line")
        val previous = remembered.previous
        if (previous == null) {
            RunningCaptureStore.clear(context)
            return null
        }
        Log.i(TAG, "${remembered.segment} stopped before its first line; ${previous.segment} is remembered again, its resume failed: ${previous.resumeFailed}")
        RunningCaptureStore.save(context, previous)
        // Kept with nothing beside it, so this looks once more at most.
        return segmentRemembered(context)
    }

    /**
     * [running], which ended without its `end` record as [note] says: for a crash or an ANR, with whether
     * the segment it continues ended by one too ([continuesCrash]), which keeps it from resuming by itself
     * (decision `0139`).
     */
    internal fun unclean(running: RunningCapture, note: EndingNote): UncleanEnd {
        val stopped = UncleanEnd(running, note)
        return if (stopped.cause == StopCause.CRASHED) stopped.copy(continuesCrash = continuesCrash(running.file)) else stopped
    }

    /**
     * Whether the segment that [file]'s segment continues ended by a crash or an ANR, as the ending note
     * beside its file says. Not where that cannot be told: the file continues none, the one it continues is
     * not there or its note cannot be read, or the app ended that one itself, which an `end` record or why
     * it could not write one says, its note then telling only how the process ended later.
     */
    internal fun continuesCrash(file: File): Boolean = try {
        val continues = RawReader(file).header()?.continues
        val earlier = continues?.let { File(file.parentFile, it + RawFiles.SUFFIX) }
        val note = earlier?.takeUnless { RawFiles.unwrittenEnd(it).exists() }?.let(RawFiles::endingNote)?.takeIf { it.isFile }
        note?.readText()?.trim()?.let(RawCodec::decodeEnding)?.let { StopCause.of(it.exit) == StopCause.CRASHED } == true
    } catch (e: IOException) {
        false
    }

    /**
     * [remembered], whose Stop was asked for and whose process ended before the Stop's ending was done, as
     * the user stopped it (decision `0139`): never resumed or offered, but forgotten, as a Stop forgets it,
     * with the count of start-ups kept for it (decision `0120`). Its file, if it has no `end` record, is
     * noted as any such file is.
     */
    private fun stoppedByUser(context: Context, remembered: RunningCapture): Recovery {
        val inspected = inspect(remembered.file, remembered.segment, System.currentTimeMillis()) { lastExit(context, it, remembered.pid) }
        Log.i(TAG, "${remembered.segment} was being stopped by the user when its process ended: ${inspected::class.simpleName}")
        StartUpCounts.forget(context, listOf(remembered.segment))
        RunningCaptureStore.clear(context)
        return Recovery.None
    }

    /** What [inspect] found in a remembered segment's file. */
    internal sealed interface Inspection {
        data class Ended(val end: EndRecord) : Inspection
        data class Unclean(val note: EndingNote) : Inspection

        /** See [Recovery.Failed]. */
        data class Failed(val message: String, val noteUnwritten: Boolean = false) : Inspection
    }

    /**
     * Whether [file] ended with its `end` record, and if not, the ending note beside it: the one
     * already there, or a new one written now with [exitAfter]'s record of how the process ended
     * after the segment's start. The last lines are decoded as the file's header says (decision
     * `0006`). A header, file or note that cannot be read, or a note that cannot be written, is a
     * failure, which leaves no note, and only a note that cannot be written is marked
     * [Inspection.Failed.noteUnwritten]; an existing note is never written over.
     */
    internal fun inspect(
        file: File,
        segment: String,
        notedWallMs: Long,
        write: (File, String) -> Unit = { note, text -> note.writeText(text) },
        exitAfter: (startWallMs: Long?) -> ProcessExit?,
    ): Inspection = try {
        val reader = RawReader(file)
        val header = reader.header()
        val lines = if (header == null) emptyList() else reader.lastLines().map { it.decoded }
        val noteFile = ending(file)
        val end = lines.firstNotNullOfOrNull { (it as? RawLine.Record)?.record as? EndRecord }
        when {
            end != null -> Inspection.Ended(end)
            noteFile.isFile -> RawCodec.decodeEnding(noteFile.readText().trim())?.let { Inspection.Unclean(it) }
                ?: Inspection.Failed("the ending note ${noteFile.name} cannot be read")

            else -> {
                val note = EndingNote(
                    segment = segment,
                    notedWallMs = notedWallMs,
                    lastLine = lines.asReversed().firstNotNullOfOrNull { (it as? RawLine.Record)?.record?.receivedAt() },
                    exit = exitAfter(header?.start?.wallMs),
                )
                try {
                    write(noteFile, RawCodec.encode(note) + "\n")
                    Inspection.Unclean(note)
                } catch (e: IOException) {
                    // As on a full disk. Part of a note would be taken for one that cannot be read, and
                    // the recording would not be offered even once there is space again.
                    noteFile.delete()
                    Inspection.Failed(e.message ?: e.toString(), noteUnwritten = true)
                }
            }
        }
    } catch (e: IOException) {
        Inspection.Failed(e.message ?: e.toString())
    }

    /**
     * The operating system's record of how the process that captured the segment ended, if it kept
     * one: the exits it recorded for the app, chosen among by [exitOf].
     */
    private fun lastExit(context: Context, startWallMs: Long?, pid: Int?): ProcessExit? {
        val recorded = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(context.packageName, 0, EXITS_READ)
            .map { RecordedExit(it.pid, ProcessExit(ExitReasons.name(it.reason), it.reason, it.timestamp, it.description)) }
        return exitOf(recorded, startWallMs, pid)
    }

    /** One of the app's process exits as the operating system recorded it, and which process it was. */
    internal data class RecordedExit(val pid: Int, val exit: ProcessExit)

    /**
     * Among [recorded], newest first as the operating system returns them
     * (`ActivityManager.getHistoricalProcessExitReasons`, SDK 37 source, read 2026-12-01), the exit
     * after [startWallMs] of the process [pid] that captured the segment; or, with no pid
     * remembered, the newest exit after it. Not simply the newest: on the test phone on 2026-12-01
     * an update killed the capturing process with `PACKAGE_UPDATED`, and 263 ms later a process
     * start it cut short was recorded too, as `OTHER`, "[INVALID START]", which the newest-first
     * choice took for the segment's end, so the recording was not resumed.
     */
    internal fun exitOf(recorded: List<RecordedExit>, startWallMs: Long?, pid: Int?): ProcessExit? {
        val after = recorded.filter { startWallMs == null || it.exit.wallMs >= startWallMs }
        return (if (pid == null) after.firstOrNull() else after.firstOrNull { it.pid == pid })?.exit
    }

    /** How many of the app's latest exits are read: enough to reach past the restarts after one. */
    private const val EXITS_READ = 16
}
