package com.benwrk.jabjotjai.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log

/**
 * What to do, once the device is unlocked after starting up, about a recording found stopped
 * (`docs/spec.md` 0.12 item 7, decisions `0044` and `0045`), decided apart from Android so it can be
 * tested.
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

    companion object {
        /**
         * A stop noticed before the device started up at [bootWallMs], whose note was written then,
         * was said then or offered since, and a stop whose last line came after the start-up was
         * made since: the boot broadcast also comes on first opening the app after a force-stop (see
         * [BootReceiver]), and the offer to resume says that. Otherwise the stop is new, and is said
         * once. The restart made it only if its last line came within [SHUTDOWN_MS] before the
         * start-up and the operating system kept no record of the process's exit, as it kept none
         * for a restart on the test phone on 2026-12-01; then it is resumed where [mayStart].
         */
        fun of(recovery: Recovery, bootWallMs: Long, mayStart: Boolean): BootAction {
            val unclean = (recovery as? Recovery.Found)?.unclean ?: return None
            if (unclean.note.notedWallMs < bootWallMs) return None
            val lastWallMs = unclean.note.lastLine?.wallMs
            if (lastWallMs != null && lastWallMs > bootWallMs) return None
            val byRestart = lastWallMs != null && bootWallMs - lastWallMs <= SHUTDOWN_MS && unclean.note.exit == null
            return when {
                byRestart && mayStart -> Resume(unclean)
                byRestart -> NotifyRestart(unclean)
                else -> Notify(unclean)
            }
        }

        /** How long before starting up the device may have stopped the recording to go down. */
        const val SHUTDOWN_MS = 10 * 60_000L
    }
}

/**
 * Resumes a recording the device's restart stopped, as a restart is rarely meant to end one (the
 * owner's choice, 2026-12-01), and says so; without Bluetooth, says it stopped. The broadcast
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
        val bootWallMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val mayStart = CapturePermissions.REQUIRED.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        when (val action = BootAction.of(CaptureRecovery.find(context), bootWallMs, mayStart)) {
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
        }
    }

    private companion object {
        // Not "BootReceiver", which the device maker's own boot receiver logs under.
        const val TAG = "CaptureBoot"
    }
}
