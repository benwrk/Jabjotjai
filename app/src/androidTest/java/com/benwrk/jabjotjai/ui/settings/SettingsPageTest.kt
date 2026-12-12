package com.benwrk.jabjotjai.ui.settings

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.ui.monitor.DisplaySheet
import com.benwrk.jabjotjai.ui.recordings.MainTopBar
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A settings page reached from Main's top bar holds About: the app's name, the version running, the credit as
 * decision `0018` words it, and Third-party licences, which moved there from the monitor's cog menu (decision
 * `0141`). The app had no such page, and the licences were opened from the foot of the cog menu.
 */
@RunWith(AndroidJUnit4::class)
class SettingsPageTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun mainsTopBarOpensTheSettings() {
        var opened = 0
        rule.setContent { JabjotjaiTheme { MainTopBar(binned = 0, onOpenBin = {}, onOpenSettings = { opened++ }) } }
        rule.onNodeWithContentDescription("Settings").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun aboutGivesTheNameTheVersionTheCreditAndTheLicences() {
        var licences = 0
        rule.setContent { JabjotjaiTheme { SettingsScreen(onBack = {}, onOpenLicences = { licences++ }) } }
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        rule.onNodeWithText("Settings").assertExists()
        rule.onNodeWithText("About").assertExists()
        rule.onNodeWithText(context.getString(R.string.app_name)).assertExists()
        rule.onNodeWithText("Version $version").assertExists()
        // As decision 0018 words it, the heart followed by the text presentation selector.
        rule.onNodeWithText("Made with ♥︎ in Bangkok by benwrk").assertExists()
        rule.onNode(hasText("Third-party licences") and hasClickAction()).performClick()
        assertEquals(1, licences)
    }

    @Test
    fun theCogMenuNoLongerOpensTheLicences() {
        rule.setContent {
            JabjotjaiTheme { DisplaySheet(settings = DisplaySettings(), stepInUse = { null }, rangeInUse = { null }, onChange = {}, onDismiss = {}) }
        }
        rule.onNodeWithText("Restore defaults").assertExists()
        rule.onNodeWithText("Third-party licences").assertDoesNotExist()
    }
}
