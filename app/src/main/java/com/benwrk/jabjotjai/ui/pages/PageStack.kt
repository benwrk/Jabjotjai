package com.benwrk.jabjotjai.ui.pages

/** What the app can show. [key] names the page, and the recording it is of where it is of one. */
sealed interface Page {
    val key: String

    data object Main : Page {
        override val key = "main"
    }

    data object Picker : Page {
        override val key = "picker"
    }

    data object Bin : Page {
        override val key = "bin"
    }

    /** The running recording's monitor. */
    data object Monitor : Page {
        override val key = "monitor"
    }

    /** The settings for the whole app, reached from Main. */
    data object Settings : Page {
        override val key = "settings"
    }

    /** The licences of the software the app includes. */
    data object Licences : Page {
        override val key = "licences"
    }

    /** A recording's page. */
    data class Recording(val recordingId: String) : Page {
        override val key get() = PREFIX + recordingId

        internal companion object {
            const val PREFIX = "recording:"
        }
    }

    /** A finished recording, played back in the monitor. */
    data class View(val recordingId: String) : Page {
        override val key get() = PREFIX + recordingId

        internal companion object {
            const val PREFIX = "view:"
        }
    }

    companion object {
        /** The page whose key is [key]; null for a key no page has. */
        internal fun of(key: String): Page? = when {
            key.startsWith(Recording.PREFIX) -> Recording(key.removePrefix(Recording.PREFIX))
            key.startsWith(View.PREFIX) -> View(key.removePrefix(View.PREFIX))
            else -> listOf(Main, Picker, Bin, Monitor, Settings, Licences).firstOrNull { it.key == key }
        }
    }
}

/**
 * Where the app is: the page it shows, [top], and under it the pages Back goes through, down to
 * Main, from which Back leaves the app.
 */
data class PageStack(val pages: List<Page> = listOf(Page.Main)) {

    init {
        require(pages.first() == Page.Main) { "Main is under every page: $pages" }
    }

    val top: Page get() = pages.last()

    /** Where Back leads; null on Main. */
    val under: PageStack? get() = if (pages.size > 1) PageStack(pages.dropLast(1)) else null

    /** With [page] opened from the page shown, or gone back to where it is already under it. */
    fun opened(page: Page): PageStack = PageStack(pages.takeWhile { it != page } + page)

    /** With [page] closed, and whatever was opened from it. */
    fun closed(page: Page): PageStack = if (page == Page.Main) PageStack() else PageStack(pages.takeWhile { it != page })

    /**
     * With the running recording's monitor opened over Main, never over the page it was asked for
     * from, so Back from it goes to Main (decision `0039`); but over a recording being viewed, which
     * goes on (`docs/spec.md` 0.8 item 11).
     */
    fun withMonitor(): PageStack {
        val viewed = pages.take(pages.indexOfLast { it is Page.View } + 1)
        return PageStack(viewed.ifEmpty { listOf(Page.Main) }).opened(Page.Monitor)
    }

    /**
     * The recording's page opened straight over Main, which a window with room for two panes shows beside
     * Main's list rather than over it (decision `0136`); null when none is.
     */
    val besideMain: Page.Recording? get() = pages.getOrNull(1) as? Page.Recording

    /**
     * With [page] the recording's page beside Main's list, in place of any there, and nothing over Main:
     * where two panes show, Details on a row puts that row's page beside the list. On one pane it is
     * what [opened] gives from Main, the one page Details is on.
     */
    fun besideMain(page: Page.Recording): PageStack = PageStack().opened(page)

    /**
     * With the recording [recordingId] opened in the monitor by a tap on its row on Main. Where [twoPanes]
     * show, its page also goes beside Main's list, in place of any there, under the monitor, so Back from
     * the monitor comes back to the list with that recording's page beside it (decision `0136`). On one
     * pane the monitor opens over Main alone, as before.
     */
    fun viewedFromMain(recordingId: String, twoPanes: Boolean): PageStack {
        val viewed = Page.View(recordingId)
        return if (twoPanes) besideMain(Page.Recording(recordingId)).opened(viewed) else opened(viewed)
    }

    /**
     * What a window shows of these pages: those over the whole window, and the page beside Main's list.
     * With room for [twoPanes], a recording's page opened straight over Main goes beside its list and
     * leaves the pages over the whole window; Back still closes it first, as it would close the page
     * over Main. On one pane every page covers the whole window, as before (decision `0136`).
     */
    fun shown(twoPanes: Boolean): Shown {
        val beside = besideMain.takeIf { twoPanes } ?: return Shown(this, null)
        return Shown(PageStack(pages.filterIndexed { index, _ -> index != 1 }), beside)
    }

    /** What a window shows: [whole], the pages over the whole window, of which it shows the top, and [besideMain]. */
    data class Shown(val whole: PageStack, val besideMain: Page.Recording?)

    /** Once the running recording has ended: Main, unless a recording is being viewed, which goes on. */
    fun afterRecording(): PageStack = closed(Page.Monitor).takeIf { under -> under.pages.any { it is Page.View } } ?: PageStack()

    /** As one string, for the operating system to keep while the app is away. */
    fun save(): String = pages.joinToString("\n") { it.key }

    companion object {
        /** The stack [saved] holds, leaving out any page this version of the app does not have. */
        fun restore(saved: String): PageStack = PageStack(listOf(Page.Main) + saved.lines().mapNotNull(Page::of).filter { it != Page.Main })
    }
}
