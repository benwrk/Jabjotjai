package com.benwrk.jabjotjai.ui.monitor

import android.view.ViewConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.monitor.TimelineGap
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The timeline shows where the recording has nothing recorded, by sight and in words, and a drag
 * along it is made finer as the finger moves up from it (decision `0063`).
 */
@RunWith(AndroidJUnit4::class)
class TimelineTest {

    @get:Rule
    val rule = createComposeRule()

    private var playback by mutableStateOf<Playback>(Playback.finished(startNs = 0L, endNs = LENGTH_NS, nowNs = LENGTH_NS))

    /** Each moment the bar was told the timeline was dragged to. */
    private val scrubs = mutableListOf<Long>()

    /**
     * A finished recording of two minutes with nothing recorded from 1:00 to 1:30, on the monitor's
     * black, with room above for a finger moved up from the timeline, played to [playsToNs].
     */
    private fun show(playsToNs: Long = LENGTH_NS) {
        rule.setContent {
            Box(Modifier.background(MonitorColors.Background).padding(top = ROOM_ABOVE).requiredWidth(WIDTH).testTag(BAR)) {
                PlaybackBar(
                    playback = playback,
                    startNs = 0L,
                    nowNs = playsToNs,
                    endNs = playsToNs,
                    recordedToNs = LENGTH_NS,
                    settings = DisplaySettings(),
                    onSettings = {},
                    onTogglePause = {},
                    onScrub = { scrubs += it },
                    onSeek = {},
                    onSpeed = {},
                    onLive = {},
                    onJump = {},
                    onOpenSettings = {},
                    finished = true,
                    gaps = listOf(TimelineGap(GAP_FROM_NS, GAP_TO_NS)),
                )
            }
        }
    }

    /**
     * Where nothing was recorded the line runs on as a thinner stretch in the dim grey of the line
     * ahead of the knob (decision `0077`), where it used to break, and a break at an end read as the
     * line ending there. Ahead of the knob the gap shows by being thinner; behind it, by being dimmer.
     */
    @Test
    fun theLineRunsOnThinAndDimWhereNothingWasRecorded() {
        show()
        // The knob at the start, so the whole line is ahead of it: the secondary grey at 30%, about
        // 0.18 on black, 3 dp thick, and over the gap 1 dp.
        val ahead = lineBrightness()
        for (fraction in LINE) {
            assertTrue("line at $fraction: ${ahead(fraction, 0f)}", ahead(fraction, 0f) > 0.1f)
            assertTrue("line's edge at $fraction: ${ahead(fraction, 1f)}", ahead(fraction, 1f) > 0.1f)
        }
        for (fraction in GAP) {
            assertTrue("gap at $fraction: ${ahead(fraction, 0f)}", ahead(fraction, 0f) > 0.1f)
            assertTrue("gap's edge at $fraction: ${ahead(fraction, 1f)}", ahead(fraction, 1f) < 0.03f)
        }

        // The knob at the end, so the whole line is behind it and bright, about 0.7, but for the gap.
        playback = Playback.Past(anchorNs = LENGTH_NS, anchorNowNs = LENGTH_NS, speed = 1f, paused = true, endNs = LENGTH_NS)
        val played = lineBrightness()
        for (fraction in LINE) assertTrue("played line at $fraction: ${played(fraction, 0f)}", played(fraction, 0f) > 0.5f)
        for (fraction in GAP) assertTrue("gap behind the knob at $fraction: ${played(fraction, 0f)}", played(fraction, 0f) in 0.1f..0.3f)
    }

    /**
     * How bright the bar is at a fraction along the line, and a number of dp above its middle. The line
     * is centred in the timeline's 24 dp at the top of the bar, and runs between the knob's centre at
     * either end: 12 dp in from each side, then half the knob's 10 dp.
     */
    private fun lineBrightness(): (Float, Float) -> Float {
        rule.waitForIdle()
        val image = rule.onNodeWithTag(BAR).captureToImage().toPixelMap()
        val density = rule.density.density
        val lineStart = 17.dp.value * density
        val lineWidth = image.width - 2 * lineStart
        return { fraction, aboveDp ->
            val pixel = image[(lineStart + fraction * lineWidth).toInt(), ((12f - aboveDp) * density).toInt()]
            maxOf(pixel.red, pixel.green, pixel.blue)
        }
    }

