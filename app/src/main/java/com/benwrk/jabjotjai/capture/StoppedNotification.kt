package com.benwrk.jabjotjai.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import java.time.LocalDate

/**
 * Says that a recording stopped by any way but Stop (`docs/spec.md` 0.12 item 7, decision `0044`),
 * on a channel of its own, apart from the running recording's quiet one, so that it is heard. A tap
 * opens the app; where a stopped recording can be resumed, Resume opens it and resumes it. Starting
 * a recording again takes it away.
 */
object StoppedNotification {
    /** A recording the watchdog found stopped, with why and when, and Resume. */
    fun stopped(context: Context, unclean: UncleanEnd) {
        val text = context.getString(R.string.stopped_text, why(context, unclean), at(context, unclean))
        post(context, context.getString(R.string.stopped_title), text, resume = true)
    }

    /** A recording the watchdog found stopped and resumed. */
    fun resumed(context: Context, unclean: UncleanEnd) {
        val text = context.getString(R.string.stopped_resumed_text, why(context, unclean), at(context, unclean))
        post(context, context.getString(R.string.stopped_resumed_title), text, resume = false)
    }

    /** A recording the device's restart stopped, resumed once the device was unlocked. */
    fun resumedAfterRestart(context: Context, unclean: UncleanEnd) {
        val text = context.getString(R.string.stopped_restart_resumed_text, at(context, unclean))
        post(context, context.getString(R.string.stopped_resumed_title), text, resume = false)
    }

    /** A recording the device's restart stopped, which could not be resumed, with Resume. */
    fun stoppedByRestart(context: Context, unclean: UncleanEnd) {
        post(context, context.getString(R.string.stopped_title), context.getString(R.string.stopped_restart_text, at(context, unclean)), resume = true)
    }

    /** A recording that may have stopped: whether it did could not be read. */
    fun unknown(context: Context) {
        post(context, context.getString(R.string.stopped_unknown_title), context.getString(R.string.stopped_unknown_text), resume = false)
    }

    /** A recording the capture service ended itself, for [reason] as its `end` record has it, other than Stop. */
    fun ended(context: Context, reason: String) {
        val why = RecordingText.ending(context, SegmentEnding.Ended(reason))
        post(context, context.getString(R.string.stopped_title), context.getString(R.string.stopped_ended_text, why), resume = false)
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    private fun why(context: Context, unclean: UncleanEnd): String = RecordingText.ending(context, SegmentEnding.Noted(unclean.note))

    /** When it stopped, with its day, as the offer to resume says it; or, with no line to date it, when it was noted. */
    private fun at(context: Context, unclean: UncleanEnd): String =
        RecordingText.moment(context, unclean.note.lastLine?.wallMs ?: unclean.note.notedWallMs, LocalDate.now())

    private fun post(context: Context, title: String, text: String, resume: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.stopped_channel_name), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context,
            OPEN_REQUEST_CODE,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_capture)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
        if (resume) {
            val resumeIntent = PendingIntent.getActivity(
                context,
                RESUME_REQUEST_CODE,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_RESUME, true),
                PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(Notification.Action.Builder(null, context.getString(R.string.resume_resume), resumeIntent).build())
        }
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    private const val CHANNEL_ID = "stopped"
    private const val NOTIFICATION_ID = 2
    private const val OPEN_REQUEST_CODE = 10
    private const val RESUME_REQUEST_CODE = 11
}
