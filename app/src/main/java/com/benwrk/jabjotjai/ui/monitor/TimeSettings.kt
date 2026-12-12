package com.benwrk.jabjotjai.ui.monitor

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.util.TimeZone
import kotlin.time.Duration.Companion.milliseconds

/**
 * What the device is set to show times by, beside its language: 24 hours or 12, and its time zone.
 * Neither is part of the configuration Compose follows, so a format made once goes on writing times
 * as the device was set then.
 */
internal data class TimeSettings(val is24Hour: Boolean, val timeZone: String) {
    companion object {
        fun now(context: Context) = TimeSettings(DateFormat.is24HourFormat(context), TimeZone.getDefault().id)
    }
}

/**
 * The device's [TimeSettings], looked at again every second while the screen is started, for as long
 * as what shows them does. Nothing is read for the monitor while it is not on screen (`docs/spec.md`
 * `monitor-not-read-offscreen`), so with the app in the background they are not looked at, and coming back looks
 * again at once.
 */
@Composable
internal fun rememberTimeSettings(): TimeSettings {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // The first value, read once: as an argument it was read again at every recomposition.
    val initial = remember(context) { TimeSettings.now(context) }
    val settings by produceState(initial, context, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = TimeSettings.now(context)
                delay(1_000.milliseconds)
            }
        }
    }
    return settings
}
