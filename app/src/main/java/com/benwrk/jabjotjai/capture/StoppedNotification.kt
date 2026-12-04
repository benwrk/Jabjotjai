package com.benwrk.jabjotjai.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import java.time.LocalDate

/**
 * Says that a recording stopped by any way but Stop (`docs/spec.md` 0.12 item 7, decisions `0044`
 * and `0045`), on a channel of its own, apart from the running recording's quiet one, so that it is
 * heard. A tap opens the app; where the stopped recording can be resumed, Resume opens it and
 * resumes that recording, named by its segment, and no other. Starting a recording takes it away,
 * unless the start is the resume it announces, which the capture service says once it has started.
 *
 * On the same channel, and beside it, a running recording that receives nothing is said (decision
 * `0052`, [nothingReceived]), until it receives something or ends.
 */
object StoppedNotification {
    /** A recording the watchdog found stopped, with why and when, and Resume. */
    fun stopped(context: Context, unclean: UncleanEnd) {
        val text = context.getString(R.string.stopped_text, why(context, unclean), at(context, unclean))
        post(context, context.getString(R.string.stopped_title), text, resume = unclean.running.segment)
    }

    /** What to say once [unclean] has been resumed by the watchdog, for the capture service to post. */
    fun resumedText(context: Context, unclean: UncleanEnd): String =
        context.getString(R.string.stopped_resumed_text, why(context, unclean), at(context, unclean))

    /** What to say once [unclean], which the device's restart stopped, has been resumed. */
    fun resumedAfterRestartText(context: Context, unclean: UncleanEnd): String =
        context.getString(R.string.stopped_restart_resumed_text, at(context, unclean))

    /** A recording resumed, said by the capture service once its new segment has started. */
    fun resumed(context: Context, text: String) {
        post(context, context.getString(R.string.stopped_resumed_title), text, resume = null)
    }

    /** A resume that did not start, of the recording [segment] continues, with Resume. */
    fun couldNotResume(context: Context, segment: String) {
        post(context, context.getString(R.string.stopped_title), context.getString(R.string.stopped_not_resumed_text), resume = segment)
    }

    /** A recording the device's restart stopped, which could not be resumed, with Resume. */
    fun stoppedByRestart(context: Context, unclean: UncleanEnd) {
        post(
            context,
            context.getString(R.string.stopped_title),
            context.getString(R.string.stopped_restart_text, at(context, unclean)),
            resume = unclean.running.segment,
        )
    }

    /** A recording that may have stopped: whether it did could not be read. */
    fun unknown(context: Context) {
        post(context, context.getString(R.string.stopped_unknown_title), context.getString(R.string.stopped_unknown_text), resume = null)
    }

    /** A recording the capture service ended itself, for [reason] as its `end` record has it, other than Stop. */
    fun ended(context: Context, reason: String) {
        val why = RecordingText.ending(context, SegmentEnding.Ended(reason))
        post(context, context.getString(R.string.stopped_title), context.getString(R.string.stopped_ended_text, why), resume = null)
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    /** The running recording has received nothing since [sinceWallMs], its sensor being [connected] or not. */
    fun nothingReceived(context: Context, sinceWallMs: Long, connected: Boolean) {
        post(
            context,
            context.getString(R.string.nothing_received_title, RecordingText.time(context, sinceWallMs)),
            context.getString(if (connected) R.string.nothing_received_connected else R.string.nothing_received_not_connected),
            resume = null,
            id = NOTHING_RECEIVED_ID,
        )
    }

    fun cancelNothingReceived(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTHING_RECEIVED_ID)
    }

    private fun why(context: Context, unclean: UncleanEnd): String = RecordingText.ending(context, SegmentEnding.Noted(unclean.note))

    /** When it stopped, with its day, as the offer to resume says it; or, with no line to date it, when it was noted. */
    private fun at(context: Context, unclean: UncleanEnd): String =
        RecordingText.moment(context, unclean.note.lastLine?.wallMs ?: unclean.note.notedWallMs, LocalDate.now())

    /** @param resume the segment Resume resumes the recording of, or null for no Resume */
    private fun post(context: Context, title: String, text: String, resume: String?, id: Int = NOTIFICATION_ID) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // One left by a process killed while it showed speaks of a recording that has since stopped.
        if (id == NOTIFICATION_ID) manager.cancel(NOTHING_RECEIVED_ID)
        // Posted all the same, but said in the log: a notice the user has turned off is otherwise
        // silently not shown, which would read as nothing having stopped.
        if (!manager.areNotificationsEnabled()) Log.w(TAG, "notifications are off; not shown: $title")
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
        if (resume != null) {
            // Updated with each notice, as its extra names the segment to resume.
            val resumeIntent = PendingIntent.getActivity(
                context,
                RESUME_REQUEST_CODE,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_RESUME, resume),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(Notification.Action.Builder(null, context.getString(R.string.resume_resume), resumeIntent).build())
        }
        manager.notify(id, builder.build())
    }

    /** The channel of the notices that a recording stopped, which Main says is off when it is. */
    const val CHANNEL_ID = "stopped"
    private const val NOTIFICATION_ID = 2
    private const val NOTHING_RECEIVED_ID = 3
    private const val OPEN_REQUEST_CODE = 10
    private const val RESUME_REQUEST_CODE = 11
    private const val TAG = "CaptureStopped"
}
