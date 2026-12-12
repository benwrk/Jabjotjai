package com.benwrk.jabjotjai.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.util.Log
import com.benwrk.jabjotjai.MainActivity
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.raw.RECORDED_STREAMS
import com.benwrk.jabjotjai.recordings.SegmentEnding
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import java.time.LocalDate

/**
 * Says that a recording stopped by any way but Stop (`docs/spec.md` 0.12 item 7, decisions `0044`
 * and `0045`), on a channel of its own, apart from the running recording's quiet one, so that it is
 * heard, and pops up while the screen is on, with a sound of the app's own (decision `0123`). A tap
 * opens the app; where the stopped recording can be resumed, Resume opens it and resumes that
 * recording, named by its segment, and no other. Starting a recording takes it away,
 * unless the start is the resume it announces, which the capture service says once it has started.
 *
 * On the same channel, and beside it, a running recording that receives nothing is said (decision
 * `0052`, [nothingReceived]), until it receives something or ends; and, as one notice with it, one
 * whose sensor reports no skin contact (decision `0072`, [noSkinContact]), until it reports contact or
 * the recording ends, and one some of whose streams send nothing (decision `0078`, [streamsMissing]),
 * until they send again or the recording ends.
 */
object StoppedNotification {
    /** A recording found stopped, with why and when, and Resume. */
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

    /**
     * A recording resumed, said by the capture service once its new segment has started. It says nothing
     * of whether its beep sounds in the background before the app is opened, which differed between
     * devices (decision `0074`).
     */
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

    /**
     * A recording the capture service ended itself, for [reason] as its `end` record has it, other
     * than Stop, and which recovery does not find to resume: its start failed, nothing was recorded in
     * it, or its file cannot be told from now.
     */
    fun ended(context: Context, reason: String, resume: String?) {
        val why = RecordingText.ending(context, SegmentEnding.Ended(reason))
        post(context, context.getString(R.string.stopped_title), context.getString(R.string.stopped_ended_text, why), resume)
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    /**
     * The running recording has received nothing since [sinceWallMs], its sensor being [connected] or not,
     * and the device's Bluetooth [bluetoothOff] or not, which is then the one thing to mend. [heard], or
     * only re-worded where it says fewer streams missing than the notice shown (decision `0095`).
     */
    fun nothingReceived(context: Context, sinceWallMs: Long, connected: Boolean, bluetoothOff: Boolean = false, heard: Boolean = true) {
        val why = when {
            bluetoothOff -> R.string.nothing_received_bluetooth_off
            connected -> R.string.nothing_received_connected
            else -> R.string.nothing_received_not_connected
        }
        post(
            context,
            context.getString(R.string.nothing_received_title, RecordingText.time(context, sinceWallMs)),
            context.getString(why),
            resume = null,
            id = NOTHING_RECEIVED_ID,
            heard = heard,
        )
    }

    /**
     * The running recording's sensor has reported no skin contact since [sinceWallMs], though it may send
     * on, as an H10 off the skin does (decision `0072`). Posted as the notice that nothing is received, so
     * one takes the other's place and both go together. [heard], or only re-worded (decision `0095`).
     */
    fun noSkinContact(context: Context, sinceWallMs: Long, heard: Boolean = true) {
        post(
            context,
            context.getString(R.string.no_skin_contact_title, RecordingText.time(context, sinceWallMs)),
            context.getString(R.string.no_skin_contact_text),
            resume = null,
            id = NOTHING_RECEIVED_ID,
            heard = heard,
        )
    }

    /**
     * The running recording has received none of [streams] since [sinceWallMs], while the others go on
     * (decision `0078`). Posted as the notice that nothing is received, so one takes the other's place and
     * both go together. [heard], or only re-worded where it says fewer streams missing than the notice
     * shown (decision `0095`).
     */
    fun streamsMissing(context: Context, streams: Set<String>, sinceWallMs: Long, heard: Boolean = true) {
        val resources = context.resources
        post(
            context,
            RecordingText.missing(resources, streams, RecordingText.time(context, sinceWallMs)),
            context.getString(R.string.streams_missing_text, RecordingText.streamNames(resources, RECORDED_STREAMS - streams, R.string.streams_and)),
            resume = null,
            id = NOTHING_RECEIVED_ID,
            heard = heard,
        )
    }

    /** Takes back the notice that nothing is received, that there is no skin contact, or that streams are missing, whichever shows. */
    fun cancelNothingReceived(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTHING_RECEIVED_ID)
    }

