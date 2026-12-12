package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.raw.Device
import com.benwrk.jabjotjai.raw.EndRecord
import com.benwrk.jabjotjai.raw.HeaderRecord
import com.benwrk.jabjotjai.raw.RAW_SCHEMA
import com.benwrk.jabjotjai.raw.RawCodec
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.raw.Stamp
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.ui.Durations
import com.benwrk.jabjotjai.ui.pages.Page
import com.benwrk.jabjotjai.ui.pages.PageStack
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Where the window has room for two panes, a recording's page beside Main's list closes once its
 * recording leaves the list, as when it is moved to the bin from its row or among those selected
 * (decision `0136`). Beside the list the page has no Back arrow, and it used to stay, saying the
 * recording was no longer on the device, with only the back gesture to close it. Another recording
 * leaving the list leaves the page alone, and so does a page brought back before the list is read.
 *
 * Recordings already on the device are set aside while it runs, as `BinUnreadableTest` sets the bin aside,
 * so the list holds the two written here alone, and each ⋮ is opened by its semantics action rather than by a
 * touch. With many recordings on the device, a touch on a row's ⋮ found no Details after it, most likely
 * taken by the fast scroller's thumb, which stands over the end of the rows where a list is long enough.
 */
@RunWith(AndroidJUnit4::class)
class PageBesideTheListTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val raw = RecordingStorage.rawDirectory(context)
    private val aside = File(context.filesDir, "raw-aside-for-PageBesideTheListTest")
    private val first = Written("20261127T091730Z-5a1e", startWallMs = 1795771050000, lengthMs = 607_000)
    private val second = Written("20261127T114330Z-5b2e", startWallMs = 1795779810000, lengthMs = 1_513_000)
    private lateinit var viewModel: RecordingsViewModel
    private var stack by mutableStateOf(PageStack())

    private val gone = context.getString(R.string.recording_gone)
    private val hint = context.getString(R.string.main_page_beside_none)

    /** A finished recording of one segment, [lengthMs] long, an odd length so that no other row has it. */
    private class Written(val segment: String, val startWallMs: Long, val lengthMs: Long)

    /**
     * The recordings already on the device set aside, both recordings written to the app's raw directory, where
     * Main reads them, and a new view model, as the app has on opening: nothing read yet.
     */
    @Before
    fun writeTwoRecordings() {
        if (raw.exists()) assertTrue("the recordings on the device set aside", raw.renameTo(aside))
        raw.mkdirs()
        for (written in listOf(first, second)) {
            val startMonoNs = 81_234_567_890_123
            val header = HeaderRecord(
                schema = RAW_SCHEMA,
                segment = written.segment,
                app = "test",
                sdk = "9.0.0",
                device = Device(make = "samsung", model = "SM-S931B", android = "16", api = 36),
                start = Stamp(wallMs = written.startWallMs, monoNs = startMonoNs),
                sensor = Sensor(id = "A1B2C3D4", name = "Polar H10 A1B2C3D4", address = "00:11:22:33:44:55"),
                sensorEpoch = "2000-01-01",
            )
            val end = EndRecord(wallMs = written.startWallMs + written.lengthMs, monoNs = startMonoNs + written.lengthMs * 1_000_000, reason = "user_stop")
            File(raw, "${written.segment}.jsonl").writeText(RawCodec.encode(header) + "\n" + RawCodec.encode(end) + "\n")
        }
        viewModel = RecordingsViewModel(context.applicationContext as Application)
    }

    /** The two recordings removed, from the bin too, and the recordings set aside put back. */
    @After
    fun removeTheRecordings() {
        val ids = setOf(first.segment, second.segment)
        val bin = RecordingStorage.bin(context)
        bin.list().filter { it.id in ids }.forEach(bin::deletePermanently)
        // Only the two were written to it, and what Main read of them.
        assertTrue("the test's recordings removed", raw.deleteRecursively())
        if (aside.exists()) assertTrue("the recordings on the device put back", aside.renameTo(raw))
    }

    /**
     * Main with the page [stack] puts beside its list, wired as the app wires them where two panes show:
     * Details on a row puts its page beside the list, and the page's Back, which it has no arrow for, closes
     * it. Laid out from the window's start at a tablet's width whatever screen the test runs on, so the list
     * the test taps is on a phone's screen too, and the page's pane runs off it.
     */
    private fun show() {
        rule.setContent {
            JabjotjaiTheme {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(width = 1232.dp, height = 800.dp)) {
                    val beside = stack.shown(twoPanes = true).besideMain
                    val listed by viewModel.list.collectAsState()
                    MainWithPage(
                        page = beside?.recordingId,
                        recordings = listed.recordings.isNotEmpty(),
                        list = {
                            MainScreen(
                                viewModel = viewModel,
                                running = null,
                                failure = null,
                                onStartWith = {},
                                onScan = {},
                                onOpenMonitor = {},
                                onOpenRecording = { stack = stack.besideMain(Page.Recording(it)) },
                                onViewRecording = {},
                                onOpenBin = {},
                                onResume = {},
                                justStarted = false,
                                onStartShown = {},
                                listState = rememberLazyListState(),
                                pageBeside = beside?.recordingId,
                            )
                        },
                        pageOf = { id ->
                            RecordingScreen(
                                viewModel = viewModel,
                                recordingId = id,
                                running = null,
                                onBack = { stack = stack.closed(Page.Recording(id)) },
                                onOpenMonitor = {},
                                onView = {},
                                besideList = true,
                            )
                        },
                    )
                }
            }
        }
    }

    /** Whether the view model's list, what Main and the page are drawn from, holds the recording. */
    private fun listed(written: Written) = viewModel.list.value.recordings.any { it.id == written.segment }

    /** The recording's row on Main, found by its length, "10m07s", which the page beside the list takes no tap on. */
    private fun row(written: Written) = hasClickAction() and hasText(Durations.short(context.resources, written.lengthMs))

    /** The ⋮ menu at the end of the recording's row, named by the time it started. */
    private fun menu(written: Written) = hasContentDescription(context.getString(R.string.main_row_more, RecordingText.time(context, written.startWallMs)))

    /** Whether the recording's page shows, by the day and time it started: its title, and a fact under it. */
    private fun showsItsPage(written: Written) =
        rule.onAllNodes(hasText(RecordingText.weekdayDateAndTime(context, written.startWallMs))).fetchSemanticsNodes().isNotEmpty()

    /** Main's list scrolled to the recording's row, below any newer recordings already on the device. */
    private fun scrollTo(written: Written) {
        rule.waitUntil(READ_MS) { listed(written) }
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(row(written))
    }

    private fun openBesideTheList(written: Written) {
        scrollTo(written)
        rule.onNode(menu(written)).performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText(context.getString(R.string.main_details)).performClick()
        rule.waitUntil(READ_MS) { showsItsPage(written) }
        assertEquals(PageStack().besideMain(Page.Recording(written.segment)), stack)
    }

    private fun moveToBinFromItsRow(written: Written) {
        scrollTo(written)
        rule.onNode(menu(written)).performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText(context.getString(R.string.main_delete)).performClick()
        rule.waitUntil(READ_MS) { !listed(written) }
        rule.waitForIdle()
    }

    private fun assertThePageClosed() {
        assertEquals("nothing beside the list", PageStack(), stack)
        rule.onNodeWithText(gone).assertDoesNotExist()
        rule.onNodeWithText(hint).assertExists()
    }

    @Test
    fun movedToTheBinFromItsRowItsPageCloses() {
        show()
        openBesideTheList(first)
        moveToBinFromItsRow(first)
        assertThePageClosed()
    }

    @Test
    fun movedToTheBinAmongThoseSelectedItsPageCloses() {
        show()
        openBesideTheList(first)
        rule.onNode(row(first)).performTouchInput { longClick() }
        rule.onNodeWithContentDescription(context.getString(R.string.main_selected_move)).performClick()
        rule.waitUntil(READ_MS) { !listed(first) }
        rule.waitForIdle()
        assertThePageClosed()
    }

    @Test
    fun anotherRecordingMovedToTheBinLeavesThePageAlone() {
        show()
        openBesideTheList(first)
        moveToBinFromItsRow(second)
        assertEquals(PageStack().besideMain(Page.Recording(first.segment)), stack)
        assertTrue("the page shows its recording", showsItsPage(first))
        rule.onNodeWithText(hint).assertDoesNotExist()
    }

    /**
     * Brought back beside the list after the operating system ended the app, the page comes before the list
     * is read, while no recording can be found in it: it stays, and shows its recording once the list is read.
     */
    @Test
    fun broughtBackBeforeTheListIsReadThePageStays() {
        stack = PageStack().besideMain(Page.Recording(first.segment))
        show()
        rule.waitUntil(READ_MS) { listed(first) }
        rule.waitForIdle()
        assertEquals(PageStack().besideMain(Page.Recording(first.segment)), stack)
        assertTrue("the page shows its recording", showsItsPage(first))
        rule.onNodeWithText(gone).assertDoesNotExist()
    }

    private companion object {
        const val READ_MS = 10_000L
    }
}
