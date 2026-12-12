package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.ui.components.NotificationsOff
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On a new install Main asks for notifications as a neutral step, "Allow notifications" with what they are for
 * and Allow, until they have been answered; then, as before, it warns that they are off (decision `0142`). It
 * warned, titled in amber, before anything had been asked.
 */
@RunWith(AndroidJUnit4::class)
class NotificationsFirstAskTest {

    @get:Rule
    val rule = createComposeRule()

    private fun show(off: NotificationsOff) {
        rule.setContent { JabjotjaiTheme { NotificationsOffPanel(off) } }
        rule.waitForIdle()
    }

    @Test
    fun neverAnsweredItIsANeutralStep() {
        show(NotificationsOff(permission = true, running = false, stopped = false, answered = false))
        rule.onNodeWithText("Allow notifications").assertExists()
        rule.onNodeWithText("They show a recording while it runs, and tell you if one stops.").assertExists()
        rule.onNodeWithText("Allow").assertExists()
        rule.onNodeWithText("Notifications are off").assertDoesNotExist()
    }

    @Test
    fun answeredItWarnsTheyAreOff() {
        show(NotificationsOff(permission = true, running = false, stopped = false, answered = true))
        rule.onNodeWithText("Notifications are off").assertExists()
        rule.onNodeWithText("Turn on").assertExists()
        rule.onNodeWithText("Allow notifications").assertDoesNotExist()
    }
}
