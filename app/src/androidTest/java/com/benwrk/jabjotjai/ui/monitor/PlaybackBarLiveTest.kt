package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.Playback
import com.benwrk.jabjotjai.monitor.seek
import com.benwrk.jabjotjai.ui.assertUnbroken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The running recording's playback bar has no LIVE button (decision `0133`): going live from the past is
 * the REPLAY banner's, or a drag of the timeline to its end. At live its time shows the live mark and LIVE
 * and takes no tap; in the past it shows the time and switches between behind live and from the start.
 * Where its controls take two rows, the time stands at the end of the upper row, under the timeline's end.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackBarLiveTest {

    @get:Rule
    val rule = createComposeRule()

    private var width by mutableStateOf(411.dp)
    private var playback by mutableStateOf<Playback>(Playback.Live)
    private var settings by mutableStateOf(DisplaySettings())

    /** The bar's clock, now as the monitor last read it, once a second; the timeline's end for the running recording. */
    private var clock by mutableStateOf(2 * MINUTE_NS)
    private val seeks = mutableListOf<Long>()

    private fun show() {
        rule.setContent {
            // Room above for the part of the timeline's target that is over the chart.
            Box(Modifier.padding(top = 48.dp).requiredWidth(width).testTag(BAR)) {
                PlaybackBar(
                    playback = playback,
                    startNs = 0L,
                    nowNs = clock,
                    endNs = clock,
                    settings = settings,
                    onSettings = { change -> settings = change(settings) },
                    onTogglePause = {},
                    onScrub = {},
                    onSeek = { seeks += it },
                    onSpeed = {},
                    onJump = {},
                    onOpenSettings = {},
                )
            }
        }
    }

    private fun texts(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text.trim() }

    @Test
    fun thereIsNoLiveButtonAtLiveOrInThePast() {
        show()
        for (shown in listOf(Playback.Live, Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true))) {
            playback = shown
            rule.waitForIdle()
            val controls = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
            for (control in controls) {
                val says =
                    control.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                        control.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                assertFalse("$shown: a control says $says", says.any { it.equals("LIVE", ignoreCase = true) })
                assertFalse("$shown: ${control.config} goes live", control.config[SemanticsActions.OnClick].label == "Go to live")
            }
        }
    }

    @Test
    fun atLiveTheTimeIsLiveAndInThePastItIsATime() {
        show()
        rule.waitForIdle()
        assertTrue("${texts()}", "LIVE" in texts())
        assertFalse("${texts()}", texts().any { it.startsWith("−") })
        // How long the recording has run, under it as before.
        assertTrue("${texts()}", "0:02:00" in texts())
        val atLive = timeBounds("Live, in a recording of 2 minutes")

        playback = Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true)
        rule.waitForIdle()
        assertTrue("${texts()}", "−0:01:00" in texts())
        assertFalse("${texts()}", "LIVE" in texts())
        // As wide at live as in the past, so nothing beside it moves.
        val inThePast = timeBounds("1 minute behind live, in a recording of 2 minutes")
        assertEquals(atLive.width, inThePast.width, 1f)
        assertEquals(atLive.left, inThePast.left, 1f)
    }

    /** A tap on the time at live does nothing; in the past it switches the time to from the start, as before. */
    @Test
    fun atLiveTheTimeTakesNoTap() {
        show()
        rule.onNodeWithContentDescription("Live, in a recording of 2 minutes").performTouchInput { click() }
        rule.waitForIdle()
        assertFalse("a tap at live switched the time", settings.timeFromStart)

        playback = Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true)
        rule.onNodeWithContentDescription("1 minute behind live, in a recording of 2 minutes").performTouchInput { click() }
        rule.waitForIdle()
        assertTrue("a tap in the past did not switch the time", settings.timeFromStart)
    }

    /**
     * Upright on a phone the controls take two rows, and the time stands at the end of the upper, its digits
     * ending over the cog's icon; on its side they take one, and the time stays beside the transport.
     */
    @Test
    fun onTwoRowsTheTimeIsAtTheUpperRowsEndAndOnOneBesideTheTransport() {
        show()
        for (shown in listOf(Playback.Live, Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true))) {
            playback = shown
            width = 411.dp
            rule.waitForIdle()
            val time = timeBounds(null)
            val cog = bounds(rule.onNodeWithContentDescription("Display settings").fetchSemanticsNode())
            val forward = bounds(rule.onNodeWithContentDescription("Forward 15 seconds").fetchSemanticsNode())
            // Its digits end where the cog's icon does: 14 dp in from the cog's target, 8 dp in from the time's.
            val digitsEnd = cog.right - with(rule.density) { 6.dp.toPx() }
            assertEquals("$shown: the time's right edge at ${time.right}, the cog's at ${cog.right}", digitsEnd, time.right, 1f)
            assertTrue("$shown: the time at $time is not above the cog at $cog", time.bottom <= cog.top + 1)
            assertTrue("$shown: the time at $time is not right of the transport", time.left > forward.right + 1)

            width = 891.dp
            rule.waitForIdle()
            val oneRow = timeBounds(null)
            val forwardOnOne = bounds(rule.onNodeWithContentDescription("Forward 15 seconds").fetchSemanticsNode())
            assertEquals("$shown: on one row the time at $oneRow is not beside the transport", forwardOnOne.right, oneRow.left, 1f)
            assertEquals(forwardOnOne.center.y, oneRow.center.y, 1f)
        }
    }

    /**
     * In a window 229 dp wide, as a phone's screen split in two the long way gives, the transport and the
     * time have no room side by side: squeezed after the transport, the time broke inside, "−0:00:1" over
     * "5" (an emulator, `wm size`). A timecode never breaks (decision `0135`): the time takes a row of its
     * own, its digits still ending over the cog's icon, and the transport goes under it. Each of the time's
     * texts keeps to one line, as it did not where it broke after the spaces that pad it to its width.
     */
    @Test
    fun tooNarrowForTheTransportBesideItTheTimeIsWholeOnARowOfItsOwn() {
        var fontScale by mutableStateOf(1f)
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.padding(top = 48.dp).requiredWidth(229.dp).testTag(BAR)) {
                    PlaybackBar(
                        playback = playback,
                        startNs = 0L,
                        nowNs = clock,
                        endNs = clock,
                        settings = settings,
                        onSettings = { change -> settings = change(settings) },
                        onTogglePause = {},
                        onScrub = {},
                        onSeek = {},
                        onSpeed = {},
                        onJump = {},
                        onOpenSettings = {},
                    )
                }
            }
        }
        for (scale in listOf(1f, 2f)) {
            for (shown in listOf(Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true), Playback.Live)) {
                fontScale = scale
                playback = shown
                rule.waitForIdle()
                val case = "$shown at a text size of $scale"
                rule.assertUnbroken(case, if (shown == Playback.Live) "LIVE" else "−0:01:00", "0:02:00")
                val timeTexts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .map { node ->
                        val layouts = mutableListOf<TextLayoutResult>()
                        val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                        layouts.single()
                    }
                    .filter { ':' in it.layoutInput.text.text || "LIVE" in it.layoutInput.text.text }
                assertEquals("$case: the time and the length", 2, timeTexts.size)
                for (text in timeTexts) {
                    assertEquals("$case: \"${text.layoutInput.text.text}\" on ${text.lineCount} lines", 1, text.lineCount)
                }
                val time = timeBounds(null)
                val cog = bounds(rule.onNodeWithContentDescription("Display settings").fetchSemanticsNode())
                val forward = bounds(rule.onNodeWithContentDescription("Forward 15 seconds").fetchSemanticsNode())
                assertTrue("$case: the time at $time is not above the transport at $forward", time.bottom <= forward.top + 1)
                assertEquals(
                    "$case: the time's right edge at ${time.right}, the cog's at ${cog.right}",
                    cog.right - with(rule.density) {
                        6.dp.toPx()
                    },
                    time.right,
                    1f,
                )
            }
        }
    }

    /** Dragging the knob from the past to the timeline's very end seeks to its end, which is live. */
    @Test
    fun draggingTheKnobToTheEndGoesLive() {
        show()
        playback = Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true)
        rule.waitForIdle()
        val bar = rule.onNodeWithTag(BAR).fetchSemanticsNode()
        // The line is centred 12 dp below the bar's top, the rest of the timeline's target over the chart.
        val lineY = bar.positionInRoot.y + with(rule.density) { 12.dp.toPx() }
        val middle = Offset(bar.positionInRoot.x + bar.size.width / 2f, lineY)
        rule.onRoot().performTouchInput {
            down(middle)
            repeat(20) { moveBy(Offset(bar.size.width / 20f, 0f)) }
            up()
        }
        rule.waitForIdle()
        // What it seeks to, the player takes as live. It used to be the bar's own [endNs], which pinned the
        // clock the bar was drawn with; see aDragToTheEndGoesLiveThoughTheBarsClockIsBehind.
        assertEquals(Playback.Live, playback.seek(seeks.single(), 0L, 2 * MINUTE_NS))
    }

    /**
     * Let go at the timeline's very end, the knob goes live, though the bar's clock moved on during the drag
     * and is more than a second behind the player's, as the monitor's can be: it reads the time once a
     * second. Seeking to the bar's own end, as it did, landed in the past then.
     */
    @Test
    fun aDragToTheEndGoesLiveThoughTheBarsClockIsBehind() {
        show()
        playback = Playback.Past(MINUTE_NS, 2 * MINUTE_NS, 1f, paused = true)
        rule.waitForIdle()
        val bar = rule.onNodeWithTag(BAR).fetchSemanticsNode()
        val lineY = bar.positionInRoot.y + with(rule.density) { 12.dp.toPx() }
        rule.onRoot().performTouchInput {
            down(Offset(bar.positionInRoot.x + bar.size.width / 2f, lineY))
            repeat(10) { moveBy(Offset(bar.size.width / 20f, 0f)) }
        }
        // A tick of the clock while the finger is down.
        clock += SECOND_NS
        rule.waitForIdle()
        rule.onRoot().performTouchInput {
            repeat(10) { moveBy(Offset(bar.size.width / 20f, 0f)) }
            up()
        }
        rule.waitForIdle()
        // The player seeks with its own clock, a little more than a second past the bar's last reading.
        val playerNow = clock + SECOND_NS + 200_000_000L
        val sought = seeks.single()
        assertEquals("sought $sought, the player's now $playerNow", Playback.Live, playback.seek(sought, 0L, playerNow))
    }

    /** The time's bounds, the node a screen reader hears as [described], or whichever it is where null. */
    private fun timeBounds(described: String?): Rect {
        val node = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).fetchSemanticsNodes().single { node ->
            val says = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            if (described != null) says == listOf(described) else says.any { "in a recording of" in it }
        }
        return bounds(node)
    }

    private fun bounds(node: SemanticsNode): Rect = node.boundsInRoot

    private companion object {
        const val BAR = "bar"
        const val MINUTE_NS = 60_000_000_000L
        const val SECOND_NS = 1_000_000_000L
    }
}
