package com.benwrk.jabjotjai.ui.picker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.FakeSensorApplication
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.rememberPageTopBarScroll
import com.benwrk.jabjotjai.ui.components.topBarScroll
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * In a window wide and short, as decision `0137`'s 891 by 229 dp, the picker's top bar scrolls away with
 * what is under it, and a sensor heard can be scrolled to (`docs/spec.md` `compact-height-top-bars`). Only the list of
 * sensors scrolled: the scan's card and the heading left it no height, and the bar stayed.
 */
@RunWith(AndroidJUnit4::class)
class PickerShortWindowTest {

    @get:Rule
    val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val application = instrumentation.targetContext.applicationContext as FakeSensorApplication
    private lateinit var viewModel: ScanViewModel

    @After
    fun stopScanning() {
        instrumentation.runOnMainSync { viewModel.close() }
    }

    @Test
    fun inAWideShortWindowTheBarScrollsAwayAndASensorHeardCanBeReached() {
        instrumentation.runOnMainSync { viewModel = ScanViewModel(application) }
        rule.setContent {
            val window = LocalWindowInfo.current
            val size = with(LocalDensity.current) { IntSize(WIDE.roundToPx(), SHORT.roundToPx()) }
            val shaped = object : WindowInfo by window {
                override val containerSize: IntSize get() = size
            }
            CompositionLocalProvider(LocalWindowInfo provides shaped) {
                JabjotjaiTheme {
                    Box(Modifier.requiredSize(WIDE, SHORT)) {
                        // As the activity lays out the picker's page.
                        val scroll = rememberPageTopBarScroll()
                        Column(Modifier.fillMaxSize().topBarScroll(scroll).testTag(PAGE)) {
                            PickerTopBar(onBack = {}, scrollBehavior = scroll)
                            DevicePickerScreen(viewModel = viewModel, failure = null, onPick = {})
                        }
                    }
                }
            }
        }
        val sensor = application.fakeSensor.deviceId
        rule.waitUntil(WAIT_MS) { viewModel.found.value.isNotEmpty() }
        rule.waitForIdle()
        val title = application.getString(R.string.picker_title)
        fun titleTop(): Float? = rule.onAllNodes(hasText(title)).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top
        val before = requireNotNull(titleTop()) { "the title is not shown" }
        val page = rule.onNodeWithTag(PAGE).fetchSemanticsNode().boundsInRoot
        // Pulled up from the scan's card, as a finger anywhere on the page would.
        val hint = rule.onNode(hasText(application.getString(R.string.picker_hint))).fetchSemanticsNode().boundsInRoot
        val from = Offset(hint.center.x - page.left, hint.center.y - page.top)
        val by = with(rule.density) { PULL.toPx() }
        rule.onNodeWithTag(PAGE).performTouchInput { swipe(from, from - Offset(0f, by), durationMillis = 500) }
        rule.waitForIdle()
        val after = titleTop()
        assertTrue("the top bar stayed, its title at $after px from $before", after == null || after < before)
        val row = rule.onNode(hasText(sensor, substring = true)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("the sensor heard, at $row, is not whole in the window, at $page", row.top >= page.top && row.bottom <= page.bottom)
    }

    private companion object {
        val WIDE = 891.dp
        val SHORT = 229.dp

        // Far enough to take the 64 dp bar away and move what is under it on.
        val PULL = 150.dp
        const val PAGE = "page"
        const val WAIT_MS = 15_000L
    }
}
