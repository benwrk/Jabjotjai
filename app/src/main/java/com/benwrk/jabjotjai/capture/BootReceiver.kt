package com.benwrk.jabjotjai.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log

/**
 * A start-up of the device, or of only its system process: that can crash or hang and be restarted
 * with the device running on, which ends every app and cancels every alarm as a restart does.
 *
 * @param count which one it is ([count]); null if the operating system does not say
 * @param deviceWallMs when the device itself started, which a restart of only the system process
 *   leaves as it was, since `SystemClock.elapsedRealtime` counts on
 */
data class StartUp(val count: Int?, val deviceWallMs: Long, val nowWallMs: Long) {

    /**
     * Whether it came since [running] was captured, and the app has first noticed the stop in it. Of a
     * start-up that is not counted, only the device's clock tells.
     */
    fun isNewTo(running: RunningCapture): Boolean = if (count == null) {
        (running.capturingWallMs ?: 0L) <= deviceWallMs
    } else {
        running.startUp != count && running.noticedStartUp == count
    }

    /**
     * Whether it came since the app noticed that [running] had stopped, as any resume of it comes after.
     * Of a start-up that is not counted, only the device's clock tells, as for [isNewTo].
     */
    fun cameSinceNoticed(running: RunningCapture): Boolean = if (count == null) {
        (running.capturingWallMs ?: 0L) <= deviceWallMs
    } else {
        running.noticedStartUp != count
    }

    /**
     * Whether it is what stopped [unclean]: captured until at most [SHUTDOWN_MS] before, and with no
     * record kept of the process's exit, as none was for a restart on the test phone on 2026-12-01, nor
     * for one of only the system process on an emulator on 2026-12-05.
     */
    fun stopped(unclean: UncleanEnd): Boolean {
        val capturedUntilWallMs = unclean.capturedUntilWallMs ?: return false
        // Captured since the device started: only the system process restarted, which nothing dates but
        // the broadcast of it, coming now.
        val startedWallMs = if (capturedUntilWallMs > deviceWallMs) nowWallMs else deviceWallMs
        return startedWallMs - capturedUntilWallMs <= SHUTDOWN_MS && unclean.note.exit == null
    }

    companion object {
        /** How long before starting up the device may have stopped the recording to go down. */
        const val SHUTDOWN_MS = 10 * 60_000L

        fun now(context: Context): StartUp {
            val nowWallMs = System.currentTimeMillis()
            return StartUp(count(context), nowWallMs - SystemClock.elapsedRealtime(), nowWallMs)
        }

        /**
         * How many there have been: "Boot count since the device starts running API level 24"
         * (`Settings.Global.BOOT_COUNT`, SDK 37 source, read 2026-12-05). A restart of only the system
         * process counts: on an API 37 emulator on 2026-12-05 one, made with `am hang --allow-restart`,
         * took it from 8 to 9 with the uptime running on.
         */
        fun count(context: Context): Int? = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
    }
}

/**
 * What to do, once the device is unlocked after starting up, about a recording found stopped
 * (`docs/spec.md` `restart-resumes`, decisions `0044`, `0045` and `0058`), decided apart from Android so it
 * can be tested.
 */
sealed interface BootAction {
    /** Nothing new to say: no recording stopped, or its stop was noticed before this start-up, or came after it. */
    data object None : BootAction

    /** Resume [unclean], which the restart stopped, and say so. */
    data class Resume(val unclean: UncleanEnd) : BootAction

    /** Say that the restart stopped [unclean], with Resume: it could not be resumed. */
    data class NotifyRestart(val unclean: UncleanEnd) : BootAction

    /** Say that [unclean] stopped, for a reason of its own, before the device started up, with Resume. */
    data class Notify(val unclean: UncleanEnd) : BootAction

    /** Say that a recording may have stopped, which recovery could not tell: [message] says why. */
    data class NotifyUnknown(val message: String) : BootAction

    /** Say that the recording of [segment] could not be resumed, with Resume: a resume of it never made its segment. */
    data class NotResumed(val segment: String) : BootAction

