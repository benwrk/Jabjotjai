package com.benwrk.jabjotjai.monitor

/**
 * Where the monitor is in a recording: at live, or at a moment in the past, played at a speed or
 * paused, like a live video stream that can be rewound. All times of the recording are on the
 * device's monotonic clock, the one every raw record's receive time uses.
 *
 * Pure: every change takes the real time as an argument, `nowNs`, so it can be tested without a
 * clock. For the running recording, now is also the live edge, where its timeline ends. A finished
 * recording's timeline ends at its [Past.endNs] instead, and the real time only moves the playhead.
 */
sealed interface Playback {

    /** Showing what has just arrived. */
    data object Live : Playback

    /**
     * Showing the past: at [anchorNs] of the recording when the real clock read [anchorNowNs], and
     * moving on from there at [speed] unless [paused]. [endNs] is the end of a finished recording,
     * where playing stops and which the playhead never passes; null for the running recording,
     * whose end is now.
     */
    data class Past(val anchorNs: Long, val anchorNowNs: Long, val speed: Float, val paused: Boolean, val endNs: Long? = null) : Playback

    companion object {
        /** The speeds offered. Live plays at 1×; slower falls behind it, faster catches up. */
        val SPEEDS = listOf(0.5f, 1f, 2f, 4f, 8f)

        /** Within this of live counts as live, so a catch-up or a seek to the end lands there. */
        const val LIVE_WITHIN_NS: Long = 1_000_000_000L

        /**
         * A finished recording at [startNs], where viewing it begins: [paused] while it is read, and
         * playing from there once it has been (`docs/spec.md` `playback`). It is never live.
         */
        fun finished(startNs: Long, endNs: Long, nowNs: Long, paused: Boolean = true): Past = Past(startNs, nowNs, 1f, paused, endNs = endNs)
    }
}

/**
 * Where the timeline of a finished recording whose last line was received at [lastLineNs] ends, and
 * playing it stops: [Sweep.DISPLAY_LATENCY_NS] after that line, since a waveform is drawn that far
 * behind the playhead. Stopped at the last line itself, the playhead left the last second of ECG and
 * motion never drawn.
 */
fun finishedEndNs(lastLineNs: Long): Long = lastLineNs + Sweep.DISPLAY_LATENCY_NS

/** The moment of the recording to show at real time [nowNs]; never past a finished recording's end. */
fun Playback.positionNs(nowNs: Long): Long = when (this) {
    Playback.Live -> nowNs
    is Playback.Past -> {
        val position = if (paused) anchorNs else anchorNs + ((nowNs - anchorNowNs) * speed.toDouble()).toLong()
        if (endNs != null) minOf(position, endNs) else position
    }
}

/** The speed playing at: 1× at live. */
val Playback.speed: Float
    get() = when (this) {
        Playback.Live -> 1f
        is Playback.Past -> speed
    }

/** Whether time is standing still. */
val Playback.paused: Boolean get() = this is Playback.Past && paused

/** Whether this is a finished recording's playback with its playhead at the end, where there is nothing more to play. */
fun Playback.atEnd(nowNs: Long): Boolean = this is Playback.Past && endNs != null && positionNs(nowNs) >= endNs

/**
 * Moves to [targetNs], kept between the recording's [startNs] and now; a target within
 * [Playback.LIVE_WITHIN_NS] of now goes to live. A finished recording's playback is kept between
 * [startNs] and its end instead, and never goes live. Seeking keeps the speed and whether it is
 * paused.
 */
fun Playback.seek(targetNs: Long, startNs: Long, nowNs: Long): Playback {
    if (this is Playback.Past && endNs != null) {
        return copy(anchorNs = targetNs.coerceAtMost(endNs).coerceAtLeast(startNs), anchorNowNs = nowNs)
    }
    if (targetNs >= nowNs - Playback.LIVE_WITHIN_NS) return Playback.Live
    return Playback.Past(targetNs.coerceAtLeast(startNs), nowNs, speed, paused)
}

/** Plays at [newSpeed] from where it is now. Live stays live at 1× or faster, and falls behind slower. */
fun Playback.withSpeed(newSpeed: Float, nowNs: Long): Playback = when (this) {
    Playback.Live -> if (newSpeed >= 1f) Playback.Live else Playback.Past(nowNs, nowNs, newSpeed, paused = false)
    is Playback.Past -> copy(anchorNs = positionNs(nowNs), anchorNowNs = nowNs, speed = newSpeed)
}

/**
 * Pauses, or plays on from where it was paused. Pausing live holds the current moment. A finished
 * recording paused at its end stays paused: there is nothing after it to play.
 */
fun Playback.togglePause(nowNs: Long): Playback = when (this) {
    Playback.Live -> Playback.Past(nowNs, nowNs, 1f, paused = true)
    is Playback.Past -> if (paused && atEnd(nowNs)) this else copy(anchorNs = positionNs(nowNs), anchorNowNs = nowNs, paused = !paused)
}

/**
 * Live once playback at real time or faster is within a second of live; otherwise unchanged.
 * Slower playback stays in the past even there: 0.5× chosen at live starts at live and falls
 * behind it from then on (`docs/spec.md` `play-pause-speed`). A finished recording played to its end is
 * paused there instead, at any speed (`docs/spec.md` `playback`).
 */
fun Playback.caughtUp(nowNs: Long): Playback {
    if (this !is Playback.Past || paused) return this
    if (endNs != null) return if (positionNs(nowNs) >= endNs) copy(anchorNs = endNs, anchorNowNs = nowNs, paused = true) else this
    return if (speed >= 1f && positionNs(nowNs) >= nowNs - Playback.LIVE_WITHIN_NS) Playback.Live else this
}

/**
 * Moves the playhead [byNs] from where it is now, back if negative, as [seek] does: kept to the
 * recording, live if it lands within a second of now, and playing or paused as before.
 */
fun Playback.jump(byNs: Long, startNs: Long, nowNs: Long): Playback = seek(positionNs(nowNs) + byNs, startNs, nowNs)

/** Paused at [targetNs], at the same speed, still bounded by a finished recording's end. */
fun Playback.pausedAt(
    targetNs: Long,
    nowNs: Long,
): Playback.Past = Playback.Past(targetNs, nowNs, speed, paused = true, endNs = (this as? Playback.Past)?.endNs)

/** How far the jump buttons move the playhead. */
const val JUMP_NS: Long = 15_000_000_000L
