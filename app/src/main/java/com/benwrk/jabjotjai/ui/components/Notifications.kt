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
 * What of the app's notifications is off (`docs/spec.md` 0.12 item 10, decision `0046`): the
 * permission, which hides every one, or the channel of the running recording, or of the notices
 * that a recording stopped. A channel not made yet is on: it is made on its first notification.
 */
@Serializable
data class NotificationsOff(val permission: Boolean, val running: Boolean, val stopped: Boolean) {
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
        /** What is off, given whether notifications are [permitted] and the channels' importances; null when nothing is. */
        fun of(permitted: Boolean, runningImportance: Int?, stoppedImportance: Int?): NotificationsOff? = NotificationsOff(
            permission = !permitted,
            running = runningImportance == NotificationManager.IMPORTANCE_NONE,
            stopped = stoppedImportance == NotificationManager.IMPORTANCE_NONE,
        ).takeIf { it.permission || it.running || it.stopped }

        /** What is off for this app now; null when nothing is. */
        fun of(context: Context): NotificationsOff? {
            val manager = context.getSystemService(NotificationManager::class.java)
            val permitted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
                manager.areNotificationsEnabled()
            return of(
                permitted,
                manager.getNotificationChannel(CaptureService.CHANNEL_ID)?.importance,
                manager.getNotificationChannel(StoppedNotification.CHANNEL_ID)?.importance,
            )
        }
    }
}

/** What of the app's notifications is off, looked at again whenever the screen comes back, as from the settings. */
@Composable
fun rememberNotificationsOff(): NotificationsOff? {
    val context = LocalContext.current
    var off by remember { mutableStateOf(NotificationsOff.of(context)) }
    LifecycleResumeEffect(context) {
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

/** How often the user has refused the notification permission when the app asked, kept across launches. */
internal object NotificationRefusals {
    private const val FILE = "notifications"
    private const val KEY = "refusals"

    /** Android shows its dialog until it has been refused this often. */
    const val SHOWN_UNTIL = 2

    fun of(context: Context): Int = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY, 0)

    fun count(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putInt(KEY, of(context) + 1) }
}
