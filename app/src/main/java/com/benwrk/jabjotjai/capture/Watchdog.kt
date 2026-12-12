package com.benwrk.jabjotjai.capture

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log

/**
 * Notices a recording that stopped while nothing of the app was running to notice (`docs/spec.md`
 * 0.12 item 7, decisions `0044` and `0045`). While a segment is captured, an alarm is kept
 * [ARM_AHEAD_MS] ahead, moved on every [MOVE_EVERY_MS] by the capture loop; any end the capture
 * service sees cancels it, and so does a force-stop: "the system also cancels all pending intents
 * when the app enters the stopped state" (developer.android.com/about/versions/15/
 * behavior-changes-all, read 2026-12-01). If it goes off, the process that kept moving it is gone,
 * and [WatchdogReceiver] looks at what recovery finds.
 *
 * Where the app may schedule exact alarms, which it may when the user let it run unrestricted, the
 * alarm is exact: it goes off "at a nearly precise time in the future, even if battery-saving
 * measures are in effect" (developer.android.com/develop/background-work/services/alarms/schedule),
 * and exact alarms need the permission "unless the app is exempt from battery restrictions"
 * (`AlarmManager.setExactAndAllowWhileIdle`, SDK 37 source), both read 2026-12-01. Otherwise it is
 * inexact, which needs no permission and goes off in Doze, but later: within the window the system
 * gives it, 3m45s on the test phone on 2026-12-01, and later still while idle.
 *
 * It is not the alarm that lets the app start the capture service from the background, though
 * `setExactAndAllowWhileIdle` (same) says alarms set so "will be allowed to start a foreground
 * service even if the app is in the background". The app holds neither exact-alarm permission, so
 * its alarm is exact only through the power-save allowlist, and such an alarm is given no right to
 * start one: "We grant temporary allow-list to allow-while-idle alarms but without FGS capability.
 * ... Note that apps that are in either of the power-save allow-lists do not need it"
 * (`AlarmManagerService`, the binder's `set`, AOSP android16-release and android17-release, read
 * 2026-12-09). Being on the allowlist is what allows the start, which is why [mayStartCapture]
 * requires it.
 */
object Watchdog {
    /** How far ahead the alarm is kept: well past the time between moves, so a busy minute does not set it off. */
    const val ARM_AHEAD_MS = 5 * 60_000L

    /** How often the capture loop moves it on. */
    const val MOVE_EVERY_MS = 60_000L

