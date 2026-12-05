package com.benwrk.jabjotjai.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Whether an update stopped it, and so lately at [nowWallMs] that its recording is resumed unasked, when
 * the app is told of the update or opened. A stop can have been said and left for days, the strap long
 * off, and resuming it then would count all that time as the recording's (decision `0058`).
 */
fun UncleanEnd.updatedLately(nowWallMs: Long): Boolean {
    val stoppedWallMs = capturedUntilWallMs ?: return false
    return cause == StopCause.UPDATED && nowWallMs - stoppedWallMs <= RESUME_AFTER_UPDATE_MS
}

/** How long after an update stopped a recording it still resumes by itself. */
internal const val RESUME_AFTER_UPDATE_MS = 60 * 60_000L

/**
 * Resumes the recording an app update interrupted. Installing an update ends the app's process,
 * and the operating system then sends the updated app `ACTION_MY_PACKAGE_REPLACED`, receiving which
 * is listed as an exemption that allows starting a foreground service from the background
 * (developer.android.com/develop/background-work/services/fgs/restrictions-bg-start, read
 * 2026-11-27). Decision `0013`.
 */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // Finds nothing if the service has already resumed the recording, or is resuming it, in
        // this process.
        when (val found = CaptureRecovery.find(context)) {
            is Recovery.Found -> {
                val resumes = found.unclean.updatedLately(System.currentTimeMillis())
                Log.i(TAG, "updated; recording to resume: ${found.unclean.running.segment}, by itself: $resumes")
                if (resumes && !Capture.resume(context, found.unclean.running)) StoppedNotification.stopped(context, found.unclean)
            }
            // Shown again when the app is next opened, which looks once more.
            is Recovery.Failed -> Log.w(TAG, "updated; cannot tell how the last segment ended: ${found.message}")
            Recovery.None -> Log.i(TAG, "updated; no recording to resume")
        }
    }

    private companion object {
        const val TAG = "UpdateReceiver"
    }
}
