package com.benwrk.jabjotjai.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app's notices go on a channel of high importance, so that they pop up, with a sound of the app's
 * own, and the channel they were posted on before is deleted once nothing shows on it (decision `0123`).
 * Read back from Android, which keeps a channel as it was first created: these used to find the
 * channel `stopped` at default importance with the device's default sound (decision `0044`).
 */
@RunWith(AndroidJUnit4::class)
class NoticeChannelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)

    @Before
    fun allowNotifications() {
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun takeBackTheNotices() {
        StoppedNotification.cancel(context)
        StoppedNotification.cancelNothingReceived(context)
        manager.cancel(OLD_NOTICE_ID)
    }

    @Test
    fun aNoticeIsPostedOnAChannelThatPopsUpWithTheAppsOwnSound() {
        manager.createNotificationChannel(NotificationChannel(StoppedNotification.RETIRED_CHANNEL_ID, "Retired", NotificationManager.IMPORTANCE_DEFAULT))
        StoppedNotification.unknown(context)
        val notice = awaitNotice()
        assertEquals(StoppedNotification.CHANNEL_ID, notice.channelId)

        val channel = manager.getNotificationChannel(StoppedNotification.CHANNEL_ID)
        assertEquals("importance", NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertEquals(Uri.parse("android.resource://${context.packageName}/raw/notice"), channel.sound)
        assertEquals(AudioAttributes.USAGE_NOTIFICATION, channel.audioAttributes.usage)
        assertNull("the retired channel", manager.getNotificationChannel(StoppedNotification.RETIRED_CHANNEL_ID))

        // The sound is named by its resource's name, so it must still resolve to the file the app holds,
        // an Ogg stream, as the system's player will open it.
        val played = context.contentResolver.openInputStream(channel.sound)!!.use { it.readBytes() }
        val held = context.resources.openRawResource(R.raw.notice).use { it.readBytes() }
        assertEquals("the bytes played are not the app's sound", held.toList(), played.toList())
        assertEquals("OggS", String(played.copyOf(4), Charsets.US_ASCII))
    }

    /**
     * Deleting a channel cancels what shows on it, so a notice still showing on the retired channel, such as
     * that a recording stopped, with its Resume, keeps the channel until it goes.
     */
    @Test
    fun theRetiredChannelStaysWhileANoticeShowsOnIt() {
        manager.createNotificationChannel(NotificationChannel(StoppedNotification.RETIRED_CHANNEL_ID, "Retired", NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(
            OLD_NOTICE_ID,
            Notification.Builder(context, StoppedNotification.RETIRED_CHANNEL_ID).setSmallIcon(R.drawable.ic_stat_capture).setContentTitle("Before").build(),
        )
        await("the notice on the retired channel") { manager.activeNotifications.firstOrNull { it.id == OLD_NOTICE_ID } }

        StoppedNotification.nothingReceived(context, System.currentTimeMillis(), connected = true)
        awaitNotice()
        assertNotNull("the retired channel, while a notice shows on it", manager.getNotificationChannel(StoppedNotification.RETIRED_CHANNEL_ID))
        assertNotNull("the notice on the retired channel", manager.activeNotifications.firstOrNull { it.id == OLD_NOTICE_ID })

        manager.cancel(OLD_NOTICE_ID)
        await("the notice on the retired channel to go") { Unit.takeIf { manager.activeNotifications.none { it.id == OLD_NOTICE_ID } } }
        StoppedNotification.noSkinContact(context, System.currentTimeMillis())
        assertNull("the retired channel, once nothing shows on it", manager.getNotificationChannel(StoppedNotification.RETIRED_CHANNEL_ID))
    }

    /** The notice the app posted, leaving out the summary the system posts for a group it makes of it, from Android 16. */
    private fun awaitNotice(): Notification = await("the notice") {
        manager.activeNotifications.firstOrNull {
            it.id != OLD_NOTICE_ID && it.notification.channelId == StoppedNotification.CHANNEL_ID &&
                it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
        }?.notification
    }

    private fun <T : Any> await(what: String, check: () -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        while (true) {
            check()?.let { return it }
            if (SystemClock.elapsedRealtime() > deadline) throw AssertionError("waited $WAIT_MS ms for $what")
            SystemClock.sleep(POLL_MS)
        }
    }

    private companion object {
        const val WAIT_MS = 5_000L
        const val POLL_MS = 100L

        /** Not one of the app's own notices' ids, 2 and 3, so that taking those back leaves it. */
        const val OLD_NOTICE_ID = 40
    }
}
