package com.benwrk.jabjotjai.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.HeadlineTopBar
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.recordings.SelectingTopBar
import com.benwrk.jabjotjai.ui.recordings.Selection
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Back on every top app bar is an icon button drawn as a top app bar's navigation icon
 * (`NavigationIconButton`): named, and showing what it does in Material's plain tooltip when held, as every
 * icon-only button does (`docs/rules/ui.md`). On the small bar it was a plain icon button, which held showed
 * nothing.
 */
@RunWith(AndroidJUnit4::class)
class TopBarBackTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(bar: @Composable () -> Unit) {
        rule.setContent { JabjotjaiTheme { Box(Modifier.requiredWidth(411.dp)) { bar() } } }
    }

    /** That [description] names a button that does what it is for when tapped, and says so when held. */
    private fun assertNamedAndTipped(description: String, taps: () -> Int) {
        rule.onNodeWithContentDescription(description).performClick()
        assertEquals("$description taken by a tap", 1, taps())
        rule.onNodeWithText(description).assertDoesNotExist()
        rule.onNodeWithContentDescription(description).performTouchInput { longClick() }
        rule.onNodeWithText(description).assertExists()
    }

    @Test
    fun aSmallBarsBackSaysWhatItDoesWhenHeld() {
        var backs = 0
        show { ScreenTopBar(title = "Bin", onBack = { backs++ }) }
        assertNamedAndTipped(context.getString(R.string.back)) { backs }
    }

    @Test
    fun aMediumBarsBackSaysWhatItDoesWhenHeld() {
        var backs = 0
        show { HeadlineTopBar(title = "Sat, 28/11/2026 22:11", onBack = { backs++ }) }
        assertNamedAndTipped(context.getString(R.string.back)) { backs }
    }

    /** The cross that stands in for Back while selecting, named for what it does. */
    @Test
    fun theCrossWhileSelectingSaysWhatItDoesWhenHeld() {
        var stops = 0
        show { SelectingTopBar(chosen = 1, allChosen = Selection.AllChosen.SOME, onToggleAll = {}, onStop = { stops++ }) {} }
        assertNamedAndTipped(context.getString(R.string.selection_stop)) { stops }
    }
}
