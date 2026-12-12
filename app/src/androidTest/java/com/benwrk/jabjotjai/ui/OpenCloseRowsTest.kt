package com.benwrk.jabjotjai.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.recordings.RecordingStorage
import com.benwrk.jabjotjai.ui.monitor.DisplaySheet
import com.benwrk.jabjotjai.ui.recordings.MainScreen
import com.benwrk.jabjotjai.ui.recordings.OwnedViewModels
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Every row that opens and closes with a tap has Material's expand icon at its end and is heard as open or
 * closed, as a recording's files on its page already were: Main's row of data that cannot be read and the cog
 * menu's traces were drawn with "▸" and "▾" before them, which a screen reader read out or skipped, and heard as
 * neither open nor closed.
 */
@RunWith(AndroidJUnit4::class)
class OpenCloseRowsTest {

    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val viewModels = OwnedViewModels()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val open = context.getString(R.string.section_open)
    private val closed = context.getString(R.string.section_closed)

    @Test
    fun mainsRowOfDataThatCannotBeReadIsHeardAsOpenOrClosed() {
        val raw = RecordingStorage.rawDirectory(context)
        val aside = File(context.filesDir, "raw-aside-for-OpenCloseRowsTest")
        if (raw.exists()) assertTrue("the recordings on the device set aside", raw.renameTo(aside))
        raw.mkdirs()
        File(raw, "20261201T000000Z-dead.jsonl").writeText("not a record\n")
        try {
            val viewModel = viewModels.recordings()
            rule.setContent {
                JabjotjaiTheme {
                    MainScreen(
                        viewModel = viewModel,
                        running = null,
                        failure = null,
                        onStartWith = {},
                        onScan = {},
                        onOpenMonitor = {},
                        onOpenRecording = {},
                        onViewRecording = {},
                        onOpenBin = {},
                        onResume = {},
                        justStarted = null,
                        onStartShown = {},
                        listState = rememberLazyListState(),
                    )
                }
            }
            val row = hasText(context.getString(R.string.main_unreadable))
            rule.waitUntil(WAIT_MS) { rule.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
            rule.onNode(row and hasStateDescription(closed)).performScrollTo().performClick()
            rule.onNode(row and hasStateDescription(open)).assertExists()
            rule.onAllNodesWithText("▸", substring = true).fetchSemanticsNodes().let { assertTrue("an arrow drawn in the text", it.isEmpty()) }
        } finally {
            raw.deleteRecursively()
            if (aside.exists()) aside.renameTo(raw)
        }
    }

    @Test
    fun theCogMenusTracesAreHeardAsOpenOrClosed() {
        rule.setContent {
            JabjotjaiTheme { DisplaySheet(settings = DisplaySettings(), stepInUse = { null }, rangeInUse = { null }, onChange = {}, onDismiss = {}) }
        }
        val first = hasText("1 · ", substring = true)
        rule.onNode(first and hasStateDescription(closed)).performClick()
        rule.onNode(first and hasStateDescription(open)).assertExists()
        rule.onAllNodesWithText("▾", substring = true).fetchSemanticsNodes().let { assertTrue("an arrow drawn in the text", it.isEmpty()) }
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
