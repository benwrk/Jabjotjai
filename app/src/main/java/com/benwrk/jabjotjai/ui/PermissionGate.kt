package com.benwrk.jabjotjai.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.CapturePermissions
import com.benwrk.jabjotjai.ui.components.CardMainAction
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * Needed to find and connect to the sensor, as capturing checks before it starts ([CapturePermissions]).
 * Notifications are asked for on their own, with why, before a recording starts (decision `0046`).
 * A start asks for them through [StartQuestions].
 */
internal val BLUETOOTH_PERMISSIONS = CapturePermissions.REQUIRED.toTypedArray()

internal fun hasBluetoothPermissions(context: Context): Boolean =
    BLUETOOTH_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

/**
 * Shows [content] once the Bluetooth permissions are granted, and asks for them until then: Allow
 * across a card in the middle of the screen as its main action, and the app's settings under it,
 * for when the operating system has stopped asking. What is granted is looked at again whenever the
 * screen comes back, as from those settings.
 */
@Composable
fun BluetoothPermissionGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasBluetoothPermissions(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasBluetoothPermissions(context)
    }
    LifecycleResumeEffect(context) {
        granted = hasBluetoothPermissions(context)
        onPauseOrDispose {}
    }
    if (granted) {
        content()
        return
    }
    val spacing = MaterialTheme.spacing
    // One card in the middle of the screen, as Main's while nothing is listed: what is asked and
    // why, Allow across it, and the app's settings under it, as Main's card has Use another sensor.
    Column(Modifier.fillMaxSize().padding(horizontal = spacing.large), verticalArrangement = Arrangement.Center) {
        Panel(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.permission_title),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            Text(
                stringResource(R.string.permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.small, bottom = spacing.large),
            )
            CardMainAction(AnnotatedString(stringResource(R.string.permission_grant)), onClick = { launcher.launch(BLUETOOTH_PERMISSIONS) })
            // Once a permission has been refused twice the operating system stops asking, and only Settings can grant it:
            // after Deny "more than once", "the user will no longer see the system permissions dialog"
            // (developer.android.com/training/permissions/requesting, read 2026-12-01).
            TextActionButton(
                stringResource(R.string.permission_settings),
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = spacing.small),
            )
        }
    }
}
