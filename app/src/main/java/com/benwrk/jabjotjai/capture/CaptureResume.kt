package com.benwrk.jabjotjai.capture

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.EndingNote
import com.benwrk.jabjotjai.raw.ProcessExit
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.RawFiles
import com.benwrk.jabjotjai.raw.RawLine
import com.benwrk.jabjotjai.raw.RawReader
import com.benwrk.jabjotjai.raw.receivedAt
import java.io.File
import java.io.IOException

/**
 * The segment being captured, as remembered across the app's process dying (decision `0013`), with
 * the [pid] of the process capturing it, so the operating system's record of that process's own
 * exit can be found among the app's ([exitOf]); null when it was remembered before the pid was.
 */
data class RunningCapture(val segment: String, val file: File, val sensorId: String, val sensorName: String, val sensorAddress: String, val pid: Int? = null)

/** Remembers the segment being captured in shared preferences, from its start until it ends properly. */
object RunningCaptureStore {
    private const val PREFERENCES_FILE = "capture"

    /**
     * The key the segment is stored under: its name before decision `0022`, kept because a
     * recording may be running on a device that stored it so.
     */
    private const val SEGMENT = "session"

    /** The capturing process's id; absent from what an earlier version remembered. */
    private const val PID = "pid"

    fun save(context: Context, running: RunningCapture) {
        // Written at once (commit, not apply): the process may be killed a moment later, which is
        // the point.
        context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE).edit(commit = true) {
            putString(SEGMENT, running.segment)
            putString("file", running.file.path)
            putString("sensor_id", running.sensorId)
            putString("sensor_name", running.sensorName)
            putString("sensor_address", running.sensorAddress)
            if (running.pid != null) putInt(PID, running.pid) else remove(PID)
        }
    }

    fun load(context: Context): RunningCapture? {
        val preferences = context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)
        return RunningCapture(
            segment = preferences.getString(SEGMENT, null) ?: return null,
            file = File(preferences.getString("file", null) ?: return null),
            sensorId = preferences.getString("sensor_id", null) ?: return null,
            sensorName = preferences.getString("sensor_name", null) ?: return null,
            sensorAddress = preferences.getString("sensor_address", null) ?: return null,
            pid = if (preferences.contains(PID)) preferences.getInt(PID, 0) else null,
        )
    }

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
 * How a segment the app did not end was stopped, as far as the operating system's record of the
 * process exit tells, and whether it [resumesByItself]: only when the operating system ended the
 * process for its own reasons, or for an update. Everything else (Force stop or removal from
 * Recents, a stopped device user, a crash, a revoked permission, or no record at all) is offered
 * instead: the user chose it, resuming could repeat it, or the cause is unknown.
 */
enum class StopCause(val resumesByItself: Boolean) {
    /**
     * The operating system ended the process for its own reasons: a signal, low memory, excessive or
     * anomalous resource use, the freezer, or Android 17's limit on an app's memory.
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

    /** A crash, a native crash or an ANR. */
    CRASHED(false),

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

/** A segment that ended without its `end` record, as noted afterwards. */
data class UncleanEnd(val running: RunningCapture, val note: EndingNote) {
    val cause: StopCause get() = StopCause.of(note.exit)
    val resumesByItself: Boolean get() = cause.resumesByItself
}

/** What looking for a segment the app did not end found. */
sealed interface Recovery {
    /** The remembered segment it is about, or null for [None]. */
    val running: RunningCapture?

    /** No remembered segment was left unfinished, or this process is capturing it. */
    data object None : Recovery {
        override val running get() = null
    }

    /** A segment that ended without its `end` record, its note written. */
    data class Found(val unclean: UncleanEnd) : Recovery {
        override val running get() = unclean.running
    }

    /**
     * Whether the remembered segment ended could not be told: [message] says what could not be read
     * or written.
     */
    data class Failed(val message: String, override val running: RunningCapture) : Recovery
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
 * Looks, when the app runs again, for a remembered segment whose file has no `end` record, and
 * notes how it ended beside it (`docs/raw-format.md`, "The ending note"). While this process is
 * capturing a segment, from [hold] to [release], [find] finds nothing.
 */
object CaptureRecovery {
    private const val TAG = "CaptureRecovery"

