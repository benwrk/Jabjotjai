package com.benwrk.jabjotjai.ui

import com.benwrk.jabjotjai.capture.RunningCapture
import com.benwrk.jabjotjai.ui.components.NotificationsOff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * What is asked before a recording starts, and that a start waiting on an answer survives the activity
 * being recreated, as when the device is turned while the operating system's dialog shows: the
 * answer then reaches a new activity, which has only what was saved.
 */
class StartQuestionsTest {

    private val sensor = StartRequest.New("A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")

    /** The operating system as a test sets it, and what the questions asked of it. */
    private class Device : StartAsking {
        var permitted = true
        var bluetoothIsOff = false
        var notificationsAreOff: NotificationsOff? = null
        var bluetoothRequestShown = true
        var notificationDialogShown = true
        val asked = mutableListOf<String>()
        val started = mutableListOf<StartRequest>()
        var refusals = 0

        override fun permitted() = permitted
        override fun bluetoothOff() = bluetoothIsOff
        override fun notificationsOff() = notificationsAreOff
        override fun askPermissions() {
            asked += "permissions"
        }

        override fun askBluetoothOn(): Boolean {
            asked += "bluetooth"
            return bluetoothRequestShown
        }

        override fun askNotificationPermission(): Boolean {
            asked += "notification permission"
            return notificationDialogShown
        }

        override fun openNotificationSettings(off: NotificationsOff) {
            asked += "notification settings"
        }

        override fun start(request: StartRequest) {
            started += request
        }

        override fun refused() {
            refusals++
        }
    }

    private class Saved : StartQuestions.Held {
        override var value: PendingStart? = null
    }

    private val device = Device()
    private val saved = Saved()
    private val questions = StartQuestions(device, saved)

    /** The activity recreated: a new one, with what was waiting as the screen saved and restored it. */
    private fun recreated(device: Device = this.device): StartQuestions {
        val restored = Saved().apply { value = saved.value?.let { PendingStart.restore(PendingStart.save(it)) } }
        return StartQuestions(device, restored)
    }

    @Test
    fun withEverythingInPlaceItStartsAtOnceAskingNothing() {
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        assertEquals(listOf<StartRequest>(sensor), device.started)
        assertEquals(emptyList<String>(), device.asked)
        assertNull(questions.pending)
    }

    @Test
    fun aStartAskedForJustBeforeTheDeviceIsTurnedStartsOnceThePermissionsAreGiven() {
        device.permitted = false
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        assertEquals(listOf("permissions"), device.asked)
        assertEquals(emptyList<StartRequest>(), device.started)

        device.permitted = true
        recreated().permissionsAnswered()
        assertEquals(listOf<StartRequest>(sensor), device.started)
    }

    @Test
    fun permissionsRefusedStartNothingAndSaySo() {
        device.permitted = false
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        questions.permissionsAnswered()
        assertEquals(emptyList<StartRequest>(), device.started)
        assertEquals(1, device.refusals)
        assertNull(questions.pending)
    }

    @Test
    fun withNotificationsOffTheDialogOutlivesTheDeviceBeingTurnedAndEitherAnswerStarts() {
        val off = NotificationsOff(permission = false, running = true, stopped = false)
        device.notificationsAreOff = off
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        assertEquals(off, questions.notificationsAsked)

        val again = recreated()
        assertEquals(off, again.notificationsAsked)
        again.startWithout()
        assertEquals(listOf<StartRequest>(sensor), device.started)
    }

    @Test
    fun allowAsksForTheNotificationPermissionThenStartsWhateverIsAnswered() {
        device.notificationsAreOff = NotificationsOff(permission = true, running = false, stopped = false)
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        questions.allowNotifications()
        assertEquals(listOf("notification permission"), device.asked)
        assertEquals(emptyList<StartRequest>(), device.started)
        recreated().notificationPermissionAnswered()
        assertEquals(listOf<StartRequest>(sensor), device.started)
    }

    @Test
    fun onceTheDialogNoLongerShowsAllowStartsAndOpensTheSettings() {
        device.notificationsAreOff = NotificationsOff(permission = true, running = false, stopped = false)
        device.notificationDialogShown = false
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        questions.allowNotifications()
        assertEquals(listOf<StartRequest>(sensor), device.started)
        assertEquals(listOf("notification permission", "notification settings"), device.asked)
    }

    @Test
    fun dismissingTheDialogAboutNotificationsStartsNothing() {
        device.notificationsAreOff = NotificationsOff(permission = false, running = false, stopped = true)
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        questions.dismiss()
        assertEquals(emptyList<StartRequest>(), device.started)
        assertNull(questions.pending)
    }

    @Test
    fun aStartTheAppMakesItselfAsksNothingButThePermissions() {
        device.bluetoothIsOff = true
        device.notificationsAreOff = NotificationsOff(permission = true, running = false, stopped = false)
        val resume = StartRequest.Resume.of(
            RunningCapture("20261205T010000Z-0a1b", File("raw/20261205T010000Z-0a1b.jsonl"), "A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55"),
        )
        questions.ask(resume, turnOnBluetooth = false, askNotifications = false)
        assertEquals(listOf<StartRequest>(resume), device.started)
        assertEquals(emptyList<String>(), device.asked)
        assertEquals("what Capture.resume is given", File("raw/20261205T010000Z-0a1b.jsonl"), (device.started.single() as StartRequest.Resume).previous.file)
    }

    @Test
    fun withBluetoothOffItAsksForItToBeTurnedOnAndStartsWhateverIsAnswered() {
        device.bluetoothIsOff = true
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        assertEquals(listOf("bluetooth"), device.asked)
        assertEquals(emptyList<StartRequest>(), device.started)
        // Refused, or turned on: the recording starts either way, and says while Bluetooth is off.
        recreated().bluetoothAnswered()
        assertEquals(listOf<StartRequest>(sensor), device.started)
    }

    @Test
    fun bluetoothTurnedOnGoesOnToAskAboutNotifications() {
        device.bluetoothIsOff = true
        device.notificationsAreOff = NotificationsOff(permission = false, running = true, stopped = true)
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = true)
        device.bluetoothIsOff = false
        questions.bluetoothAnswered()
        assertEquals(device.notificationsAreOff, questions.notificationsAsked)
        assertEquals(emptyList<StartRequest>(), device.started)
    }

    @Test
    fun whereTheRequestToTurnBluetoothOnCannotBeShownItStartsAtOnce() {
        device.bluetoothIsOff = true
        device.bluetoothRequestShown = false
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = false)
        assertEquals(listOf<StartRequest>(sensor), device.started)
    }

    @Test
    fun aResumeFromANoticeAsksForBluetoothButNotAboutNotifications() {
        device.bluetoothIsOff = true
        device.notificationsAreOff = NotificationsOff(permission = true, running = false, stopped = false)
        questions.ask(sensor, turnOnBluetooth = true, askNotifications = false)
        questions.bluetoothAnswered()
        assertEquals(listOf("bluetooth"), device.asked)
        assertEquals(listOf<StartRequest>(sensor), device.started)
    }

    @Test
    fun anAnswerWithNothingWaitingForItStartsNothing() {
        questions.permissionsAnswered()
        questions.bluetoothAnswered()
        questions.notificationPermissionAnswered()
        questions.startWithout()
        assertEquals(emptyList<StartRequest>(), device.started)
    }
}
