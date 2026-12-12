package com.benwrk.jabjotjai.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.HeadlineTopBar
import com.benwrk.jabjotjai.ui.components.IconActionButton
import com.benwrk.jabjotjai.ui.licences.LicencesScreen
import com.benwrk.jabjotjai.ui.monitor.densityAt
import com.benwrk.jabjotjai.ui.picker.PickerTopBar
import com.benwrk.jabjotjai.ui.recordings.MainTopBar
import com.benwrk.jabjotjai.ui.recordings.SelectingTopBar
import com.benwrk.jabjotjai.ui.recordings.Selection
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The titles of the top app bars, never cut short: Material 3 says "Don't truncate the headline text"
 * (m3.material.io/components/app-bars/guidelines, Headline). In a window 229 dp wide Main's read "Jabjo…",
 * the count while selecting "1 se…" and the licences' "Third-party…", and the licences' was cut at a text
 * size of 2.0 on the test phone's 411 dp too (an emulator, `wm size`).
 */
@RunWith(AndroidJUnit4::class)
class TopBarTitlesTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var window by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)

    private fun show(bar: @Composable () -> Unit) {
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                JabjotjaiTheme { Box(Modifier.requiredWidth(window)) { bar() } }
            }
        }
    }

    private fun at(across: Dp, scale: Float) {
        window = across
        fontScale = scale
        rule.waitForIdle()
    }

    /**
     * With the bin and the settings showing, the app's name keeps its room, drawn smaller where even that is too
     * little, as at 229 dp, and its version and credit stand beside it where they fit whole.
     */
    @Test
    fun mainsTitleIsWholeWithTheBinBesideIt() {
        show { MainTopBar(binned = 1, onOpenBin = {}) }
        for ((across, scale) in listOf(229.dp to 1f, 411.dp to 1f, 411.dp to 2f)) {
            at(across, scale)
            rule.assertNothingCut("$across at a text size of $scale")
            rule.assertUnbroken("$across at a text size of $scale", context.getString(R.string.app_name))
        }
        // Where there is room, the version and the credit are there (decision 0038).
        at(411.dp, 1f)
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        rule.assertUnbroken("411 dp", version, context.getString(R.string.main_by))
    }

    /** The count while selecting, said in full where it does not show in full. */
    @Test
    fun theCountWhileSelectingIsWhole() {
        show {
            SelectingTopBar(chosen = 1, allChosen = Selection.AllChosen.SOME, onToggleAll = {}, onStop = {}) {
                IconActionButton(R.drawable.ic_delete, context.getString(R.string.main_selected_move), onClick = {}, destructive = true)
            }
        }
        val count = context.resources.getQuantityString(R.plurals.selection_count, 1, 1)
        for ((across, scale) in listOf(229.dp to 1f, 411.dp to 1f, 411.dp to 2f)) {
            at(across, scale)
            rule.assertNothingCut("$across at a text size of $scale")
            rule.assertUnbroken("$across at a text size of $scale", "1")
        }
        at(411.dp, 1f)
        rule.assertUnbroken("411 dp", count)
        at(229.dp, 1f)
        rule.onNodeWithContentDescription(count).assertExists()
    }

    /** On the test phone, a foldable's 466 dp cover screen and a window 229 dp wide. */
    @Test
    fun theLicencesTitleIsWhole() {
        show { LicencesScreen(onBack = {}) }
        for ((across, scale) in listOf(229.dp to 1f, 411.dp to 1f, 411.dp to 2f, 466.dp to 2f)) {
            at(across, scale)
            rule.assertNothingCut("$across at a text size of $scale")
        }
    }

    /** The picker's, "Choose a sensor", which a window 229 dp wide cut short; "Sensors" stands in for it there. */
    @Test
    fun thePickersTitleIsWhole() {
        show { PickerTopBar(onBack = {}) }
        for ((across, scale) in listOf(229.dp to 1f, 411.dp to 1f, 411.dp to 2f)) {
            at(across, scale)
            rule.assertNothingCut("$across at a text size of $scale")
        }
    }

    /**
     * A medium top app bar's title, as a recording's page has, wraps to two lines at most and is never cut
     * (decision `0132`); where it does not fit whole on two, its shorter one stands in, heard as the whole one
     * (decision `0135`), as on the small bar.
     */
    @Test
    fun aMediumBarsTitleTooLongForTwoLinesIsItsShorterOne() {
        val whole = "Saturday 28 November 2026 at 22:11:48 in Bangkok"
        val short = "Saturday 22:11"
        show { HeadlineTopBar(title = whole, onBack = {}, shortTitle = short) }
        at(229.dp, 1f)
        assertTrue("the short title is not shown", rule.onAllNodesWithText(short).fetchSemanticsNodes().isNotEmpty())
        assertTrue("the whole title is shown", rule.onAllNodesWithText(whole).fetchSemanticsNodes().isEmpty())
        assertTrue("the whole title is not heard", rule.onAllNodesWithContentDescription(whole).fetchSemanticsNodes().isNotEmpty())
        // Where it fits on two lines, the whole title.
        at(1280.dp, 1f)
        assertTrue("the whole title is not shown", rule.onAllNodesWithText(whole).fetchSemanticsNodes().isNotEmpty())
        assertTrue("the short title is shown", rule.onAllNodesWithText(short).fetchSemanticsNodes().isEmpty())
    }
}
