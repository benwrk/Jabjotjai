package com.benwrk.jabjotjai.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log

/**
 * What to do, once the device is unlocked after starting up, about a recording the restart stopped
 * (`docs/spec.md` 0.12 item 7, decision `0044`), decided apart from Android so it can be tested.
 */
sealed interface BootAction {
    /** No recording was running when the device went down. */
    data object None : BootAction

    /** Resume [unclean], and say so. */
    data class Resume(val unclean: UncleanEnd) : BootAction

    /** Say that [unclean] stopped when the device restarted, with Resume. */
    data class Notify(val unclean: UncleanEnd) : BootAction

    companion object {
        /**
         * The restart stopped a recording only if its last line came before the device started up
         * at [bootWallMs], and within [SHUTDOWN_MS] of it. The broadcast also comes when the app
         * is first opened after a force-stop (see [BootReceiver]), and then the last line is after
         * the start-up; a recording stopped longer before is left to the offer to resume, as are
         * the ones whose last line is unknown.
         */
        fun of(recovery: Recovery, bootWallMs: Long, mayStart: Boolean): BootAction {
            val unclean = (recovery as? Recovery.Found)?.unclean ?: return None
            val lastWallMs = unclean.note.lastLine?.wallMs ?: return None
            if (lastWallMs > bootWallMs || bootWallMs - lastWallMs > SHUTDOWN_MS) return None
            return if (mayStart) Resume(unclean) else Notify(unclean)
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
            BootAction.None -> Log.i(TAG, "no recording was stopped by a restart")
            is BootAction.Resume -> {
                Log.i(TAG, "resuming ${action.unclean.running.segment}, stopped by a restart")
                Capture.resume(context, action.unclean.running)
                StoppedNotification.resumedAfterRestart(context, action.unclean)
            }
            is BootAction.Notify -> {
                Log.i(TAG, "${action.unclean.running.segment} stopped by a restart; cannot resume it without Bluetooth")
                StoppedNotification.stoppedByRestart(context, action.unclean)
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
