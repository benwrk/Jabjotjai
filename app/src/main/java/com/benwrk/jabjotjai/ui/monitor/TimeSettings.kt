package com.benwrk.jabjotjai.ui.monitor

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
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

/** The device's [TimeSettings], looked at again every second for as long as what shows them does. */
@Composable
internal fun rememberTimeSettings(): TimeSettings {
    val context = LocalContext.current
    val settings by produceState(TimeSettings.now(context), context) {
        while (true) {
            value = TimeSettings.now(context)
            delay(1_000.milliseconds)
        }
    }
    return settings
}
