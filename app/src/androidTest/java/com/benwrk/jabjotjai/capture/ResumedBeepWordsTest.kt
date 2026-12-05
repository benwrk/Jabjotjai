package com.benwrk.jabjotjai.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.DisplaySettingsStore
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * From Android 17, the beep's setting and the notice that a recording resumed say that a resumed
 * recording's beep waits for the app to be opened, the notice only while the beep is on in the background
 * too (decision `0067`). On a device, since the words are the app's resources.
 */
@RunWith(AndroidJUnit4::class)
class ResumedBeepWordsTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resumed = "The device restarted during the recording at 03:12, and it resumed once the device was unlocked."
    private val inBackground = DisplaySettings(beep = true, beepInBackground = true)

    @Before
    fun allowNotifications() {
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun fromAndroid17TheSettingsHintSaysThatAResumedRecordingsBeepWaitsForTheApp() {
        val hint = "Go on beeping when the app is not on screen, with the screen off too, until the recording stops."
        assertEquals("$hint Uses more battery.", ResumedBeep.backgroundHint(context.resources, sdkInt = 36))
        assertEquals(
            "$hint After a recording resumes by itself, its beep stays silent until the app has been opened. Uses more battery.",
            ResumedBeep.backgroundHint(context.resources, sdkInt = 37),
        )
    }

    @Test
    fun fromAndroid17TheResumedNoticeSaysItWhileTheBeepIsOnInTheBackground() {
        val resources = context.resources
        assertEquals("$resumed Its beep stays silent until the app has been opened.", ResumedBeep.noticeText(resources, resumed, inBackground, sdkInt = 37))
        assertEquals(resumed, ResumedBeep.noticeText(resources, resumed, inBackground.copy(beepInBackground = false), sdkInt = 37))
        assertEquals(resumed, ResumedBeep.noticeText(resources, resumed, inBackground, sdkInt = 36))
    }

    /**
     * As posted: the words the notice is given, and what it adds from the settings of the device it runs on.
     *
     * Each notice is posted after the one before is cancelled, so it is never an update. From Android 17
     * the app's own NotificationManager drops an update to a notification it has posted when updates come
     * faster than 5 a second (`MAX_NOTIFICATION_UPDATE_RATE`, `discardNotify`, SDK 37 source, read
     * 2026-12-05), and an update right after the first, following other tests' notices, was dropped so:
     * the notice kept the first text, and the test failed though the app had asked for the second.
     */
    @Test
    fun theNoticeAsPostedSaysItOnThisDeviceWhileTheBeepIsOnInTheBackground() {
        DisplaySettingsStore.init(context)
        val before = DisplaySettingsStore.settings.value
        try {
            DisplaySettingsStore.update { it.copy(beep = true, beepInBackground = true) }
            StoppedNotification.cancel(context)
            StoppedNotification.resumed(context, resumed)
            val waits = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) " Its beep stays silent until the app has been opened." else ""
            assertEquals(resumed + waits, awaitNotice { it.startsWith(resumed) })

            DisplaySettingsStore.update { it.copy(beepInBackground = false) }
            StoppedNotification.cancel(context)
            StoppedNotification.resumed(context, resumed)
            assertEquals(resumed, awaitNotice { it == resumed })
        } finally {
            DisplaySettingsStore.update { before }
            StoppedNotification.cancel(context)
        }
    }

    /** The text of the notice on the channel of the notices that a recording stopped, once it is one that [matches]. */
    private fun awaitNotice(matches: (String) -> Boolean): String {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        var text: String? = null
        while (SystemClock.elapsedRealtime() < deadline) {
            text = context.getSystemService(NotificationManager::class.java).activeNotifications
                .firstOrNull { it.notification.channelId == StoppedNotification.CHANNEL_ID }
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
