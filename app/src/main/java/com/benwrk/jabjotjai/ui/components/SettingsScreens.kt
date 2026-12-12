package com.benwrk.jabjotjai.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.pages.LocalPageShown
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Opens the first of [screens] the device has, and returns whether one opened. The operating system's
 * settings screens are not on every device: "In some cases, a matching Activity may not exist, so ensure
 * you safeguard against this" (`Settings`, developer.android.com/reference/android/provider/Settings, read
 * 2026-12-12). Uncaught, the ActivityNotFoundException would end the app, and a recording with it. Where
 * none opens, the screen that asked says so ([SettingsNotOpened]), rather than the tap doing nothing.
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
    SettingsNotOpened.happened()
    return false
}

/** This app's own page in the operating system's settings, which the other settings screens fall back to. */
internal fun appSettings(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

/** Opens this app's own page in the operating system's settings, where the device has one ([openFirstOf]). */
internal fun openAppSettings(context: Context) {
    openFirstOf(context, appSettings(context))
}

/**
 * That a tap asked for a settings screen the device does not have, until the screen in front has said so
 * ([SaySettingsNotOpened]). Kept in the process rather than by a screen: the start's questions, which can open
 * the notifications' settings, are asked above every page, and the screen that says it is the one the tap came
 * from, which is the one in front.
 */
internal object SettingsNotOpened {
    private val mutableUnsaid = MutableStateFlow(0)

    /** How many times no settings screen opened since the screen in front last said so. */
    val unsaid: StateFlow<Int> = mutableUnsaid.asStateFlow()

    fun happened() = mutableUnsaid.update { it + 1 }

    fun said() {
        mutableUnsaid.value = 0
    }
}

/**
 * Says in [snackbar] that the settings screen a tap asked for could not be opened, while this page is the one
 * the app is on ([LocalPageShown]): Main and the picker, whose buttons open the operating system's settings.
 */
@Composable
fun SaySettingsNotOpened(snackbar: SnackbarHostState) {
    if (!LocalPageShown.current) return
    val unsaid by SettingsNotOpened.unsaid.collectAsState()
    val message = stringResource(R.string.settings_not_opened)
    // Shown in a scope of its own: marking it said changes this effect's key, which cancels the effect, and
    // with it a snackbar shown from inside it.
    val scope = rememberCoroutineScope()
    LaunchedEffect(unsaid) {
        if (unsaid == 0) return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(message) }
        SettingsNotOpened.said()
    }
}

private const val TAG = "SettingsScreens"
