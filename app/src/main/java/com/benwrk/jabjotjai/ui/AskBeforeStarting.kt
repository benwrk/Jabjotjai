package com.benwrk.jabjotjai.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.NotificationRefusals
import com.benwrk.jabjotjai.ui.components.NotificationsOff
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.components.openNotificationSettings

/** Keeps a start waiting on an answer across the activity being recreated, as one string. */
private val PendingStartSaver = Saver<PendingStart?, String>(save = { it?.let(PendingStart::save) }, restore = PendingStart::restore)

/**
 * The [StartQuestions] of the screen, which starts what it is asked to with [onStart] once answered,
 * and [onRefused] if the Bluetooth permissions are refused, which should lead to
 * [BluetoothPermissionGate]. What waits on an answer is kept by `rememberSaveable`, so a start asked
 * for just before the device is turned still starts. Show its dialog with [StartQuestionsDialog].
 */
@Composable
fun rememberStartQuestions(onRefused: () -> Unit, onStart: (StartRequest) -> Unit): StartQuestions {
    val context = LocalContext.current
    val refused by rememberUpdatedState(onRefused)
    val start by rememberUpdatedState(onStart)
    val state = rememberSaveable(stateSaver = PendingStartSaver) { mutableStateOf<PendingStart?>(null) }
    val asking = remember(context) { AndroidStartAsking(context) }
    val questions = remember(asking, state) {
        StartQuestions(
            asking,
            object : StartQuestions.Held {
                override var value by state
            },
        )
    }
    // Each answer reaches the launcher of the composition current when it comes, which after the
    // activity is recreated is the new one's, with what was waiting restored. An answer that came
    // while the activity was being recreated waits in the registry, which hands it to the launcher the
    // moment it registers (`ActivityResultRegistry.register`, activity 1.13.0, read from its source on
    // 2026-12-05), and the launchers register one after another, in the order they are composed. The
    // permissions' answer can go straight on to ask for Bluetooth to be turned on, so the launcher that
    // asks for that is composed first: the other way round, it was not registered yet when the answer
    // came, and launching it crashed the app (`AskBeforeStartingTest`).
    asking.bluetoothOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { questions.bluetoothAnswered() }
    asking.notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) NotificationRefusals.count(context)
        questions.notificationPermissionAnswered()
    }
    asking.permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { questions.permissionsAnswered() }
    asking.onStart = { start(it) }
    asking.onRefused = { refused() }
    return questions
}

/**
 * Asks about notifications before a recording starts, while any are off (decisions `0046` and `0142`): what
 * is lost and that the recording starts either way, with Start without and Allow and start, each of which
 * starts it. Dismissing the dialog, by Back or a tap outside it, starts nothing, as decision `0046` has it.
 */
@Composable
fun StartQuestionsDialog(questions: StartQuestions) {
    val off = questions.notificationsAsked ?: return
    AlertDialog(
        onDismissRequest = questions::dismiss,
        title = { Text(stringResource(R.string.notifications_off_title)) },
        text = { Text(stringResource(R.string.notifications_ask_body, stringResource(off.loss))) },
        confirmButton = { TextActionButton(stringResource(R.string.notifications_allow_and_start), onClick = questions::allowNotifications) },
        dismissButton = { TextActionButton(stringResource(R.string.notifications_start_without), onClick = questions::startWithout) },
    )
}

/** Whether the device's Bluetooth is off; a device with no Bluetooth adapter counts as on, since nothing can turn it on. */
fun bluetoothOff(context: Context): Boolean = context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == false

/** [StartAsking] by the operating system's own dialogs, through the launchers the screen registers. */
private class AndroidStartAsking(private val context: Context) : StartAsking {
    lateinit var permissions: ActivityResultLauncher<Array<String>>
    lateinit var bluetoothOn: ActivityResultLauncher<Intent>
    lateinit var notificationPermission: ActivityResultLauncher<String>
    var onStart: (StartRequest) -> Unit = {}
    var onRefused: () -> Unit = {}

    override fun permitted() = hasBluetoothPermissions(context)

    override fun bluetoothOff() = bluetoothOff(context)

    override fun notificationsOff() = NotificationsOff.of(context)

    override fun askPermissions() = permissions.launch(BLUETOOTH_PERMISSIONS)

    /**
     * `ACTION_REQUEST_ENABLE`: "Show a system activity that allows the user to turn on Bluetooth",
     * which "will return once Bluetooth has completed turning on, or the user has decided not to"; it
     * needs `BLUETOOTH_CONNECT`, which [permitted] has (`BluetoothAdapter`, SDK 37 source, read
     * 2026-12-05). An app cannot turn Bluetooth on itself: from Android 13 "applications are not allowed
     * to enable/disable Bluetooth" (`BluetoothAdapter.enable`, same source).
     */
    override fun askBluetoothOn(): Boolean = try {
        bluetoothOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "no screen to turn Bluetooth on", e)
        false
    }

    override fun askNotificationPermission(): Boolean {
        if (NotificationRefusals.of(context) >= NotificationRefusals.SHOWN_UNTIL) return false
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        return true
    }

    override fun openNotificationSettings(off: NotificationsOff) = openNotificationSettings(context, off)

    override fun start(request: StartRequest) = onStart(request)

    override fun refused() = onRefused()
}

private const val TAG = "AskBeforeStarting"
