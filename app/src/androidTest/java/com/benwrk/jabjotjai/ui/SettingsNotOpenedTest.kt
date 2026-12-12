package com.benwrk.jabjotjai.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.NotificationsOff
import com.benwrk.jabjotjai.ui.components.SettingsNotOpened
import com.benwrk.jabjotjai.ui.components.askToRunUnrestricted
import com.benwrk.jabjotjai.ui.components.openAppSettings
import com.benwrk.jabjotjai.ui.components.openNotificationSettings
import com.benwrk.jabjotjai.ui.recordings.MainScreen
import com.benwrk.jabjotjai.ui.recordings.OwnedViewModels
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Where the device has none of the operating system's settings screens a button asks for, the screen that asked
 * says so in a snackbar, "The settings for this could not be opened on this device.", rather than the tap doing
 * nothing with only a line in the log. Main's buttons ask for them: battery optimisation's request, the
 * notifications' settings, and, from the picker, the app's own page.
 */
@RunWith(AndroidJUnit4::class)
class SettingsNotOpenedTest {

    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val viewModels = OwnedViewModels()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val said = context.getString(R.string.settings_not_opened)

    /** A device with none of the settings screens. */
    private class NoSettings(base: Context) : ContextWrapper(base) {
        override fun startActivity(intent: Intent) = throw ActivityNotFoundException("no screen for ${intent.action}")
    }

    @Test
    fun mainSaysWhenNoSettingsScreenOpened() {
        // Nothing left unsaid by a test before, which composed no screen to say it.
        SettingsNotOpened.said()
        val viewModel = viewModels.recordings()
        rule.setContent {
            JabjotjaiTheme {
                MainScreen(
                    viewModel = viewModel,
                    running = null,
                    failure = null,
                    onStartWith = {},
                    onScan = {},
                    onOpenMonitor = {},
                    onOpenRecording = {},
                    onViewRecording = {},
                    onOpenBin = {},
                    onResume = {},
                    justStarted = null,
                    onStartShown = {},
                    listState = rememberLazyListState(),
                )
            }
        }
        rule.waitForIdle()
        assertEquals("said before anything failed", 0, rule.onAllNodes(hasText(said)).fetchSemanticsNodes().size)
        for (open in listOf<
            (
                Context,
            ) -> Unit,
            >(::askToRunUnrestricted, { openNotificationSettings(it, NotificationsOff(true, true, true)) }, ::openAppSettings)) {
            open(NoSettings(context))
            rule.waitUntil(SAID_WITHIN_MS) { rule.onAllNodes(hasText(said)).fetchSemanticsNodes().isNotEmpty() }
            // Gone before the next, so each is seen said.
            rule.waitUntil(GONE_WITHIN_MS) { rule.onAllNodes(hasText(said)).fetchSemanticsNodes().isEmpty() }
        }
    }

    private companion object {
        const val SAID_WITHIN_MS = 5_000L

        /** Longer than a short snackbar shows. */
        const val GONE_WITHIN_MS = 10_000L
    }
}