    @Test
    fun aScreenReaderHearsWhenTheKnobIsInAGap() {
        show()
        val timeline = rule.onNodeWithContentDescription("Recording timeline")
        timeline.assert(hasStateDescription("0 seconds into 2 minutes"))
        playback = Playback.Past(anchorNs = 75_000_000_000L, anchorNowNs = LENGTH_NS, speed = 1f, paused = true, endNs = LENGTH_NS)
        rule.waitForIdle()
        timeline.assert(hasStateDescription("1 minute 15 seconds into 2 minutes, in a gap"))
        // Recording resumed at the gap's end, so that moment is no longer in it.
        playback = Playback.Past(anchorNs = GAP_TO_NS, anchorNowNs = LENGTH_NS, speed = 1f, paused = true, endNs = LENGTH_NS)
        rule.waitForIdle()
        timeline.assert(hasStateDescription("1 minute 30 seconds into 2 minutes"))
    }

    /**
     * A finished recording plays on for a second past its last line, so its waveforms draw the last of
     * it, but its line and its length stop at that line, as Main's length does (`docs/spec.md` 0.13
     * item 69): the knob is at the line's end from the last line on, and the time shown and heard never
     * passes the length. Counted to where playing ends, the bar said 0:02:01 of a recording Main called 2m.
     */
    @Test
    fun aFinishedRecordingsLengthCountsToItsLastLineThoughItPlaysASecondPastIt() {
        val playsToNs = LENGTH_NS + 1_000_000_000L
        show(playsToNs)
        val timeline = rule.onNodeWithContentDescription("Recording timeline")
        for (positionNs in listOf(LENGTH_NS, LENGTH_NS + 500_000_000L, playsToNs)) {
            playback = Playback.Past(anchorNs = positionNs, anchorNowNs = playsToNs, speed = 1f, paused = true, endNs = playsToNs)
            rule.waitForIdle()
            val knob = timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            assertEquals("the knob at $positionNs ns", 1f, knob, 1e-4f)
            // The playhead's time, and under it the recording's length.
            assertEquals("at $positionNs ns", listOf("0:02:00", "0:02:00"), shownTimes())
            timeline.assert(hasStateDescription("2 minutes into 2 minutes"))
        }
    }

