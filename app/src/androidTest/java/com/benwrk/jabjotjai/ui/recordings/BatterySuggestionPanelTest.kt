package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The battery suggestion's two buttons stay whole at a large text size on a narrow phone, where in a
 * plain row the first left Not now a column of single letters, then no width at all.
 */
@RunWith(AndroidJUnit4::class)
class BatterySuggestionPanelTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun atTwiceTheTextSizeOnANarrowPhoneNotNowStaysWholeAndOnOneLine() {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                JabjotjaiTheme {
                    Box(Modifier.width(360.dp)) { BatterySuggestionPanel(BatterySuggestion.FirstRun, onAnswer = {}) }
                }
            }
        }
        val notNow = rule.onNodeWithText(context.getString(R.string.battery_not_now))
        notNow.assertIsDisplayed()
        val run = rule.onNodeWithText(context.getString(R.string.battery_run_unrestricted)).getBoundsInRoot()
        val bounds = notNow.getBoundsInRoot()
        // Wider than it is tall, as one line of seven letters at any size is; a letter a line is not.
        assertTrue("Not now is ${bounds.width} by ${bounds.height}", bounds.width > bounds.height)
        assertTrue("Let it run unrestricted is ${run.width} wide", run.width > 0.dp)
    }
}
