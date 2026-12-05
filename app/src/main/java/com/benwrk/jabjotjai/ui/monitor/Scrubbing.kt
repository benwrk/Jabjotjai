package com.benwrk.jabjotjai.ui.monitor

import com.benwrk.jabjotjai.R

/**
 * How fast the timeline's knob follows the finger sideways, by how far up from the timeline the
 * finger is, and the words that say so while dragging (decision `0063`). Four speeds, named as
 * Apple's iPod app on the iPhone named them, where the finger moves down from a scrubber at the top
 * of the screen rather than up from a timeline at the bottom: full (Apple's "hi-speed"), half,
 * quarter and fine. Fine is an eighth, as in the example of fine scrubbing in Apple's patent
 * application; OBSlider, which copies Apple's, takes a tenth.
 *
 * @param rate the share of the finger's sideways movement the knob makes
 */
internal enum class ScrubSpeed(val rate: Float, val words: Int) {
    FULL(1f, R.string.scrub_speed_full),
    HALF(0.5f, R.string.scrub_speed_half),
    QUARTER(0.25f, R.string.scrub_speed_quarter),
    FINE(0.125f, R.string.scrub_speed_fine),
    ;

    companion object {
        /** The speed with the finger [aboveDp] above the timeline's line; below it counts as on it. */
        fun at(aboveDp: Float): ScrubSpeed = entries[(aboveDp / SCRUB_BAND_DP).toInt().coerceIn(0, entries.size - 1)]
    }
}

/**
 * How high each band of [ScrubSpeed] is, from the timeline's line up: OBSlider's 50, which it counts
 * in iOS points from its track, here in dp, about 8 mm (decision `0063`). The first band takes in
 * the whole of the timeline's target, which reaches 36 dp above the line, so a drag starts at full
 * speed wherever on the timeline it starts.
 */
internal const val SCRUB_BAND_DP = 50f

/**
 * How far the finger moves up or down before the band it is in is taken to change. A finger
 * sliding sideways wobbles up and down a little; without this, a wobble on a band's edge would
 * flicker between two speeds, and every small move down would draw the knob back toward the finger.
 */
internal const val SCRUB_PLAY_DP = 8f

/**
 * One drag along the timeline, made finer as the finger moves up from it (decision `0063`), in
 * fractions of the timeline from 0 to 1.
 *
 * Within the first band the knob is under the finger, as on any slider. Above it, the knob moves by
 * [ScrubSpeed.rate] of the finger's sideways movement, so it drifts from under the finger. Coming
 * back down draws it back toward the finger in step with the height lost, so it is under the finger
 * again as the finger comes into the first band, with no jump, and a drag to the end can always
 * reach the end. OBSlider draws its knob back toward the finger as it comes down in the same way,
 * though by a share that depends on the height rather than in step with it.
 *
 * The height used is the finger's with [SCRUB_PLAY_DP] of play either way: it follows the finger
 * only once the finger is more than that above or below it.
 */
internal class FineScrub {

    /** Where the finger was last reported along the timeline, or null until it is in this drag. */
    private var finger: Float? = null

    /** The finger's height above the timeline's line, with play, in dp. */
    private var heightDp = 0f

    /** Where the knob is along the timeline. */
    var knob: Float = 0f
        private set

    /** The speed the knob follows the finger at now. */
    val speed: ScrubSpeed get() = ScrubSpeed.at(heightDp)

    /** A new touch, [aboveDp] above the line: the next place the finger is reported at is where the knob goes. */
    fun start(aboveDp: Float) {
        finger = null
        heightDp = aboveDp.coerceAtLeast(0f)
    }

    /**
     * The finger is now [aboveDp] above the line. Coming down above the first band draws the knob
     * toward the finger by the share it came down of the height it had above that band. Returns
     * whether the knob moved.
     */
    fun moveTo(aboveDp: Float): Boolean {
        val finger = aboveDp.coerceAtLeast(0f)
        val before = heightDp
        heightDp = heightDp.coerceIn(finger - SCRUB_PLAY_DP, finger + SCRUB_PLAY_DP)
        val place = this.finger ?: return false
        val wasAbove = before - SCRUB_BAND_DP
        if (heightDp >= before || wasAbove <= 0f) return false
        val isAbove = (heightDp - SCRUB_BAND_DP).coerceAtLeast(0f)
        val moved = place + (knob - place) * (isAbove / wasAbove)
        if (moved == knob) return false
        knob = moved
        return true
    }

    /**
     * The drag has ended. Until the next touch, the knob goes wherever it is next told, as a key or
     * a screen reader moves it, rather than by the speed the drag ended at.
     */
    fun end() {
        finger = null
        heightDp = 0f
    }

    /** The finger is now at [fraction] along the timeline. Returns where the knob goes. */
    fun along(fraction: Float): Float {
        val last = finger
        knob = if (last == null || speed == ScrubSpeed.FULL) fraction else (knob + (fraction - last) * speed.rate).coerceIn(0f, 1f)
        finger = fraction
        return knob
    }
}
