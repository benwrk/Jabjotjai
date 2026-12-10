package com.benwrk.jabjotjai.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.ShowTopBarWhileSelecting
import com.benwrk.jabjotjai.ui.components.rememberPageTopBarScroll
import com.benwrk.jabjotjai.ui.components.topBarScroll
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Where the window's height is compact, under 480 dp, a page's top bar scrolls away with its list and the
 * list has its 64 dp; at 480 and taller it stays, as on a phone held upright (decision `0137`). While
 * selecting, it comes back where it was away, and what is under the finger does not move (decision `0037`).
 * The window's height is given to the page as the window's size, as Android gives a window in split screen.
 */
@RunWith(AndroidJUnit4::class)
class PageTopBarScrollTest {

    @get:Rule
    val rule = createComposeRule()

    private var selecting by mutableStateOf(false)
    private lateinit var list: LazyListState

    /** A page of a top bar and a long list, in a window [heightDp] tall. */
    private fun page(heightDp: Int) {
        rule.setContent {
            val window = LocalWindowInfo.current
            val size = with(LocalDensity.current) { IntSize(400.dp.roundToPx(), heightDp.dp.roundToPx()) }
            val shaped = object : WindowInfo by window {
                override val containerSize: IntSize get() = size
            }
            CompositionLocalProvider(LocalWindowInfo provides shaped) {
                list = rememberLazyListState()
                val scroll = rememberPageTopBarScroll(canScroll = { !selecting })
                ShowTopBarWhileSelecting(selecting, scroll, list)
                Column(Modifier.fillMaxSize().topBarScroll(scroll)) {
                    ScreenTopBar(title = "Page", onBack = null, scrollBehavior = scroll)
                    LazyColumn(Modifier.testTag(LIST), state = list) {
                        items(100) { Text("Item $it", Modifier.height(48.dp)) }
                    }
                }
            }
        }
    }

    /** Where the list starts, in dp from the top of the window. */
    private fun listTop(): Float = rule.onNodeWithTag(LIST).getBoundsInRoot().top.value

    private fun scrollTheList() {
        rule.onNodeWithTag(LIST).performTouchInput { swipeUp() }
        rule.waitForIdle()
    }

    @Test
    fun whereTheHeightIsCompactTheBarScrollsAwayWithTheList() {
        page(heightDp = 479)
        val withBar = listTop()
        scrollTheList()
        assertEquals(withBar - BAR, listTop(), NEAR)
    }

    @Test
    fun atAPhonesUprightHeightTheBarStays() {
        page(heightDp = 480)
        val withBar = listTop()
        scrollTheList()
        assertEquals(withBar, listTop(), NEAR)
    }

    /** The bar comes back as selecting starts, and the list moves on by as much: an item stays where it was. */
    @Test
    fun selectingBringsTheBarBackWithNothingUnderTheFingerMoving() {
        page(heightDp = 400)
        val withBar = listTop()
        scrollTheList()
        assertEquals(withBar - BAR, listTop(), NEAR)
        val item = "Item ${list.firstVisibleItemIndex + 3}"
        val itemTop = rule.onNodeWithText(item).getBoundsInRoot().top.value
        selecting = true
        rule.waitForIdle()
        assertEquals(withBar, listTop(), NEAR)
        assertEquals(itemTop, rule.onNodeWithText(item).getBoundsInRoot().top.value, NEAR)
        // While selecting, the bar stays as the list scrolls.
        scrollTheList()
        assertEquals(withBar, listTop(), NEAR)
    }

    private companion object {
        const val LIST = "list"

        /** A small top app bar's height, in dp, Material's `TopAppBarDefaults.TopAppBarExpandedHeight`. */
        const val BAR = 64f

        /** How near two places in dp must be, as px turned back into dp may not be exact. */
        const val NEAR = 0.5f
    }
}
