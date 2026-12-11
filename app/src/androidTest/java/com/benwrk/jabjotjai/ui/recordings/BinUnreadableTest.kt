package com.benwrk.jabjotjai.ui.recordings

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A bin that cannot be listed is said to be one, never taken for an empty one (`AGENTS.md`: a failure never
 * becomes the value that means nothing). It read "The bin is empty." with Empty the bin greyed, whatever it held.
 * The bin's directory is made one that cannot be listed by putting a file where it goes.
 */
@RunWith(AndroidJUnit4::class)
class BinUnreadableTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val binDirectory = File(context.filesDir, "bin")
    private val aside = File(context.filesDir, "bin-aside-for-BinUnreadableTest")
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
    fun aBinThatCannotBeListedSaysSoRatherThanThatItIsEmpty() {
        val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(context.applicationContext as Application)
        val viewModel = ViewModelProvider.create(store, factory)[RecordingsViewModel::class]
        rule.setContent { JabjotjaiTheme { BinScreen(viewModel, onBack = {}) } }
        rule.waitUntil(WAIT_MS) { viewModel.loaded.value }
        // The bin is listed just after the recordings.
        Thread.sleep(SETTLE_MS)
        rule.waitForIdle()
        assertTrue(
            "said to be empty",
            rule.onAllNodes(hasText(context.getString(R.string.bin_empty))).fetchSemanticsNodes().isEmpty(),
        )
        val message = (viewModel.inBin.value as BinListing.Unreadable).message
        val failed = context.getString(R.string.bin_list_failed, message)
        rule.onNode(hasText(failed)).assertExists()
        // Empty the bin is unavailable for that, and a tap on it says so.
        rule.onNodeWithContentDescription(context.getString(R.string.bin_empty_all))
            .assert(hasStateDescription(context.getString(R.string.unavailable_because, failed)))
            .performClick()
        // After the notice that the bin could not be read, which the page shows first.
        rule.waitUntil(SAID_WITHIN_MS) { rule.onAllNodes(hasText(failed)).fetchSemanticsNodes().size == 2 }
    }

    private companion object {
        const val WAIT_MS = 10_000L
        const val SETTLE_MS = 1_000L
        const val SAID_WITHIN_MS = 25_000L
    }
}
