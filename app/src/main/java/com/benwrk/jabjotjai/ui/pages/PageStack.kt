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
            else -> listOf(Main, Picker, Bin, Monitor, Licences).firstOrNull { it.key == key }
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

    /** Once the running recording has ended: Main, unless a recording is being viewed, which goes on. */
    fun afterRecording(): PageStack = closed(Page.Monitor).takeIf { under -> under.pages.any { it is Page.View } } ?: PageStack()

    /** As one string, for the operating system to keep while the app is away. */
    fun save(): String = pages.joinToString("\n") { it.key }

    companion object {
        /** The stack [saved] holds, leaving out any page this version of the app does not have. */
        fun restore(saved: String): PageStack = PageStack(listOf(Page.Main) + saved.lines().mapNotNull(Page::of).filter { it != Page.Main })
    }
}
