package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import android.content.Context
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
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
 * Where the bin cannot be read, Main shows its icon with a warning's mark, heard as "Bin, could not be read", so
 * the bin's page, which says why, can be reached. Main hid the icon then, as it hides it for an empty bin, so a
 * bin that could not be read looked empty there. The bin's directory is made one that cannot be listed by
 * putting a file where it goes, as `BinUnreadableTest` does.
 */
@RunWith(AndroidJUnit4::class)
class BinIconUnreadableTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val binDirectory = File(context.filesDir, "bin")
    private val aside = File(context.filesDir, "bin-aside-for-BinIconUnreadableTest")
    private val store = ViewModelStore()

    @Before
    fun putAFileWhereTheBinGoes() {
        if (binDirectory.exists()) assertTrue("the bin set aside", binDirectory.renameTo(aside))
        assertTrue("a file where the bin goes", binDirectory.createNewFile())
    }

    @After
    fun putTheBinBack() {
        store.clear()
        if (binDirectory.isFile) binDirectory.delete()
        if (aside.exists()) assertTrue("the bin put back", aside.renameTo(binDirectory))
    }

    @Test
    fun mainShowsTheBinWithAWarningWhereItCannotBeRead() {
        val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(context.applicationContext as Application)
        val viewModel = ViewModelProvider.create(store, factory)[RecordingsViewModel::class]
        var opened = 0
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
                    onOpenBin = { opened++ },
                    onResume = {},
                    justStarted = null,
                    onStartShown = {},
                    listState = rememberLazyListState(),
                )
            }
        }
        val icon = hasContentDescription(context.getString(R.string.main_bin_unreadable))
        rule.waitUntil(WAIT_MS) { rule.onAllNodes(icon).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription(context.getString(R.string.main_bin_unreadable)).performClick()
        assertEquals(1, opened)
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
