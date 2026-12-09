package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.ChartTrace
import com.benwrk.jabjotjai.monitor.TraceSignal
import com.benwrk.jabjotjai.monitor.TrendSpan
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A heart-rate or RR row's label on the monitor is written with its span as "5m", and says the span in
 * words to a screen reader, which can say "5m" as metres (`docs/rules/ui.md`). It had no spoken form.
 */
@RunWith(AndroidJUnit4::class)
class TrendLabelTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aTrendRowsLabelIsWrittenWithItsSpanAndSaysItInWords() {
        rule.setContent {
            Column {
                TrendRowLabel(ChartTrace(TraceSignal.HR, span = TrendSpan.MIN_5), Color.Green)
                TrendRowLabel(ChartTrace(TraceSignal.RR, span = TrendSpan.MIN_60), Color.White)
            }
        }
        rule.onAllNodes(hasText("HR · bpm · 5m") and hasContentDescription("HR · bpm · 5 minutes")).assertCountEquals(1)
        rule.onAllNodes(hasText("RR · ms · 1h") and hasContentDescription("RR · ms · 1 hour")).assertCountEquals(1)
    }
}
