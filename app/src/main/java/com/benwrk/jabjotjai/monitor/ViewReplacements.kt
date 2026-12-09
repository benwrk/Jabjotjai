package com.benwrk.jabjotjai.monitor

/**
 * Counts the times the view's content has been replaced all at once, which is when every automatic
 * scale fits everything the screen shows afresh, the waveforms' ([AutoScale.fit]) and heart rate's and
 * RR's ([TrendScaleHold.inView]); otherwise each follows its own rule from the scale it has (decision
 * `0118`). The one place that says when.
 *
 * The content is replaced all at once when the playhead lands somewhere else, which the player counts
 * ([Shown.replaced]): a drag let go, a jump, a tap on the timeline, or going back to live. And when the
 * screen starts showing, as the monitor opens or the app comes back to the front, the first content it
 * shows after the one it had: the sweep appears already full of recent trace. Not when a paused
 * playhead plays on, where the view does not move, nor when a recording resumed after an interruption
 * at live starts a segment, whose trace starts empty and grows as at any other time.
 *
 * Plain Kotlin, so its rule can be tested; not thread-safe.
 */
class ViewReplacements {

    /** What [Shown.replaced] was at the last look; null before the first. */
    private var replaced: Int? = null

    /** The content on the screen when it [started] showing, until other content takes its place. */
    private var startedWith: Any? = null

    private var awaitingNew = false

    private var count = 0

    /**
     * The screen has started showing, as when the monitor opens or the app comes back to the front,
     * with [content] on it, which may be what it showed when it was last on screen. The first other
     * content it shows replaces the view.
     */
    fun started(content: Any?) {
        startedWith = content
        awaitingNew = true
    }

    /**
     * How many times the view's content has been replaced, once [content] is on the screen and the
     * player has counted [replaced] moves of the playhead that replace it (see [Shown.replaced]). The
     * same answer for the same two, however often asked.
     */
    fun at(content: Any?, replaced: Int): Int {
        val moved = this.replaced != null && replaced != this.replaced
        this.replaced = replaced
        if (moved || (awaitingNew && content !== startedWith)) {
            count++
            awaitingNew = false
        }
        return count
    }
}
