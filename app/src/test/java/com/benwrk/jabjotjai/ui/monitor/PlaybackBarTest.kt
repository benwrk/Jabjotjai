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

    // The playback bar's plan (decision 0133), in dp: the three transport buttons 144, the time 81 at the
    // default text size and 146 at the largest, the speaker and the narrowest volume 116, and the speed
    // and the cog 97; and 6 between the time's right edge and the row's end on two rows, where the cog's
    // icon ends 14 in from its target's edge and the time's digits 8 in from its own. LIVE used to be a button of its own beside the time, with plans for it above or below;
    // it is now the time's at live, so the plan has only the time to place.

    /**
     * Where everything fits on one row, as on the test phone on its side, 847 wide, and on a tablet, the
     * time stays beside the transport.
     */
    @Test
    fun onOneRowTheTimeIsBesideTheTransport() {
        assertEquals(PlaybackPlan(rows = 1, timeLeft = 144), planPlayback(width = 847, transport = 144, time = 81, sound = 116, end = 97, inset = 6))
        assertEquals(PlaybackPlan(rows = 1, timeLeft = 144), planPlayback(width = 1230, transport = 144, time = 81, sound = 116, end = 97, inset = 6))
        assertEquals(PlaybackPlan(rows = 1, timeLeft = 144), planPlayback(width = 438, transport = 144, time = 81, sound = 116, end = 97, inset = 6))
    }

    /**
     * Where it does not, as on the test phone upright, 403 wide, or a foldable's cover screen, the time goes
     * to the end of the upper row, its digits ending over the cog's icon, under the timeline's live end.
     */
    @Test
    fun onTwoRowsTheTimeIsAtTheEndOfTheUpperRow() {
        assertEquals(PlaybackPlan(rows = 2, timeLeft = 437 - 81 - 6), planPlayback(width = 437, transport = 144, time = 81, sound = 116, end = 97, inset = 6))
        assertEquals(PlaybackPlan(rows = 2, timeLeft = 403 - 81 - 6), planPlayback(width = 403, transport = 144, time = 81, sound = 116, end = 97, inset = 6))
        // At the largest text size on a narrow phone.
        assertEquals(
            PlaybackPlan(rows = 2, timeLeft = 352 - 146 - 6),
            planPlayback(width = 352, transport = 144, time = 146, sound = 116, end = 126, inset = 6),
        )
    }

    /**
     * Exactly as wide as the transport and the time side by side, the two share the upper row, the time
     * right after the transport, as it is wherever its place at the row's end would overlap the transport.
     */
    @Test
    fun asWideAsTheTransportAndTheTimeTheTimeFollowsTheTransport() {
        assertEquals(PlaybackPlan(rows = 2, timeLeft = 144), planPlayback(width = 290, transport = 144, time = 146, sound = 116, end = 126, inset = 6))
    }

    /**
     * In a window too narrow for the transport and the time side by side, the time takes a row of its own,
     * above the transport, at the end, its digits over the cog's icon as on two rows; it stayed right after
     * the transport in what was left, where in a window 229 dp wide it broke inside, "−0:00:1" over "5", and a
     * timecode never breaks (decision `0135`). This test used to hold it there.
     */
    @Test
    fun tooNarrowForBothTheTimeTakesARowOfItsOwn() {
        assertEquals(
            PlaybackPlan(rows = 3, timeLeft = 289 - 146 - 6),
            planPlayback(width = 289, transport = 144, time = 146, sound = 116, end = 126, inset = 6),
        )
        assertEquals(
            PlaybackPlan(rows = 3, timeLeft = 212 - 146 - 6),
            planPlayback(width = 212, transport = 144, time = 146, sound = 116, end = 126, inset = 6),
        )
        // A window narrower than the time with its inset keeps it at the row's start.
        assertEquals(PlaybackPlan(rows = 3, timeLeft = 0), planPlayback(width = 150, transport = 144, time = 146, sound = 116, end = 126, inset = 6))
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