    // Lint's MissingPermission assumes SCHEDULE_EXACT_ALARM, which the app does not declare: the exact
    // alarm is set only where canScheduleExactAlarms() says it may, which an app on the power-save
    // exemption list may without it ("only if they have the SCHEDULE_EXACT_ALARM permission or they
    // are on the device's power-save exemption list", AlarmManager.canScheduleExactAlarms, SDK 37
    // source, read 2026-12-01), and a SecurityException falls back to the inexact alarm.
    @SuppressLint("MissingPermission")
    fun arm(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val at = SystemClock.elapsedRealtime() + ARM_AHEAD_MS
        if (alarms.canScheduleExactAlarms()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarm(context))
                return
            } catch (e: SecurityException) {
                // The right to it went between asking and setting: the inexact alarm below.
                Log.w(TAG, "cannot set an exact alarm", e)
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarm(context))
    }

    fun disarm(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarm(context))
    }

    /**
     * Whether the app may start the capture service from the background when the alarm goes off: only
     * on the power-save allowlist, which "The user turns off battery optimizations for your app" exempts
     * (developer.android.com/develop/background-work/services/fgs/restrictions-bg-start, read
     * 2026-12-01), not through the alarm (see [Watchdog]); and holding Bluetooth, which the service
     * needs. The allowlist is asked through [AlarmManager.canScheduleExactAlarms], which for an app
     * holding neither exact-alarm permission, as this one, is true only on it (see [arm]).
     */
    fun mayStartCapture(context: Context): Boolean =
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() &&
            CapturePermissions.REQUIRED.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private const val TAG = "CaptureWatchdog"

    private fun alarm(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, WatchdogReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/**
 * What the watchdog does about what recovery found, and so does the capture service when the operating
 * system re-creates it, decided apart from Android so it can be tested.
 */
sealed interface WatchdogAction {
    /** Nothing stopped: a recording runs in this process, or none is remembered. */
    data object None : WatchdogAction

    /** The stop found has been said already, by the watchdog or the re-created capture service, whichever came first. */
    data object Said : WatchdogAction

    /** Resume [unclean], which stopped for a reason nobody chose, and say so. */
    data class Resume(val unclean: UncleanEnd) : WatchdogAction {
        /** Whether its stop has been said already, so that its resume is to be said too. */
        val stopSaid: Boolean get() = unclean.running.stopSaid
    }

    /** Say that [unclean] stopped, with Resume. */
    data class Notify(val unclean: UncleanEnd) : WatchdogAction

    /** Say that the recording of [segment] may have stopped, which recovery could not tell: [message] says why. */
    data class NotifyUnknown(val message: String, val segment: String) : WatchdogAction

    /** Say that the recording of [segment] could not be resumed, with Resume: a resume of it never made its segment. */
    data class NotResumed(val segment: String) : WatchdogAction

    companion object {
        /**
         * Resumes only a stop the app would resume by itself (`UncleanEnd.resumesByItself`: the operating
         * system, an update, a crash or an ANR but not one straight after another, decision `0139`), and only
         * where it [mayStart] the capture service from the background; anything else is said, never resumed,
         * since a crash straight after a crash could go on crashing, and Force stop or removing the app from
         * Recents was usually meant. A stop already said
         * ([RunningCapture.stopSaid]) is not said again: the watchdog and the capture service the
         * operating system re-created can each find it, minutes apart. A resume of it that never made its
         * segment ([RunningCapture.resumeFailed]) is said, said or not, as a resume whose file cannot be
         * made is: where the stop was said, nothing was said of it, as though it had resumed, and where
         * it was not, the earlier stop's why and when were said as though new.
         */
        fun of(recovery: Recovery, mayStart: Boolean): WatchdogAction = when (recovery) {
            Recovery.None -> None
            is Recovery.Found -> when {
                recovery.unclean.resumesByItself && mayStart -> Resume(recovery.unclean)
                recovery.unclean.running.resumeFailed -> NotResumed(recovery.unclean.running.segment)
                recovery.unclean.running.stopSaid -> Said
                else -> Notify(recovery.unclean)
            }
            is Recovery.Failed -> when {
                recovery.running.resumeFailed -> NotResumed(recovery.running.segment)
                recovery.running.stopSaid -> Said
                else -> NotifyUnknown(recovery.message, recovery.running.segment)
            }
        }
    }
}

/**
 * Where the watchdog's alarm arrives (decision `0044`). A resume it makes is said by the capture
 * service once the new segment has started; one the operating system refused is said as stopped,
 * with Resume (decision `0045`).
 */
class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val action = WatchdogAction.of(CaptureRecovery.find(context), Watchdog.mayStartCapture(context))) {
            WatchdogAction.None -> Log.i(TAG, "nothing stopped")
            WatchdogAction.Said -> Log.i(TAG, "the stop found has been said already")
            is WatchdogAction.Resume -> {
                Log.i(TAG, "resuming ${action.unclean.running.segment}, stopped: ${action.unclean.cause}")
                val started = Capture.resume(context, action.unclean.running, resumedNotice = StoppedNotification.resumedText(context, action.unclean))
                if (!started) {
                    StoppedNotification.stopped(context, action.unclean)
                    CaptureRecovery.stopSaid(context, action.unclean.running.segment)
                }
            }
            is WatchdogAction.Notify -> {
                Log.i(TAG, "${action.unclean.running.segment} stopped: ${action.unclean.cause}")
                StoppedNotification.stopped(context, action.unclean)
                CaptureRecovery.stopSaid(context, action.unclean.running.segment)
            }
            is WatchdogAction.NotifyUnknown -> {
                Log.w(TAG, "cannot tell how the last segment ended: ${action.message}")
                StoppedNotification.unknown(context)
                CaptureRecovery.stopSaid(context, action.segment)
            }
            is WatchdogAction.NotResumed -> {
                Log.i(TAG, "a resume of ${action.segment} never made its segment")
                StoppedNotification.couldNotResume(context, action.segment)
                CaptureRecovery.stopSaid(context, action.segment)
            }
        }
    }

    private companion object {
        // Not "Watchdog", which the operating system's own watchdog logs under.
        const val TAG = "CaptureWatchdog"
    }
}
