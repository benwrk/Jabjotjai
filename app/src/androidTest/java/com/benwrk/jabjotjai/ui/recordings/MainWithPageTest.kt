package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Main with a recording's page beside its list, where the window has room for two panes (decision
 * `0136`): the list a phone's width, the page at most a sheet's, the two in the middle of the window, and
 * until a page is chosen a line saying where one comes from, while there are recordings to choose.
 */
@RunWith(AndroidJUnit4::class)
class MainWithPageTest {

    @get:Rule
    val rule = createComposeRule()

    private val hint = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.main_page_beside_none)

    /**
     * Main with [page] beside its list in a window [width] wide, laid out at that width whatever the
     * screen the test runs on: a phone's would otherwise hold it to its own.
     */
    private fun show(width: Dp, page: String?, recordings: Boolean = true) {
        rule.setContent {
            JabjotjaiTheme {
                Box(Modifier.wrapContentSize(unbounded = true).requiredSize(width = width, height = 800.dp).testTag(WINDOW)) {
                    MainWithPage(
                        page = page,
                        recordings = recordings,
                        list = { Box(Modifier.fillMaxSize().testTag(LIST)) },
                        pageOf = { id -> Box(Modifier.fillMaxSize().testTag(PAGE)) { Text(id) } },
                    )
                }
            }
        }
    }

    private fun bounds(tag: String): DpRect = rule.onNodeWithTag(tag).getBoundsInRoot()

    /** A tablet on its side: room to spare either side of the two. */
    @Test
    fun onAWideWindowTheListIsAPhonesWidthThePageASheetsAndBothStandInTheMiddle() {
        show(width = 1973.dp, page = "a")
        val window = bounds(WINDOW)
        val list = bounds(LIST)
        val page = bounds(PAGE)
        assertEquals(1973f, window.width.value, 0.5f)
        assertEquals(412f, list.width.value, 0.5f)
        assertEquals(640f, page.width.value, 0.5f)
        assertEquals(24f, (page.left - list.right).value, 0.5f)
        assertEquals("as much room left of the list as right of the page", (list.left - window.left).value, (window.right - page.right).value, 0.5f)
    }

    /** The Fold 8 Ultra's inner screen upright, 855 dp: the page takes what the list leaves. */
    @Test
    fun onAWindowJustWideEnoughThePageTakesWhatTheListLeaves() {
        show(width = 855.dp, page = "a")
        val window = bounds(WINDOW)
        val list = bounds(LIST)
        val page = bounds(PAGE)
        assertEquals(855f, window.width.value, 0.5f)
        assertEquals(0f, (list.left - window.left).value, 0.5f)
        assertEquals(412f, list.width.value, 0.5f)
        assertEquals(855f - 412f - 24f, page.width.value, 0.5f)
    }

    @Test
    fun withNoPageChosenThePaneSaysWhereOneComesFrom() {
        show(width = 1232.dp, page = null)
        rule.onNodeWithText(hint).assertExists()
        rule.onNodeWithTag(PAGE).assertDoesNotExist()
    }

    @Test
    fun withNoRecordingsToChooseThePaneStaysEmpty() {
        show(width = 1232.dp, page = null, recordings = false)
        rule.onNodeWithText(hint).assertDoesNotExist()
    }

    private companion object {
        const val LIST = "list"
        const val PAGE = "page"
        const val WINDOW = "window"
    }
}