    private val guard = RecoveryGuard()

    fun ending(file: File): File = RawFiles.endingNote(file)

    /** A segment is starting in this process: [find] finds nothing until [release]. */
    fun hold() = guard.hold()

    /**
     * The segment this process captured has ended: forgotten if its `end` record was written ([ended]),
     * otherwise left remembered, for [find] to note and offer as one the app did not end.
     */
    fun release(context: Context, ended: Boolean) = guard.release { if (ended) RunningCaptureStore.clear(context) }

    /**
     * Forgets the remembered segment if it is the one [declined], and returns whether it did. Asked
     * of the segment remembered now, not taken from what a screen last read: the recording may have
     * been resumed since, and forgetting the new segment would leave its own stop unnoticed. While
     * one is being captured, nothing is forgotten.
     */
    fun forget(context: Context, declined: (RunningCapture) -> Boolean): Boolean = guard.unlessHeld {
        RunningCaptureStore.load(context)?.takeIf(declined)?.let { RunningCaptureStore.clear(context) }
    } != null

    /**
     * The segment that ended uncleanly, its note written if it was not already; [Recovery.None] if
     * there is none, or while this process is running one; [Recovery.Failed] if its file or note
     * could not be read or written, so whether it ended cannot be told.
     */
    fun find(context: Context): Recovery = guard.unlessHeld { look(context) } ?: Recovery.None

    private fun look(context: Context): Recovery {
        // Nothing is being captured, so a notice that a recording receives nothing (decision `0052`) was
        // left by a process killed while it showed, and would pass that recording off as still running.
        StoppedNotification.cancelNothingReceived(context)
        val running = RunningCaptureStore.load(context) ?: return Recovery.None
        if (!running.file.isFile) {
            // Remembered, but stopped before its file was made: nothing was recorded.
            RunningCaptureStore.clear(context)
            return Recovery.None
        }
        return when (val inspected = inspect(running.file, running.segment, System.currentTimeMillis()) { lastExit(context, it, running.pid) }) {
            Inspection.Ended -> {
                // It ended properly after all, and only forgetting it was cut short.
                RunningCaptureStore.clear(context)
                Recovery.None
            }

            is Inspection.Unclean -> {
                Log.i(TAG, "${running.segment} ended without its end record: ${inspected.note.exit?.reason ?: "no exit record"}")
                Recovery.Found(UncleanEnd(running, inspected.note))
            }

            is Inspection.Failed -> {
                Log.w(TAG, "cannot tell how ${running.segment} ended: ${inspected.message}")
                Recovery.Failed(inspected.message, running)
            }
        }
    }

    /** What [inspect] found in a remembered segment's file. */
    internal sealed interface Inspection {
        data object Ended : Inspection
        data class Unclean(val note: EndingNote) : Inspection
        data class Failed(val message: String) : Inspection
    }

    /**
     * Whether [file] ended with its `end` record, and if not, the ending note beside it: the one
     * already there, or a new one written now with [exitAfter]'s record of how the process ended
     * after the segment's start. The last lines are decoded as the file's header says (decision
     * `0006`). A header, file or note that cannot be read, or a note that cannot be written, is a
     * failure; an existing note is never written over.
     */
    internal fun inspect(file: File, segment: String, notedWallMs: Long, exitAfter: (startWallMs: Long?) -> ProcessExit?): Inspection = try {
        val reader = RawReader(file)
        val header = reader.header()
        val lines = if (header == null) emptyList() else reader.lastLines().map { it.decoded }
        val noteFile = ending(file)
        when {
            lines.any { it is RawLine.Record && it.record is EndRecord } -> Inspection.Ended
            noteFile.isFile -> RawCodec.decodeEnding(noteFile.readText().trim())?.let { Inspection.Unclean(it) }
                ?: Inspection.Failed("the ending note ${noteFile.name} cannot be read")

            else -> {
                val note = EndingNote(
                    segment = segment,
                    notedWallMs = notedWallMs,
                    lastLine = lines.asReversed().firstNotNullOfOrNull { (it as? RawLine.Record)?.record?.receivedAt() },
                    exit = exitAfter(header?.start?.wallMs),
                )
                noteFile.writeText(RawCodec.encode(note) + "\n")
                Inspection.Unclean(note)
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
