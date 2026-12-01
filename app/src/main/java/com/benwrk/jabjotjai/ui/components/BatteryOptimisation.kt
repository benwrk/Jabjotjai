package com.benwrk.jabjotjai.ui.components

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * Whether battery optimisation is on for the app, which may stop a long recording or refuse the
 * restart that resumes one (decision `0013`). Looked at again whenever the screen comes back, so
 * once the request of [askToRunUnrestricted] has been allowed, what it showed goes.
 */
@Composable
fun rememberBatteryOptimised(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var optimised by remember { mutableStateOf(!power.isIgnoringBatteryOptimizations(context.packageName)) }
    LifecycleResumeEffect(power) {
        optimised = !power.isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose {}
    }
    return optimised
}

/**
 * Opens the operating system's request to let this app ignore battery optimisation, a dialog the
 * `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission allows (`Settings` in the SDK 37 source, read
 * 2026-11-28). Where a device does not offer it, the list of apps and their battery optimisation
 * opens instead. Lint's BatteryLife says the request goes against Google Play's policy on acceptable
 * uses; the app is not distributed on Google Play, and decision `0017` chose this request.
 */
@SuppressLint("BatteryLife")
fun askToRunUnrestricted(context: Context) {
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
    try {
        context.startActivity(request)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}