    /** Every time the bar shows, as drawn, in the order drawn. */
    private fun shownTimes(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .flatMap { it.config[SemanticsProperties.Text] }
        .map { it.text.trim() }
        .filter { TIME.matches(it) }

    /** Where the middle of the timeline's line is, in the root, as the bar is laid out. */
    private fun lineMiddle(): Offset {
        val bar = rule.onNodeWithTag(BAR).fetchSemanticsNode()
        return Offset(bar.positionInRoot.x + bar.size.width / 2f, bar.positionInRoot.y + with(rule.density) { 12.dp.toPx() })
    }

    /**
     * Presses the middle of the timeline's line, moves [upDp] straight up, then [SIDEWAYS] to the
     * right in small steps, and gives how far the knob moved over those steps, the finger still
     * down. The first step is past the touch slop, so the slider's drag has started before the
     * travel is measured.
     */
    private fun pressAndSlide(upDp: Float): Long {
        scrubs.clear()
        val start = lineMiddle()
        rule.onRoot().performTouchInput {
            down(start)
            if (upDp > 0f) moveTo(start - Offset(0f, upDp.dp.toPx()))
            moveBy(Offset(16.dp.toPx(), 0f))
        }
        rule.waitForIdle()
        val before = scrubs.last()
        rule.onRoot().performTouchInput { repeat(STEPS) { moveBy(Offset(SIDEWAYS.toPx() / STEPS, 0f)) } }
        rule.waitForIdle()
        return scrubs.last() - before
    }

    private fun lift() {
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
    }

    /** Against the same movement on the line, so that the slider's own geometry cancels out. */
    @Test
    fun highAboveTheTimelineTheKnobMovesAnEighthAsFarAndSaysSo() {
        show()
        val onTheLine = pressAndSlide(upDp = 0f)
        rule.onNodeWithText("Full-speed scrubbing").assertExists()
        rule.onNodeWithText("Slide up for finer scrubbing").assertExists()
        lift()
        rule.onNodeWithText("Full-speed scrubbing").assertDoesNotExist()

        val high = pressAndSlide(upDp = 200f)
        rule.onNodeWithText("Fine scrubbing").assertExists()
        rule.onNodeWithText("Slide up for finer scrubbing").assertDoesNotExist()
        lift()
        rule.onNodeWithText("Fine scrubbing").assertDoesNotExist()

        assertTrue("on the line the knob moved $onTheLine ns, a quarter of the timeline or so", onTheLine > LENGTH_NS / 5)
        val share = high.toDouble() / onTheLine
        assertEquals("high above, the knob moved $high ns against $onTheLine on the line", 0.125, share, 0.01)
    }

    @Test
    fun halfwayUpTheKnobMovesHalfAsFar() {
        show()
        val onTheLine = pressAndSlide(upDp = 0f)
        lift()
        val halfway = pressAndSlide(upDp = 75f)
        rule.onNodeWithText("Half-speed scrubbing").assertExists()
        lift()
        assertEquals("halfway up, the knob moved $halfway ns against $onTheLine on the line", 0.5, halfway.toDouble() / onTheLine, 0.02)
    }

    /** Coming back down to the line puts the knob under the finger again, so a drag on can reach the end. */
    @Test
    fun comingBackDownPutsTheKnobUnderTheFinger() {
        show()
        pressAndSlide(upDp = 200f)
        val bar = rule.onNodeWithTag(BAR).fetchSemanticsNode()
        val fingerX = lineMiddle().x + with(rule.density) { (16.dp + SIDEWAYS).toPx() }
        rule.onRoot().performTouchInput { moveTo(Offset(fingerX, lineMiddle().y)) }
        rule.waitForIdle()
        // The line runs between the knob's centre at either end: 12 dp in from each side, then half
        // the knob, 14 dp across while dragged. A Material slider follows the finger from where the
        // touch slop ran out, so on the line its knob stays the slop behind the finger.
        val lineStart = bar.positionInRoot.x + with(rule.density) { 19.dp.toPx() }
        val lineWidth = bar.size.width - 2 * with(rule.density) { 19.dp.toPx() }
        val slop = ViewConfiguration.get(InstrumentationRegistry.getInstrumentation().targetContext).scaledTouchSlop
        val underFinger = ((fingerX - slop - lineStart) / lineWidth * LENGTH_NS).toLong()
        assertEquals("knob against the finger's place", underFinger.toDouble(), scrubs.last().toDouble(), LENGTH_NS * 0.01)
        rule.onNodeWithText("Full-speed scrubbing").assertExists()

        rule.onRoot().performTouchInput { moveTo(Offset(bar.positionInRoot.x + bar.size.width - 1f, lineMiddle().y)) }
        rule.waitForIdle()
        // The knob's place is a float, so the end is read to the millisecond.
        assertEquals("knob at the end", LENGTH_NS.toDouble(), scrubs.last().toDouble(), 1e6)
        lift()
    }

    /**
     * A drag let go of high above the timeline, then the knob moved by a screen reader, as a key moves
     * it too: it goes where it is told, not an eighth of the way there from where the finger was.
     */
    @Test
    fun afterAFineDragAScreenReaderPutsTheKnobWhereItSays() {
        show()
        pressAndSlide(upDp = 200f)
        lift()
        rule.onNodeWithContentDescription("Recording timeline").performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue("the knob did not move", it(0.25f))
        }
        rule.waitForIdle()
        assertEquals("knob at a quarter", LENGTH_NS / 4.0, scrubs.last().toDouble(), 1e6)
    }

    private companion object {
        const val BAR = "bar"
        const val LENGTH_NS = 120_000_000_000L
        const val GAP_FROM_NS = 60_000_000_000L
        const val GAP_TO_NS = 90_000_000_000L

        /** A time as the bar writes it, "0:02:00". */
        val TIME = Regex("""\d+:\d\d:\d\d""")
        val WIDTH = 411.dp
        val ROOM_ABOVE = 320.dp

        /** Places along the line, as fractions of it, where something was recorded, and where nothing was (1:00 to 1:30). */
        val LINE = listOf(0.25f, 0.45f, 0.8f, 0.95f)
        val GAP = listOf(0.52f, 0.625f, 0.73f)

        /** How far the finger slides sideways while the knob's travel is measured, and in how many steps. */
        val SIDEWAYS = 100.dp
        const val STEPS = 20
    }
}
