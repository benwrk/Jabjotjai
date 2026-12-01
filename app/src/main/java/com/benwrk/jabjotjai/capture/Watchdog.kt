package com.benwrk.jabjotjai.capture

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log

/**
 * Notices a recording that stopped while nothing of the app was running to notice (`docs/spec.md`
 * 0.12 item 7, decision `0044`). While a segment is captured, an alarm is kept [ARM_AHEAD_MS] ahead,
 * moved on every minute; Stop cancels it. If it ever goes off, the process that kept moving it is
 * gone, and [WatchdogReceiver] looks at what recovery finds.
 *
 * The alarm is inexact and allowed while idle, so it needs no permission and goes off in Doze, but
 * late: the system "will not dispatch these alarms more than about every minute", and "when in
 * low-power idle modes this duration may be significantly longer, such as 15 minutes"
 * (`AlarmManager.setAndAllowWhileIdle`, SDK 37 source, read 2026-12-01).
 */
object Watchdog {
    /** How far ahead the alarm is kept: well past the minute between moves, so a busy minute does not set it off. */
    const val ARM_AHEAD_MS = 5 * 60_000L

    fun arm(context: Context) {
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ARM_AHEAD_MS, alarm(context))
    }

    fun disarm(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarm(context))
    }

    private fun alarm(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, WatchdogReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** What the watchdog does about what recovery found, decided apart from Android so it can be tested. */
sealed interface WatchdogAction {
    /** Nothing stopped: a recording runs in this process, or none is remembered. */
    data object None : WatchdogAction

    /** Resume [unclean], which stopped for a reason nobody chose, and say so. */
    data class Resume(val unclean: UncleanEnd) : WatchdogAction

    /** Say that [unclean] stopped, with Resume. */
    data class Notify(val unclean: UncleanEnd) : WatchdogAction

    /** Say that a recording may have stopped, which recovery could not tell: [message] says why. */
    data class NotifyUnknown(val message: String) : WatchdogAction

    companion object {
        /**
         * Resumes only a stop the app would resume by itself (`StopCause.resumesByItself`: the
         * operating system, an update), and only where it [mayStart] the capture service from the
         * background; anything else is said, never resumed, since a crash resumed could crash again
         * and Force stop or the task manager was usually meant (the owner's choice, 2026-12-01).
         */
        fun of(recovery: Recovery, mayStart: Boolean): WatchdogAction = when (recovery) {
            Recovery.None -> None
            is Recovery.Found -> if (recovery.unclean.resumesByItself && mayStart) Resume(recovery.unclean) else Notify(recovery.unclean)
            is Recovery.Failed -> NotifyUnknown(recovery.message)
        }
    }
}

/**
 * Where the watchdog's alarm arrives. It may start the capture service from the background only as
 * an app the user let run unrestricted: "The user turns off battery optimizations for your app" is
 * an exemption from the restriction (developer.android.com/develop/background-work/services/fgs/
 * restrictions-bg-start, read 2026-12-01). With Bluetooth too, which the service needs.
 */
class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val power = context.getSystemService(PowerManager::class.java)
        val mayStart = power.isIgnoringBatteryOptimizations(context.packageName) &&
            CapturePermissions.REQUIRED.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        when (val action = WatchdogAction.of(CaptureRecovery.find(context), mayStart)) {
            WatchdogAction.None -> Log.i(TAG, "nothing stopped")
            is WatchdogAction.Resume -> {
                Log.i(TAG, "resuming ${action.unclean.running.segment}, stopped: ${action.unclean.cause}")
                Capture.resume(context, action.unclean.running)
                StoppedNotification.resumed(context, action.unclean)
            }
            is WatchdogAction.Notify -> {
                Log.i(TAG, "${action.unclean.running.segment} stopped: ${action.unclean.cause}")
                StoppedNotification.stopped(context, action.unclean)
            }
            is WatchdogAction.NotifyUnknown -> {
                Log.w(TAG, "cannot tell how the last segment ended: ${action.message}")
                StoppedNotification.unknown(context)
            }
        }
    }

    private companion object {
        const val TAG = "Watchdog"
    }
}
