package com.benwrk.jabjotjai.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.monitor.DisplaySettingsStore
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The notice that a recording resumed says only why and when it stopped and that it resumed, nothing of
 * its beep, with the beep on in the background too (decision `0074`). From Android 17 it used to add
 * that the beep stays silent until the app has been opened (decision `0067`), which was untrue on the
 * test phone. On a device, since the words are the app's resources and the notice is posted.
 */
@RunWith(AndroidJUnit4::class)
class ResumedNoticeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resumed = "The device restarted during the recording at 03:12, and it resumed once the device was unlocked."

    @Before
    fun allowNotifications() {
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun theNoticeAsPostedSaysNothingOfTheBeepWhileItIsOnInTheBackground() {
        DisplaySettingsStore.init(context)
        val before = DisplaySettingsStore.settings.value
        try {
            DisplaySettingsStore.update { it.copy(beep = true, beepInBackground = true) }
            StoppedNotification.cancel(context)
            StoppedNotification.resumed(context, resumed)
            assertEquals(resumed, awaitNotice { it.startsWith(resumed) })
        } finally {
            DisplaySettingsStore.update { before }
            StoppedNotification.cancel(context)
        }
    }

    /**
     * The text of the notice on the channel of the notices that a recording stopped, once it is one that
     * [matches]. A summary the system posts on that channel, from Android 16, for a group it makes of the
     * notice and the recording's notification, is not the notice (decision `0105`).
     */
    private fun awaitNotice(matches: (String) -> Boolean): String {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        var text: String? = null
        while (SystemClock.elapsedRealtime() < deadline) {
            text = context.getSystemService(NotificationManager::class.java).activeNotifications
                .firstOrNull { it.notification.channelId == StoppedNotification.CHANNEL_ID && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
                ?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            if (text != null && matches(text)) return text
            SystemClock.sleep(POLL_MS)
        }
        return text ?: "no notice"
    }

    private companion object {
        const val WAIT_MS = 5_000L
        const val POLL_MS = 100L
    }
}
