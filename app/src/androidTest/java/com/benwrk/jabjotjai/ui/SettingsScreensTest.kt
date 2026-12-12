package com.benwrk.jabjotjai.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.ui.components.NotificationsOff
import com.benwrk.jabjotjai.ui.components.SettingsNotOpened
import com.benwrk.jabjotjai.ui.components.askToRunUnrestricted
import com.benwrk.jabjotjai.ui.components.openAppSettings
import com.benwrk.jabjotjai.ui.components.openNotificationSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The operating system's settings screens the app opens are not on every device: "In some cases, a matching
 * Activity may not exist, so ensure you safeguard against this" (`Settings`,
 * developer.android.com/reference/android/provider/Settings, read 2026-12-12). Where one is missing, the app's
 * own page in Settings opens instead, and where that is missing too, nothing opens; the
 * ActivityNotFoundException ended the app, and a recording with it.
 */
@RunWith(AndroidJUnit4::class)
class SettingsScreensTest {

    private val target = InstrumentationRegistry.getInstrumentation().targetContext

    /** What these leave unsaid, with no screen composed to say it, would otherwise be said by the next test's Main. */
    @After
    fun forgetTheFailures() = SettingsNotOpened.said()

    /** A device without the screens of [missing] actions, which keeps what it is asked to open rather than open it. */
    private class Device(base: Context, private val missing: Set<String?>) : ContextWrapper(base) {
        val opened = mutableListOf<Intent>()

        override fun startActivity(intent: Intent) {
            if (intent.action in missing) throw ActivityNotFoundException("no screen for ${intent.action}")
            opened += intent
        }
    }

    private val appDetails = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
    private val packageUri = Uri.fromParts("package", target.packageName, null)

    @Test
    fun withoutEitherBatteryScreenTheAppsOwnPageOpens() {
        val device = Device(target, setOf(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        askToRunUnrestricted(device)
        assertEquals(listOf(appDetails to packageUri), device.opened.map { it.action to it.data })
    }

    @Test
    fun withTheBatteryRequestItOpensAsBefore() {
        val device = Device(target, emptySet())
        askToRunUnrestricted(device)
        assertEquals(listOf(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS), device.opened.map { it.action })
    }

    @Test
    fun withoutANotificationScreenTheAppsOwnPageOpens() {
        val device = Device(target, setOf(Settings.ACTION_APP_NOTIFICATION_SETTINGS, Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS))
        openNotificationSettings(device, NotificationsOff(permission = true, running = true, stopped = true))
        openNotificationSettings(device, NotificationsOff(permission = false, running = true, stopped = false))
        assertEquals(listOf(appDetails to packageUri, appDetails to packageUri), device.opened.map { it.action to it.data })
    }

    @Test
    fun withNoScreenAtAllNothingOpensAndTheAppGoesOn() {
        val missing = setOf(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
            Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS,
            appDetails,
        )
        val device = Device(target, missing)
        askToRunUnrestricted(device)
        openNotificationSettings(device, NotificationsOff(permission = true, running = true, stopped = true))
        openAppSettings(device)
        assertEquals(emptyList<Intent>(), device.opened)
    }
}