    private fun why(context: Context, unclean: UncleanEnd): String = RecordingText.ending(context, unclean.ending)

    /** When it stopped, with its day, as the offer to resume says it; or, with nothing to date it, when it was noted. */
    private fun at(context: Context, unclean: UncleanEnd): String =
        RecordingText.moment(context, unclean.capturedUntilWallMs ?: unclean.note.notedWallMs, LocalDate.now())

    /**
     * @param resume the segment Resume resumes the recording of, or null for no Resume
     * @param heard false to say a notice already shown again in other words, without a sound: posted with
     *   `setOnlyAlertOnce`, which plays its sound only "if the notification is not already showing"
     *   (`Notification.Builder.setOnlyAlertOnce`, SDK 37 source, read 2026-12-08), and so not posted at all
     *   once it no longer shows, as after the user swiped it away (decision `0095`)
     */
    private fun post(context: Context, title: String, text: String, resume: String?, id: Int = NOTIFICATION_ID, heard: Boolean = true) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Posted all the same, but said in the log: a notice the user has turned off is otherwise
        // silently not shown, which would read as nothing having stopped.
        if (!manager.areNotificationsEnabled()) Log.w(TAG, "notifications are off; not shown: $title")
        createChannel(context)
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
            // So that the recording's heart stays in the status bar, and a notice posted beside another is
            // heard (decision `0131`).
            .inAGroupOfItsOwn(id)
        if (!heard) {
            // Active is "posted by the calling app" and "not yet been dismissed by the user" or cancelled by
            // the app (`NotificationManager.getActiveNotifications`, SDK 37 source, read 2026-12-08).
            if (manager.activeNotifications.none { it.id == id }) {
                Log.i(TAG, "no longer shown, so not said again: $title")
                return
            }
            builder.setOnlyAlertOnce(true)
        }
        if (resume != null) {
            // Updated with each notice, as its extra names the segment to resume; through the name only the app
            // can open, the only one the app takes a resume from (decision `0144`).
            val resumeIntent = PendingIntent.getActivity(
                context,
                RESUME_REQUEST_CODE,
                MainActivity.notificationAction(context).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_RESUME, resume),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(Notification.Action.Builder(null, context.getString(R.string.resume_resume), resumeIntent).build())
        }
        manager.notify(id, builder.build())
    }

    /** Says [notice], of a recording that ended for [reason]. */
    fun ended(context: Context, reason: String, notice: EndedNotice) {
        when (notice) {
            is EndedNotice.Stopped -> stopped(context, notice.unclean)
            is EndedNotice.Ended -> ended(context, reason, notice.resume)
            is EndedNotice.NotResumed -> couldNotResume(context, notice.resume)
        }
    }

    /**
     * Creates the notices' channel, unless it is there already, and deletes the one they were posted on
     * before, once nothing shows on it. Called before each notice is posted, and whenever a segment starts,
     * so that the system's settings show the channel the next notice comes on.
     *
     * High importance, so that a notice pops up while the screen is on as well as sounding: "shows
     * everywhere, makes noise and peeks", where default importance "does not visually intrude"
     * (`NotificationManager.IMPORTANCE_HIGH`, `IMPORTANCE_DEFAULT`, SDK 37 source, read 2026-12-09). The
     * sound is the app's own, so that the notices are told apart from other apps', with a notification's
     * audio attributes. Of a channel that exists, Android takes only a new name, description or group, or
     * a lower importance: "All other fields are ignored for channels that already exist"
     * (`NotificationManager.createNotificationChannel`, same source). So what is set here is what a new
     * channel starts with, what the user changes in the settings stays, and any other change here needs a
     * new channel id (decision `0123`).
     */
    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        retireOldChannel(manager)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.stopped_channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(sound(context), attributes)
            },
        )
    }

    /**
     * The notices' sound, `res/raw/notice`, named by its type and name rather than by its id. A channel
     * keeps its sound across the app's updates and is restored from a backup, and "resource ids can change
     * on app upgrade" (`NotificationChannel.setSound`, SDK 37 source, read 2026-12-09), where
     * `android.resource://package_name/type/name` is looked up by name (`ContentResolver
     * .openAssetFileDescriptor`, same source). The name is looked up in the package the authority names,
     * which is the app's own package and its resources' alike (`applicationId` and `namespace`,
     * `app/build.gradle.kts`). Another sound is put in by replacing the file under the same name.
     */
    fun sound(context: Context): Uri {
        val resources = context.resources
        return Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.packageName)
            .appendPath(resources.getResourceTypeName(R.raw.notice))
            .appendPath(resources.getResourceEntryName(R.raw.notice))
            .build()
    }

    /**
     * Deletes the channel the notices were posted on until decision `0123`, at default importance and with
     * the device's sound, once none of the app's notifications shows on it. Deleting a channel cancels
     * what shows on it (`NotificationManagerService.deleteNotificationChannel`, AOSP android13-release and
     * android16-release, read 2026-12-09), which would take a notice that a recording stopped, and its
     * Resume, with it. A summary the system posts for a group it makes of the app's notifications is left
     * out, as the app posts none of its own. Whatever the user set on the channel is not carried over.
     *
     * Android keeps a deleted channel, and "If you create a new channel with this same id, the deleted
     * channel will be un-deleted with all of the same settings it had" (`NotificationManager
     * .deleteNotificationChannel`, SDK 37 source, read 2026-12-09), so its id is never used again.
     */
    private fun retireOldChannel(manager: NotificationManager) {
        if (manager.getNotificationChannel(RETIRED_CHANNEL_ID) == null) return
        val showing = manager.activeNotifications.any {
            it.notification.channelId == RETIRED_CHANNEL_ID && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
        }
        if (!showing) manager.deleteNotificationChannel(RETIRED_CHANNEL_ID)
    }

    /** The channel of the app's notices, which Main says is off when it is. */
    const val CHANNEL_ID = "notices"

    /** The channel the notices were posted on until decision `0123`. */
    const val RETIRED_CHANNEL_ID = "stopped"
    private const val NOTIFICATION_ID = 2
    private const val NOTHING_RECEIVED_ID = 3
    private const val OPEN_REQUEST_CODE = 10
    private const val RESUME_REQUEST_CODE = 11
    private const val TAG = "CaptureStopped"
}

