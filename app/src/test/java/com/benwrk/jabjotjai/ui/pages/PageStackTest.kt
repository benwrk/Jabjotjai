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

    /** On one pane, as on every phone, each page covers the window, as before decision `0136`. */
    @Test
    fun onOnePaneEveryPageCoversTheWindow() {
        for (pages in listOf(stack(), stack(recording), stack(recording, view), stack(view), stack(Page.Bin), stack(recording, view, Page.Licences))) {
            assertEquals(PageStack.Shown(pages, null), pages.shown(twoPanes = false))
        }
    }

    @Test
    fun onTwoPanesARecordingsPageOpenedFromMainGoesBesideItsList() {
        assertEquals(PageStack.Shown(stack(), recording), stack(recording).shown(twoPanes = true))
        // What is opened from that page covers the window, and Back from it comes back to both.
        assertEquals(PageStack.Shown(stack(view), recording), stack(recording, view).shown(twoPanes = true))
        assertEquals(stack(recording), stack(recording, view).under)
        assertEquals(PageStack.Shown(stack(view, Page.Monitor), recording), stack(recording, view, Page.Monitor).shown(twoPanes = true))
        // Main alone has nothing beside it; and a page over Main that is not a recording's covers the window.
        assertEquals(PageStack.Shown(stack(), null), stack().shown(twoPanes = true))
        assertEquals(PageStack.Shown(stack(view), null), stack(view).shown(twoPanes = true))
        assertEquals(PageStack.Shown(stack(Page.Bin), null), stack(Page.Bin).shown(twoPanes = true))
    }

    @Test
    fun detailsOnTwoPanesReplaceThePageBesideTheList() {
        val other = Page.Recording("b")
        assertEquals(stack(other), stack(recording).besideMain(other))
        assertEquals(stack(other), stack().besideMain(other))
        // As Details does on one pane, from Main, the one page it is on.
        assertEquals(stack().opened(other), stack().besideMain(other))
        assertEquals(stack(), stack(other).closed(other))
    }

    /**
     * A recording's page beside the list closes itself once its recording has left the list (decision
     * `0136`), and may do so again while it fades out, after its own Move to bin closed it or another
     * recording's page took its place: closing it again leaves whatever is there.
     */
    @Test
    fun aPageBesideTheListClosedAgainLeavesWhatTookItsPlace() {
        val other = Page.Recording("b")
        assertEquals(PageStack.Shown(stack(), null), stack(recording).closed(recording).shown(twoPanes = true))
        assertEquals(stack(), stack().closed(recording))
        assertEquals(stack(other), stack(other).closed(recording))
        assertEquals(stack(other, Page.View("b")), stack(other, Page.View("b")).closed(recording))
    }

    /**
     * Where two panes show, a row's tap opens the recording in the monitor and puts its page beside Main's
     * list under it, so Back from the monitor comes back to that page beside the list (decision `0136`).
     * It first opened the monitor alone, as on one pane, and Back came back to the pane as it was.
     */
    @Test
    fun onTwoPanesARowsTapPutsItsPageBesideTheListUnderTheMonitor() {
        val tapped = stack().viewedFromMain("a", twoPanes = true)
        assertEquals(stack(recording, view), tapped)
        assertEquals(PageStack.Shown(stack(view), recording), tapped.shown(twoPanes = true))
        assertEquals(PageStack.Shown(stack(), recording), tapped.under?.shown(twoPanes = true))
        // In place of the page beside the list before it.
        assertEquals(stack(recording, view), stack(Page.Recording("b")).viewedFromMain("a", twoPanes = true))
    }

    /** On one pane, as on every phone, a row's tap opens the monitor over Main alone, as before decision `0136`. */
    @Test
    fun onOnePaneARowsTapOpensOnlyTheMonitor() {
        assertEquals(stack(view), stack().viewedFromMain("a", twoPanes = false))
        assertEquals(stack(), stack().viewedFromMain("a", twoPanes = false).under)
    }

    @Test
    fun everyPageIsRestoredAsItWasSaved() {
        for (saved in listOf(
            stack(),
            stack(Page.Picker),
            stack(Page.Bin),
            stack(recording, view, Page.Monitor, Page.Licences),
            stack(Page.Settings, Page.Licences),
        )) {
            assertEquals(saved, PageStack.restore(saved.save()))
        }
    }

    @Test
    fun aPageThisVersionDoesNotHaveIsLeftOut() {
        assertEquals(stack(recording), PageStack.restore("main\nsomething-newer\nrecording:a"))
        assertEquals(stack(), PageStack.restore(""))
    }
}
