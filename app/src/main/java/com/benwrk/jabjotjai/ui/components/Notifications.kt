package com.benwrk.jabjotjai.ui.components

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CaptureService
import com.benwrk.jabjotjai.capture.StoppedNotification
import kotlinx.serialization.Serializable

/**
 * What of the app's notifications is off (`docs/spec.md` `notifications-panel`, decision `0046`): the
 * permission, which hides every one, or the channel of the running recording, or of the notices
 * that a recording stopped. A channel not made yet is on: it is made on its first notification.
 * [answered] says whether the user has answered about notifications at all: refused the permission when
 * the app asked, been seen to give it, or turned a channel off (decision `0142`).
 */
@Serializable
data class NotificationsOff(val permission: Boolean, val running: Boolean, val stopped: Boolean, val answered: Boolean = true) {
    /**
     * Whether these are a new install's notifications, never answered: Main then asks for them as a neutral
     * step, not with the warning that they are off, since nothing has been lost yet (decision `0142`).
     */
    val firstAsk: Boolean get() = !answered

    /** Whether a recording is not seen while it runs. */
    val hidesRunning: Boolean get() = permission || running

    /** Whether a recording that stops is not said. */
    val hidesStopped: Boolean get() = permission || stopped

    /** What is lost, in a sentence. */
    @get:StringRes
    val loss: Int get() = when {
        hidesRunning && hidesStopped -> R.string.notifications_off_both
        hidesRunning -> R.string.notifications_off_running
        else -> R.string.notifications_off_stopped
    }

    companion object {
        /**
         * What is off, given whether notifications are [permitted] and the channels' importances, and whether the
         * permission was [answeredBefore], refused when the app asked or seen given; null when nothing is. A
         * channel turned off is an answer, whatever else was.
         */
        fun of(permitted: Boolean, runningImportance: Int?, stoppedImportance: Int?, answeredBefore: Boolean = true): NotificationsOff? {
            val running = runningImportance == NotificationManager.IMPORTANCE_NONE
            val stopped = stoppedImportance == NotificationManager.IMPORTANCE_NONE
            return NotificationsOff(permission = !permitted, running = running, stopped = stopped, answered = answeredBefore || running || stopped)
                .takeIf { it.permission || it.running || it.stopped }
        }

        /** What is off for this app now; null when nothing is. */
        fun of(context: Context): NotificationsOff? {
            val manager = context.getSystemService(NotificationManager::class.java)
            val permitted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
                manager.areNotificationsEnabled()
            return of(
                permitted,
                manager.getNotificationChannel(CaptureService.CHANNEL_ID)?.importance,
                manager.getNotificationChannel(StoppedNotification.CHANNEL_ID)?.importance,
                answeredBefore = NotificationRefusals.of(context) > 0 || NotificationRefusals.everAllowed(context),
            )
        }
    }
}

/**
 * What of the app's notifications is off, looked at again whenever the screen comes back, as from the settings.
 * The permission seen given is remembered, so that taken back later it is warned of, not asked for as on a new
 * install.
 */
@Composable
fun rememberNotificationsOff(): NotificationsOff? {
    val context = LocalContext.current
    var off by remember { mutableStateOf(NotificationsOff.of(context)) }
    LifecycleResumeEffect(context) {
        if (NotificationsOff.of(context)?.permission != true) NotificationRefusals.allowed(context)
        off = NotificationsOff.of(context)
        onPauseOrDispose {}
    }
    return off
}

/**
 * Turns on what [NotificationsOff] says is off, as far as the app can: Android's dialog for the
 * permission while it still shows it, and otherwise the settings page for what is off. Android stops
 * showing its dialog once the user "taps Deny for a specific permission more than once"
 * (developer.android.com/training/permissions/requesting, read 2026-12-01), so the refusals the app
 * sees are counted; one given before the app asked on its own, with Bluetooth, is not, and then a tap
 * or two shows nothing before the settings open. Before a start, the app asks through
 * [com.benwrk.jabjotjai.ui.StartQuestions] instead, which goes on to the start once answered.
 */
@Composable
fun rememberTurnOnNotifications(): (off: NotificationsOff) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) NotificationRefusals.count(context)
    }
    return { off ->
        if (off.permission && NotificationRefusals.of(context) < NotificationRefusals.SHOWN_UNTIL) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings(context, off)
        }
    }
}

/**
 * The settings page for what is off: a channel's own, when only one is, otherwise the app's notifications;
 * where the device has neither, the app's own page in the settings ([openFirstOf]).
 */
internal fun openNotificationSettings(context: Context, off: NotificationsOff) {
    val channel = when {
        off.permission || (off.running && off.stopped) -> null
        off.running -> CaptureService.CHANNEL_ID
        else -> StoppedNotification.CHANNEL_ID
    }
    val intent = if (channel != null) {
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, channel)
    } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    }
    openFirstOf(context, intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName), appSettings(context))
}

/**
 * How often the user has refused the notification permission when the app asked, and whether it was ever seen
 * given, kept across launches.
 */
internal object NotificationRefusals {
    private const val FILE = "notifications"
    private const val KEY = "refusals"
    private const val KEY_ALLOWED = "allowed"

    /** Android shows its dialog until it has been refused this often. */
    const val SHOWN_UNTIL = 2

    fun of(context: Context): Int = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY, 0)

    fun count(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putInt(KEY, of(context) + 1) }

    /** Whether the permission was ever seen given. */
    fun everAllowed(context: Context): Boolean = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ALLOWED, false)

    /** The permission seen given: once is enough. */
    fun allowed(context: Context) {
        if (!everAllowed(context)) context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_ALLOWED, true) }
    }
}
