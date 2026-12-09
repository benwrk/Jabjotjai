package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.ChartTrace
import com.benwrk.jabjotjai.monitor.TraceSignal
import com.benwrk.jabjotjai.monitor.TrendSpan
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A heart-rate or RR trace's span is said to a screen reader in words in the cog menu, where it is
 * written "15m", which a reader can say as metres (`docs/rules/ui.md`): on the trace's line, and on each
 * of the span's choices. Neither had a spoken form.
 */
@RunWith(AndroidJUnit4::class)
class SpokenSpanTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aTrendsSpanIsSaidInWordsOnItsLineAndItsChoices() {
        rule.setContent {
            JabjotjaiTheme {
                TracesEditor(
                    traces = listOf(ChartTrace(TraceSignal.HR, span = TrendSpan.MIN_15)),
                    stepInUse = { null },
                    rangeInUse = { null },
                    explain = {},
                    onChange = {},
                )
            }
        }
        // Shown as written, said in words.
        rule.onNodeWithText("1 · HR · 1 row · 15m").assertExists()
        rule.onAllNodes(hasContentDescription("1 · HR · 1 row · 15 minutes")).assertCountEquals(1)

        rule.onNodeWithText("1 · HR · 1 row · 15m").performClick()
        for (said in listOf("1 minute", "5 minutes", "15 minutes", "30 minutes", "1 hour")) {
            rule.onAllNodes(hasContentDescription(said)).assertCountEquals(1)
        }
    }
}
