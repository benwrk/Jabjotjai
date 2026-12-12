package com.benwrk.jabjotjai.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.pressBack
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.NotificationsOff
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The question before a recording starts while notifications are off says that the recording starts either
 * way, and each button says what it does: Start without, and Allow and start (decision `0142`). It said Allow
 * and Not now, which read as declining the recording too. Dismissing it still starts nothing (decision
 * `0046`).
 */
@RunWith(AndroidJUnit4::class)
class StartQuestionsDialogTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val request = StartRequest.New("A1B2C3D4", "Polar H10 A1B2C3D4", "00:11:22:33:44:55")
    private val off = NotificationsOff(permission = false, running = false, stopped = true)

    /** The operating system as the questions see it: notifications' stopped notices off, all else in place. */
    private inner class Device : StartAsking {
        val started = mutableListOf<StartRequest>()
        val asked = mutableListOf<String>()

        override fun permitted() = true

        override fun bluetoothOff() = false

        override fun notificationsOff() = off

        override fun askPermissions() {
            asked += "permissions"
        }

        override fun askBluetoothOn(): Boolean = false

        override fun askNotificationPermission(): Boolean = false

        override fun openNotificationSettings(off: NotificationsOff) {
            asked += "notification settings"
        }

        override fun start(request: StartRequest) {
            started += request
        }

        override fun refused() = Unit
    }

    private val device = Device()

    /** The question as the screen shows it, asked about a new recording. */
    private fun asked(): StartQuestions {
        val held = object : StartQuestions.Held {
            override var value by mutableStateOf<PendingStart?>(null)
        }
        val questions = StartQuestions(device, held)
        rule.setContent { JabjotjaiTheme { StartQuestionsDialog(questions) } }
        rule.runOnIdle { questions.ask(request, turnOnBluetooth = true, askNotifications = true) }
        rule.waitForIdle()
        return questions
    }

    @Test
    fun itSaysTheRecordingStartsEitherWayAndStartWithoutStartsIt() {
        asked()
        val body = context.getString(R.string.notifications_ask_body, context.getString(R.string.notifications_off_stopped))
        assertEquals("You won't be told if a recording stops. The recording starts either way.", body)
        rule.onNodeWithText(body).assertExists()
        rule.onNodeWithText("Allow and start").assertExists()
        rule.onNodeWithText("Start without").performClick()
        rule.waitForIdle()
        assertEquals(listOf<StartRequest>(request), device.started)
        rule.onNodeWithText(body).assertDoesNotExist()
    }

    @Test
    fun allowAndStartOpensWhatIsOffAndStarts() {
        asked()
        rule.onNodeWithText("Allow and start").performClick()
        rule.waitForIdle()
        assertEquals(listOf<StartRequest>(request), device.started)
        assertEquals(listOf("notification settings"), device.asked)
    }

    /** Back, as a tap outside it does, closes it with nothing started, as decision `0046` has it. */
    @Test
    fun dismissedItStartsNothing() {
        val questions = asked()
        // Back on the dialog's own window, as a person's Back goes, once Espresso has seen that window take the
        // focus. Sent to the screen as a whole, Back once left the question open in a window the size of a tablet's,
        // the mechanism unconfirmed.
        onView(isRoot()).inRoot(isDialog()).perform(pressBack())
        rule.waitForIdle()
        assertEquals(emptyList<StartRequest>(), device.started)
        assertNull("still waiting", questions.pending)
    }
}
