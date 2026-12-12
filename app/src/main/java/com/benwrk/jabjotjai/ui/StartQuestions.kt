package com.benwrk.jabjotjai.ui

import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.ui.components.NotificationsOff
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** A recording asked to start: a new one with a sensor, or a stopped one resumed. */
@Serializable
sealed interface StartRequest {
    /** A new recording with the sensor at [sensorAddress], as the scan saw it advertising. */
    @Serializable
    @SerialName("new")
    data class New(val sensorId: String, val sensorName: String, val sensorAddress: String) : StartRequest

    /** The stopped recording whose last segment is [segment], in [file], resumed with its sensor. */
    @Serializable
    @SerialName("resume")
    data class Resume(val segment: String, val file: String, val sensorId: String, val sensorName: String, val sensorAddress: String) : StartRequest {
        /** What resuming needs of the stopped segment. */
        val previous: RunningCapture get() = RunningCapture(segment, File(file), sensorId, sensorName, sensorAddress)

        companion object {
            fun of(previous: RunningCapture) = Resume(previous.segment, previous.file.path, previous.sensorId, previous.sensorName, previous.sensorAddress)
        }
    }
}

/** What is asked before a start, in this order. */
enum class StartQuestion { PERMISSIONS, BLUETOOTH_ON, NOTIFICATIONS, NOTIFICATION_PERMISSION }

/**
 * A start waiting on the answer to [question]: whether it asks for Bluetooth to be turned on, and
 * about notifications that are off, and, once that is being asked, what of them is [notificationsOff].
 * Plain values, so it can be kept across the activity being recreated, where a function to call once
 * answered could not be.
 */
@Serializable
data class PendingStart(
    val request: StartRequest,
    val turnOnBluetooth: Boolean,
    val askNotifications: Boolean,
    val question: StartQuestion = StartQuestion.PERMISSIONS,
    val notificationsOff: NotificationsOff? = null,
) {
    companion object {
        /** As kept across the activity being recreated. */
        fun save(pending: PendingStart): String = Json.encodeToString(serializer(), pending)

        fun restore(saved: String): PendingStart = Json.decodeFromString(serializer(), saved)
    }
}

/** What [StartQuestions] needs of the operating system, kept apart so the order of the questions can be tested. */
interface StartAsking {
    /** Whether the app holds what capturing needs. */
    fun permitted(): Boolean

    /** Whether the device's Bluetooth is off. */
    fun bluetoothOff(): Boolean

    fun notificationsOff(): NotificationsOff?

    /** Shows the operating system's dialog for the permissions; [StartQuestions.permissionsAnswered] once it closes. */
    fun askPermissions()

    /**
     * Shows the operating system's request to turn Bluetooth on, and returns true; false where it
     * cannot be shown. [StartQuestions.bluetoothAnswered] once it closes.
     */
    fun askBluetoothOn(): Boolean

    /**
     * Shows the operating system's dialog for the notification permission while it still shows it, and
     * returns true; false once it no longer does. [StartQuestions.notificationPermissionAnswered] once it
     * closes.
     */
    fun askNotificationPermission(): Boolean

    fun openNotificationSettings(off: NotificationsOff)

    fun start(request: StartRequest)

    /** The permissions were refused, so nothing starts. */
    fun refused()
}

/**
 * Asks what a start needs before it starts (`docs/spec.md` `start-asks-bluetooth` and
 * `start-asks-notifications`): the Bluetooth permissions, without which nothing starts; Bluetooth
 * turned on, with the operating system's own
 * request, where [PendingStart.turnOnBluetooth] (decision `0061`); and, where
 * [PendingStart.askNotifications], whether to turn on notifications that are off (decision `0046`).
 * The recording starts whatever is answered to the last two.
 *
 * What waits on an answer is [pending], which the screen keeps across the activity being recreated,
 * as when the device is turned while the operating system's dialog shows: the answer then reaches the
 * new activity, which starts what was asked for.
 *
 * Not thread-safe: called on the main thread.
 */
class StartQuestions(private val asking: StartAsking, private val held: Held) {

    /** Where [pending] is kept: a screen's saved state, or a plain variable in a test. */
    interface Held {
        var value: PendingStart?
    }

    /** The start waiting on an answer, if any. */
    val pending: PendingStart? get() = held.value

    /** What of notifications is off, while the app asks whether to turn them on before starting. */
    val notificationsAsked: NotificationsOff? get() = held.value?.takeIf { it.question == StartQuestion.NOTIFICATIONS }?.notificationsOff

    /**
     * Starts [request] once what it needs is asked: Bluetooth turned on only where [turnOnBluetooth],
     * and notifications only where [askNotifications], since a start the app makes by itself, or one
     * from a notice's button, asks neither.
     */
    fun ask(request: StartRequest, turnOnBluetooth: Boolean, askNotifications: Boolean) {
        go(PendingStart(request, turnOnBluetooth, askNotifications))
    }

    private fun go(from: PendingStart) {
        var at = from
        if (at.question == StartQuestion.PERMISSIONS) {
            if (!asking.permitted()) {
                held.value = at
                asking.askPermissions()
                return
            }
            at = at.copy(question = StartQuestion.BLUETOOTH_ON)
        }
        if (at.question == StartQuestion.BLUETOOTH_ON) {
            if (at.turnOnBluetooth && asking.bluetoothOff()) {
                held.value = at
                if (asking.askBluetoothOn()) return
            }
            at = at.copy(question = StartQuestion.NOTIFICATIONS)
        }
        val off = if (at.askNotifications) asking.notificationsOff() else null
        if (off != null) {
            // The dialog shows while this waits.
            held.value = at.copy(notificationsOff = off)
            return
        }
        finish(at)
    }

    private fun finish(at: PendingStart) {
        held.value = null
        asking.start(at.request)
    }

    private fun waitingOn(question: StartQuestion): PendingStart? = held.value?.takeIf { it.question == question }

    fun permissionsAnswered() {
        val at = waitingOn(StartQuestion.PERMISSIONS) ?: return
        if (asking.permitted()) {
            go(at.copy(question = StartQuestion.BLUETOOTH_ON))
        } else {
            held.value = null
            asking.refused()
        }
    }

    /** Whatever was answered: a recording waiting with Bluetooth off says so, and records once it is on. */
    fun bluetoothAnswered() {
        val at = waitingOn(StartQuestion.BLUETOOTH_ON) ?: return
        go(at.copy(question = StartQuestion.NOTIFICATIONS))
    }

    /**
     * Allow and start, in the dialog about notifications: the operating system's dialog for the permission while
     * it still shows it, then the start; otherwise the start, then the settings page for what is off.
     */
    fun allowNotifications() {
        val at = waitingOn(StartQuestion.NOTIFICATIONS) ?: return
        val off = at.notificationsOff ?: return finish(at)
        if (off.permission) {
            held.value = at.copy(question = StartQuestion.NOTIFICATION_PERMISSION)
            if (asking.askNotificationPermission()) return
        }
        finish(at)
        asking.openNotificationSettings(off)
    }

    /** Start without, in the dialog about notifications: the start, notifications as they are. */
    fun startWithout() {
        finish(waitingOn(StartQuestion.NOTIFICATIONS) ?: return)
    }

    /** The dialog about notifications dismissed, by Back or a tap outside it: nothing starts (decision `0046`). */
    fun dismiss() {
        if (waitingOn(StartQuestion.NOTIFICATIONS) != null) held.value = null
    }

    fun notificationPermissionAnswered() {
        finish(waitingOn(StartQuestion.NOTIFICATION_PERMISSION) ?: return)
    }
}
