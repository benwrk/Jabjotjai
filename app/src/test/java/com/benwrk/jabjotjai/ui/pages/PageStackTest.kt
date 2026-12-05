package com.benwrk.jabjotjai.ui.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageStackTest {

    private val recording = Page.Recording("a")
    private val view = Page.View("a")

    private fun stack(vararg pages: Page) = PageStack(listOf(Page.Main, *pages))

    @Test
    fun backLeadsToThePageUnderAndLeavesTheAppFromMain() {
        assertEquals(stack(recording), stack(recording, view).under)
        assertEquals(stack(), stack(recording).under)
        assertNull(stack().under)
    }

    @Test
    fun openingAPageTwiceOpensItOnce() {
        assertEquals(stack(view), stack().opened(view))
        assertEquals(stack(view), stack().opened(view).opened(view))
    }

    @Test
    fun openingAPageAlreadyUnderGoesBackToIt() {
        assertEquals(stack(recording), stack(recording, view).opened(recording))
        assertEquals(stack(), stack(recording, view).opened(Page.Main))
    }

    @Test
    fun closingAPageClosesWhatWasOpenedFromItAndAPageAlreadyClosedChangesNothing() {
        assertEquals(stack(), stack(recording, view).closed(recording))
        assertEquals(stack(recording), stack(recording, view).closed(view))
        assertEquals(stack(recording), stack(recording).closed(view))
        assertEquals(stack(), stack(recording).closed(Page.Main))
    }

    @Test
    fun theMonitorOpensOverMainOrOverTheRecordingBeingViewed() {
        assertEquals(stack(Page.Monitor), stack().withMonitor())
        assertEquals(stack(Page.Monitor), stack(Page.Bin).withMonitor())
        assertEquals(stack(Page.Monitor), stack(recording).withMonitor())
        assertEquals(stack(recording, view, Page.Monitor), stack(recording, view).withMonitor())
        // Asked for again, as by the notification's Stop, it stays where it is.
        assertEquals(stack(view, Page.Monitor), stack(view, Page.Monitor).withMonitor())
        assertEquals(stack(Page.Monitor), stack(Page.Monitor, Page.Licences).withMonitor())
        assertEquals(stack(view, Page.Monitor), stack(view, Page.Licences).withMonitor())
    }

    @Test
    fun aRecordingEndingLeadsToMainUnlessOneIsBeingViewed() {
        assertEquals(stack(), stack(Page.Monitor).afterRecording())
        assertEquals(stack(), stack(Page.Bin).afterRecording())
        assertEquals(stack(), stack(recording).afterRecording())
        assertEquals(stack(recording, view), stack(recording, view).afterRecording())
        assertEquals(stack(view), stack(view, Page.Monitor).afterRecording())
        assertEquals(stack(), stack(Page.Monitor, Page.Licences).afterRecording())
        assertEquals(stack(view, Page.Licences), stack(view, Page.Licences).afterRecording())
    }

    @Test
    fun everyPageIsRestoredAsItWasSaved() {
        for (saved in listOf(stack(), stack(Page.Picker), stack(Page.Bin), stack(recording, view, Page.Monitor, Page.Licences))) {
            assertEquals(saved, PageStack.restore(saved.save()))
        }
    }

    @Test
    fun aPageThisVersionDoesNotHaveIsLeftOut() {
        assertEquals(stack(recording), PageStack.restore("main\nsomething-newer\nrecording:a"))
        assertEquals(stack(), PageStack.restore(""))
    }
}