/**
 * What the capture service says of a recording it ended for a reason other than Stop (decisions `0045`
 * and `0058`), decided apart from Android so it can be tested.
 */
sealed interface EndedNotice {
    /** The segment whose recording the notice's Resume resumes, which is the stop it says; null for no Resume. */
    val resume: String?

    /** That [unclean] stopped, with why, when and Resume, as recovery offers it. */
    data class Stopped(val unclean: UncleanEnd) : EndedNotice {
        override val resume: String get() = unclean.running.segment
    }

    /** That the recording ended, with Resume for the recording of [resume] if it is not null. */
    data class Ended(override val resume: String?) : EndedNotice

    /** That the recording of [resume] could not be resumed, with Resume, as a resume refused at its start is said. */
    data class NotResumed(override val resume: String) : EndedNotice

    companion object {
        /**
         * Going by what recovery [found] once the recording had ended: the stop it offers, with Resume;
         * otherwise that the recording ended, with Resume where there is a segment to resume.
         *
         * A start that never made its segment ([startFailed]) leaves remembered the segment remembered
         * before it, which recovery then finds. For a resume, that is the recording it was to continue,
         * [continues], and the notice says it could not be resumed, where it gave that recording's earlier
         * stop again, its why and when, as though no resume had been tried. Any other, as when New recording
         * could not make its file, is the recording before, which nothing ended now: the notice says only
         * that the recording ended, with nothing to resume, where it gave the one before's why, when and
         * Resume.
         */
        fun of(found: Recovery, startFailed: Boolean, continues: String?): EndedNotice {
            if (startFailed) return if (continues != null && continues == found.running?.segment) NotResumed(continues) else Ended(resume = null)
            return when (found) {
                is Recovery.Found -> Stopped(found.unclean)
                is Recovery.Failed -> Ended(resume = found.running.segment)
                Recovery.None -> Ended(resume = null)
            }
        }
    }
}
