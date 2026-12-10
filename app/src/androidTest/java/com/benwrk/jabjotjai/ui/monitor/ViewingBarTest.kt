package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar

/**
 * The two steel-blue bars across the top of the monitor that say the past is shown (decision `0133`):
 * the viewer's, whose Back takes a finger and whose title is shown whole, and the running recording's
 * replay banner; both on a phone held either way, at the default text size and the largest.
 */
@RunWith(AndroidJUnit4::class)
class ViewingBarTest {

    @get:Rule
    val rule = createComposeRule()

    private var width by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)

    /** On the test phone at 2.0 on 2026-12-01 its title was cut to "Back Viewing Dec 1,". */
    @Test
    fun backTakesAFingerAndTheTitleIsWholeOnAPhoneAtEveryTextSize() {
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    // A day and time as long as any: Monday the 28th of December, at 23:59.
                    ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 2, onBack = {})
                }
            }
        }
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                rule.assertEveryControlTakesAFinger(BAR, case, count = 1)
                // The title and the note of what could not be read may take more lines.
                rule.assertTextIsWhole(BAR, case, mayWrap = { true })
            }
        }
    }

    /**
     * The running recording's banner while it shows the past: it takes a finger, and its two words are
     * whole, each on one line. It says only REPLAY and, on its button, LIVE (decisions `0076` and `0133`):
     * it used to give the moment shown and how far behind live it was too, which the top bar's clock and
     * the playback bar already give.
     */
    @Test
    fun theReplayBannerSaysOnlyReplayAndLive() {
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    ReplayBanner(onLive = {})
                }
            }
        }
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                rule.assertEveryControlTakesAFinger(BAR, case, count = 1)
                rule.assertTextIsWhole(BAR, case)
            }
        }
        val shown = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
        assertEquals(listOf("REPLAY", "LIVE"), shown)
    }

    /** The viewer's Back is Android's back arrow, an icon button a screen reader hears as "Back", which goes back. */
    @Test
    fun backIsAnIconButtonNamedBack() {
        var wentBack = 0
        rule.setContent { Box(Modifier.requiredWidth(411.dp)) { ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 0, onBack = { wentBack++ }) } }
        val back = rule.onNodeWithContentDescription("Back").fetchSemanticsNode()
        assertEquals(Role.Button, back.config.getOrNull(SemanticsProperties.Role))
        assertTrue("Back takes no click", back.config.contains(SemanticsActions.OnClick))
        // Drawn as an icon: no word of its own.
        assertEquals(null, back.config.getOrNull(SemanticsProperties.Text))
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, wentBack)
    }

    /**
     * The banner is one button to a screen reader, "Replay", that goes to live (decision `0076`), its own
     * button no second stop; and a finger goes live on that button and anywhere else on the banner.
     */
    @Test
    fun theBannerIsOneButtonThatGoesLiveWhereverItIsTapped() {
        var wentLive = 0
        rule.setContent { Box(Modifier.requiredWidth(411.dp)) { ReplayBanner(onLive = { wentLive++ }) } }
        val buttons = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertEquals(1, buttons.size)
        val banner = buttons.single()
        assertEquals(listOf("Replay"), banner.config.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals(Role.Button, banner.config.getOrNull(SemanticsProperties.Role))
        assertEquals("Go to live", banner.config[SemanticsActions.OnClick].label)
        // The button drawn on it, by its word.
        rule.onNodeWithText("LIVE", useUnmergedTree = true).performTouchInput { click() }
        assertEquals(1, wentLive)
        // Left of REPLAY, on the banner itself.
        rule.onNodeWithContentDescription("Replay").performTouchInput { click(Offset(4f, centerY)) }
        assertEquals(2, wentLive)
    }

    private companion object {
        const val BAR = "bar"

        /** 2026-12-28, a Monday, at 23:59 in the device's time zone. */
        val LONGEST_DAY_MS = Calendar.getInstance().apply { set(2026, 11, 28, 23, 59, 0) }.timeInMillis
    }
}
