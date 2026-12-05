package com.benwrk.jabjotjai.ui

import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
    GateCard(
        title = stringResource(R.string.permission_title),
        body = stringResource(R.string.permission_body),
        action = stringResource(R.string.permission_grant),
        onAction = { launcher.launch(BLUETOOTH_PERMISSIONS) },
    ) {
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
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = MaterialTheme.spacing.small),
        )
    }
}

/**
 * Shows [content] while the device's Bluetooth is on, and says it is off until then, with the
 * operating system's request to turn it on across the card as its main action (decision `0061`). A
 * scan with Bluetooth off hears nothing, and Polar's SDK says nothing of why, so the picker would say
 * no sensor was found. Bluetooth is followed as it is switched, from the quick settings too, and
 * [onOff] runs whenever this starts saying it is off, as to end a scan under way.
 */
@Composable
fun BluetoothOnGate(onOff: () -> Unit, content: @Composable () -> Unit) {
    if (rememberBluetoothOn()) {
        content()
        return
    }
    LaunchedEffect(Unit) { onOff() }
    // What is answered is followed by the receiver below, so the answer itself is not needed.
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    GateCard(
        title = stringResource(R.string.bluetooth_off_title),
        body = stringResource(R.string.bluetooth_off_body),
        action = stringResource(R.string.bluetooth_turn_on),
        onAction = {
            try {
                turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "no screen to turn Bluetooth on", e)
            }
        },
    )
}

/**
 * Whether the device's Bluetooth is on, followed as it is switched. The operating system broadcasts
 * `ACTION_STATE_CHANGED` "whenever Bluetooth is turned on or off" (`BluetoothAdapter`, SDK 37 source,
 * read 2026-12-05). The receiver is exported, so it hears that broadcast whichever process sends it;
 * another app's broadcast could only make it look at the adapter again.
 */
@Composable
private fun rememberBluetoothOn(): Boolean {
    val context = LocalContext.current
    var on by remember { mutableStateOf(!bluetoothOff(context)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(received: Context, intent: Intent) {
                on = !bluetoothOff(context)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        // Switched between the first look and the receiver being registered.
        on = !bluetoothOff(context)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return on
}

/**
 * One card in the middle of the screen, as Main's while nothing is listed: what is asked and why,
 * [action] across it as its main action, and [below] under that. Taller than the screen, as at a large
 * text size in landscape, it scrolls, where a plain column left the last of it out of reach.
 */
@Composable
private fun GateCard(title: String, body: String, action: String, onAction: () -> Unit, below: @Composable ColumnScope.() -> Unit = {}) {
    val spacing = MaterialTheme.spacing
    // At least as tall as the screen, so a card that fits stands in its middle.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = spacing.large),
            verticalArrangement = Arrangement.Center,
        ) {
            Panel(Modifier.fillMaxWidth()) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                )
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = spacing.small, bottom = spacing.large),
                )
                CardMainAction(AnnotatedString(action), onClick = onAction)
                below()
            }
        }
    }
}

private const val TAG = "PermissionGate"
