package com.benwrk.jabjotjai.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log

/**
 * Opens the first of [screens] the device has, and returns whether one opened. The operating system's
 * settings screens are not on every device: "In some cases, a matching Activity may not exist, so ensure
 * you safeguard against this" (`Settings`, developer.android.com/reference/android/provider/Settings, read
 * 2026-12-12). Uncaught, the ActivityNotFoundException would end the app, and a recording with it. Where
 * none opens, the tap does nothing, as where the device has no screen to free space or turn Bluetooth on.
 */
internal fun openFirstOf(context: Context, vararg screens: Intent): Boolean {
    for (screen in screens) {
        try {
            context.startActivity(screen)
            return true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "no screen for ${screen.action}", e)
        }
    }
    return false
}

/** This app's own page in the operating system's settings, which the other settings screens fall back to. */
internal fun appSettings(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

/** Opens this app's own page in the operating system's settings, where the device has one ([openFirstOf]). */
internal fun openAppSettings(context: Context) {
    openFirstOf(context, appSettings(context))
}

private const val TAG = "SettingsScreens"
