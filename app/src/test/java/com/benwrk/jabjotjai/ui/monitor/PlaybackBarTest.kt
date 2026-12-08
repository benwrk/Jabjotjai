// `Dp` is a value class, so `assertEquals` compares two boxed `Dp`s; the IDE reads the expected one as
// the `float` it wraps, against a `Dp`.
@file:Suppress("AssertBetweenInconvertibleTypes")

package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackBarTest {

    @Test
    fun theSliderHasItsFullWidthWhereThereIsRoom() {
        assertEquals(VOLUME_SLIDER_WIDTH, volumeSliderWidth(600.dp))
        assertEquals(VOLUME_SLIDER_WIDTH, volumeSliderWidth(TARGET_SIZE + VOLUME_SLIDER_WIDTH))
    }

    /** Widths at which the speaker and the slider share what the other controls leave. */
    @Test
    fun theSliderTakesWhatIsLeftAfterTheSpeaker() {
        assertEquals(72.dp, volumeSliderWidth(120.dp))
        assertEquals(MIN_VOLUME_SLIDER_WIDTH, volumeSliderWidth(TARGET_SIZE + MIN_VOLUME_SLIDER_WIDTH))
    }

    @Test
    fun belowTheNarrowestUsableWidthThereIsNoSlider() {
        assertNull(volumeSliderWidth(TARGET_SIZE + MIN_VOLUME_SLIDER_WIDTH - 1.dp))
        assertNull(volumeSliderWidth(TARGET_SIZE))
        assertNull(volumeSliderWidth(0.dp))
    }

    /** The widths on the test phone at the default text size, in dp: the bar's 403 upright and 847 on its side. */
    @Test
    fun theControlsTakeOneRowWhereTheyAllFitAndOtherwiseTwo() {
        assertEquals(PlaybackRows.ONE, planPlayback(width = 847, transport = 225, live = 62, sound = 116, end = 97))
        assertEquals(PlaybackRows.ONE, planPlayback(width = 500, transport = 225, live = 62, sound = 116, end = 97))
        assertEquals(PlaybackRows.LIVE_ABOVE, planPlayback(width = 499, transport = 225, live = 62, sound = 116, end = 97))
        assertEquals(PlaybackRows.LIVE_ABOVE, planPlayback(width = 403, transport = 225, live = 62, sound = 116, end = 97))
    }

    /** At the largest text size on a narrow phone, the time leaves LIVE no room beside it. */
    @Test
    fun liveGoesBelowWhereTheTimeLeavesItNoRoom() {
        assertEquals(PlaybackRows.LIVE_ABOVE, planPlayback(width = 380, transport = 290, live = 90, sound = 116, end = 126))
        assertEquals(PlaybackRows.LIVE_BELOW, planPlayback(width = 379, transport = 290, live = 90, sound = 116, end = 126))
    }

    /** A finished recording has no LIVE and no sound. */
    @Test
    fun aFinishedRecordingsFewerControlsFitOneRowUpright() {
        assertEquals(PlaybackRows.ONE, planPlayback(width = 403, transport = 225, live = 0, sound = 0, end = 97))
    }

    @Test
    fun aTimelineWithNoGapsIsOneLine() {
        assertEquals(listOf(line(0f, 1000f)), linePieces(1000f, emptyList(), minGapPx = 8f))
    }

    /** A night of 8 hours interrupted for 3, from its second hour. */
    @Test
    fun aGapIsAPieceOfTheLineAsLongAsTheGap() {
        assertEquals(listOf(line(0f, 125f), gap(125f, 500f), line(500f, 1000f)), linePieces(1000f, listOf(0.125f..0.5f), minGapPx = 8f))
    }

    /** A dropout of 6 s in that night is under a pixel wide, so it is drawn as wide as the narrowest gap, about its middle. */
    @Test
    fun aShortGapIsWidenedAboutItsMiddle() {
        val sixSeconds = 6f / (8 * 60 * 60)
        val gap = (0.5f - sixSeconds / 2)..(0.5f + sixSeconds / 2)
        assertEquals(listOf(line(0f, 496f), gap(496f, 504f), line(504f, 1000f)), linePieces(1000f, listOf(gap), minGapPx = 8f).map(::rounded))
    }

    /**
     * A dropout under way at live is at the line's end, and is widened back from its end rather than
     * past it. The line still runs to the end, through the gap, where a break used to read as the line
     * ending there (decision `0077`).
     */
    @Test
    fun aShortGapAtAnEndIsWidenedWithinTheLine() {
        assertEquals(listOf(line(0f, 992f), gap(992f, 1000f)), linePieces(1000f, listOf(0.9999f..1f), minGapPx = 8f).map(::rounded))
        assertEquals(listOf(gap(0f, 8f), line(8f, 1000f)), linePieces(1000f, listOf(0f..0.0001f), minGapPx = 8f).map(::rounded))
    }

    @Test
    fun gapsThatOverlapOnceWidenedAreOnePieceWithNoSliverOfLineBetween() {
        assertEquals(
            listOf(line(0f, 496f), gap(496f, 506f), line(506f, 1000f)),
            linePieces(1000f, listOf(0.5f..0.5f, 0.502f..0.502f), minGapPx = 8f).map(::rounded),
        )
    }

    @Test
    fun gapsThatMeetAreOnePiece() {
        assertEquals(
            listOf(line(0f, 100f), gap(100f, 300f), line(300f, 1000f)),
            linePieces(1000f, listOf(0.1f..0.2f, 0.2f..0.3f), minGapPx = 8f).map(::rounded),
        )
    }

    @Test
    fun aRecordingThatIsAllGapIsOneGap() {
        assertEquals(listOf(gap(0f, 1000f)), linePieces(1000f, listOf(0f..1f), minGapPx = 8f))
    }

    private fun line(from: Float, to: Float) = LinePiece(from..to, gap = false)

    private fun gap(from: Float, to: Float) = LinePiece(from..to, gap = true)

    /** To the nearest thousandth of a pixel, so float arithmetic does not decide a test about whole pixels. */
    private fun rounded(piece: LinePiece): LinePiece =
        piece.copy(range = (Math.round(piece.range.start * 1000) / 1000f)..(Math.round(piece.range.endInclusive * 1000) / 1000f))
}