    companion object {
        /**
         * Nothing unless [startUp] is new to the segment ([StartUp.isNewTo]). A stop noticed in an
         * earlier one was said then or offered since; and the boot broadcast also comes on first opening
         * the app after a force-stop (see [BootReceiver]), with no start-up since, where the offer to
         * resume says the stop. Nor is an end the app wrote itself said again. Any other stop is new, and
         * is said once, as is one that cannot be told; one the restart made is resumed where [mayStart].
         *
         * A resume that never made its segment ([RunningCapture.resumeFailed]), with a start-up since the
         * stop it resumed was noticed, was cut short by that start-up, which also took the watchdog's alarm
         * and the capture service that would otherwise say it: said as not resumed, as they say it, though
         * the stop is not new to the start-up. It went unsaid, as though the recording had resumed.
         */
        fun of(recovery: Recovery, startUp: StartUp, mayStart: Boolean): BootAction {
            recovery.running?.takeIf { it.resumeFailed && startUp.cameSinceNoticed(it) }?.let { return NotResumed(it.segment) }
            if (recovery.running?.let(startUp::isNewTo) != true) return None
            return when (recovery) {
                Recovery.None -> None
                is Recovery.Failed -> NotifyUnknown(recovery.message)
                is Recovery.Found -> when {
                    recovery.unclean.running.endReason != null -> None
                    !startUp.stopped(recovery.unclean) -> Notify(recovery.unclean)
                    mayStart -> Resume(recovery.unclean)
                    else -> NotifyRestart(recovery.unclean)
                }
            }
        }
    }
}

/**
 * Resumes a recording the device's restart stopped, as a restart is rarely meant to end one, and says
 * so; without Bluetooth, says it stopped. The broadcast
 * comes once "the user is unlocked and both device-protected and credential-protected storage can
 * accessed safely", where recordings are kept; since Android 15 also "when it is removed from the
 * Stopped state", "such as the first launch after force-stopping the app"
 * (`Intent.ACTION_BOOT_COMPLETED`, SDK 37 source, read 2026-12-01). Receiving it lets the app start
 * a foreground service: "After the device reboots and receives the" `ACTION_BOOT_COMPLETED` "intent
 * action in a broadcast receiver" (developer.android.com/develop/background-work/services/fgs/
 * restrictions-bg-start), and Android 15's types a boot receiver may not start do not include
 * `connectedDevice` (developer.android.com/about/versions/15/behavior-changes-15), both read
 * 2026-12-01.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val startUp = StartUp.now(context)
        val mayStart = CapturePermissions.REQUIRED.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        val action = BootAction.of(CaptureRecovery.find(context), startUp, mayStart)
        CaptureRecovery.actedOn(context, startUp.count)
        when (action) {
            BootAction.None -> Log.i(TAG, "nothing new stopped before this start-up")
            is BootAction.Resume -> {
                Log.i(TAG, "resuming ${action.unclean.running.segment}, stopped by a restart")
                // Said by the capture service once the new segment has started (decision `0045`).
                val notice = StoppedNotification.resumedAfterRestartText(context, action.unclean)
                if (!Capture.resume(context, action.unclean.running, resumedNotice = notice)) StoppedNotification.stoppedByRestart(context, action.unclean)
            }
            is BootAction.NotifyRestart -> {
                Log.i(TAG, "${action.unclean.running.segment} stopped by a restart; cannot resume it without Bluetooth")
                StoppedNotification.stoppedByRestart(context, action.unclean)
            }
            is BootAction.Notify -> {
                Log.i(TAG, "${action.unclean.running.segment} stopped before this start-up: ${action.unclean.cause}")
                StoppedNotification.stopped(context, action.unclean)
            }
            is BootAction.NotifyUnknown -> {
                Log.w(TAG, "cannot tell how the last segment ended: ${action.message}")
                StoppedNotification.unknown(context)
            }
            is BootAction.NotResumed -> {
                Log.i(TAG, "the resume of ${action.segment} never made its segment before this start-up")
                StoppedNotification.couldNotResume(context, action.segment)
                // Said, which also lets the failed resume go, so that no later start-up says it again.
                CaptureRecovery.stopSaid(context, action.segment)
            }
        }
    }

    private companion object {
        // Not "BootReceiver", which the device maker's own boot receiver logs under.
        const val TAG = "CaptureBoot"
    }
}
