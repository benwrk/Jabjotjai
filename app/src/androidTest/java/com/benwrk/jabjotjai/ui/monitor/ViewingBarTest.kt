package com.benwrk.jabjotjai.ui.monitor

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.assertUnbroken
import com.benwrk.jabjotjai.ui.recordings.RecordingText
import com.benwrk.jabjotjai.ui.theme.JabjotjaiTheme
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * The two steel-blue bars across the top of the monitor that say the past is shown (decision `0133`):
 * the viewer's, whose Back takes a finger and whose PLAYBACK and day and time are shown whole, the day
 * never broken, and the running recording's replay banner; both on a phone held either way, at the
 * default text size and the largest, and both beside a camera in the middle of the screen's top edge, as
 * the test phone's is (decision `0134`).
 */
@RunWith(AndroidJUnit4::class)
class ViewingBarTest {

    @get:Rule
    val rule = createComposeRule()

    private var width by mutableStateOf(411.dp)
    private var fontScale by mutableStateOf(1f)

    /**
     * On the test phone at 2.0 on 2026-12-01 its title was cut to "Back Viewing Dec 1,". Its words could take
     * more lines then, and broke inside the date on the test phone ("Viewing Sat," above "28/11/2026 22:11");
     * since decision 0133 the day and the time are each whole on a line, and only the notes of what could not
     * be read may wrap.
     */
    @Test
    fun backTakesAFingerAndTheTitleIsWholeOnAPhoneAtEveryTextSize() {
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    // A day and time as long as any: Monday the 28th of December, at 23:59.
                    ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 2, onBack = {})
                }
            }
        }
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                rule.assertEveryControlTakesAFinger(BAR, case, count = 1)
                rule.assertTextIsWhole(BAR, case, mayWrap = { "could not be read" in it })
            }
        }
    }

    /**
     * The running recording's banner while it shows the past: it takes a finger, and its two words are
     * whole, each on one line. It says only REPLAY and, on its button, LIVE (decisions `0076` and `0133`):
     * it used to give the moment shown and how far behind live it was too, which the top bar's clock and
     * the playback bar already give.
     */
    @Test
    fun theReplayBannerSaysOnlyReplayAndLive() {
        rule.setContent {
            val context = LocalContext.current
            val density = remember(fontScale) { densityAt(context, fontScale) }
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) {
                    ReplayBanner(onLive = {})
                }
            }
        }
        for (scale in listOf(0.8f, 1f, 2f)) {
            for (across in PHONE_WIDTHS) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                rule.assertEveryControlTakesAFinger(BAR, case, count = 1)
                rule.assertTextIsWhole(BAR, case)
            }
        }
        val shown = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
        assertEquals(listOf("REPLAY", "LIVE"), shown)
    }

    /** The viewer's Back is Android's back arrow, an icon button a screen reader hears as "Back", which goes back. */
    @Test
    fun backIsAnIconButtonNamedBack() {
        var wentBack = 0
        rule.setContent { Box(Modifier.requiredWidth(411.dp)) { ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 0, onBack = { wentBack++ }) } }
        val back = rule.onNodeWithContentDescription("Back").fetchSemanticsNode()
        assertEquals(Role.Button, back.config.getOrNull(SemanticsProperties.Role))
        assertTrue("Back takes no click", back.config.contains(SemanticsActions.OnClick))
        // Drawn as an icon: no word of its own.
        assertEquals(null, back.config.getOrNull(SemanticsProperties.Text))
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, wentBack)
    }

    /**
     * The viewer's Back is in the colour Material's top app bar gives its navigation icon, as Back is on every
     * other screen. It was drawn in the grey of a row's actions, 154 against 237, through the button that
     * draws those.
     */
    @Test
    fun backIsInTheColourOfATopAppBarsNavigationIcon() {
        var expected = Color.Unspecified
        rule.setContent {
            JabjotjaiTheme {
                expected = TopAppBarDefaults.topAppBarColors().navigationIconContentColor
                Box(Modifier.requiredWidth(411.dp)) { ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 0, onBack = {}) }
            }
        }
        val pixels = rule.onNodeWithContentDescription("Back").captureToImage().toPixelMap()

        // The arrow's own colour: of the pixels drawn in the button, the one least like the bar's blue, where
        // the arrow is solid rather than blended with the blue at its edges.
        fun Color.from(other: Color) = abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue)
        val arrow = (0 until pixels.width).flatMap { x -> (0 until pixels.height).map { y -> pixels[x, y] } }.maxBy { it.from(MonitorColors.Viewing) }
        assertTrue("the arrow is $arrow, not the navigation icon's $expected", arrow.from(expected) < COLOUR_TOLERANCE)
    }

    /**
     * From Back to the words after it, PLAYBACK and its icon, is as far as Material's top app bar puts its
     * title after its navigation icon, and Back as far in from the bar's start as that bar's: the words
     * stood 12 dp after Back's target, against the 4 dp of a top app bar.
     */
    @Test
    fun theWordsStartAsFarAfterBackAsATopAppBarsTitleDoes() {
        rule.setContent {
            JabjotjaiTheme {
                Column(Modifier.requiredWidth(411.dp)) {
                    ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 0, onBack = {})
                    TopAppBar(
                        title = { Text("PLAYBACK", Modifier.testTag(TITLE)) },
                        navigationIcon = { IconButton(onClick = {}, Modifier.testTag(NAVIGATION)) { Icon(painterResource(R.drawable.ic_arrow_back), null) } },
                        windowInsets = WindowInsets(0),
                    )
                }
            }
        }
        // By the middle of each button and the start of each word: Back's node is its whole 48 dp target, where
        // an icon button's own node is its 40 dp circle, centred in the 48 dp Material keeps clear around it.
        val back = rule.onNodeWithContentDescription("Back").getUnclippedBoundsInRoot()
        val words = rule.onNodeWithContentDescription("Playback, ", substring = true).getUnclippedBoundsInRoot()
        val navigation = rule.onNodeWithTag(NAVIGATION).getUnclippedBoundsInRoot()
        val title = rule.onNodeWithTag(TITLE).getUnclippedBoundsInRoot()
        assertEquals(
            "Back's middle, against the navigation icon's",
            ((navigation.left + navigation.right) / 2).value,
            ((back.left + back.right) / 2).value,
            0.5f,
        )
        assertEquals("the words' start, against the title's", title.left.value, words.left.value, 0.5f)
    }

    /**
     * The banner is one button to a screen reader, "Replay", that goes to live (decision `0076`), its own
     * button no second stop; and a finger goes live on that button and anywhere else on the banner.
     */
    @Test
    fun theBannerIsOneButtonThatGoesLiveWhereverItIsTapped() {
        var wentLive = 0
        rule.setContent { Box(Modifier.requiredWidth(411.dp)) { ReplayBanner(onLive = { wentLive++ }) } }
        val buttons = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertEquals(1, buttons.size)
        val banner = buttons.single()
        assertEquals(listOf("Replay"), banner.config.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals(Role.Button, banner.config.getOrNull(SemanticsProperties.Role))
        assertEquals("Go to live", banner.config[SemanticsActions.OnClick].label)
        // The button drawn on it, by its word.
        rule.onNodeWithText("LIVE", useUnmergedTree = true).performTouchInput { click() }
        assertEquals(1, wentLive)
        // Left of REPLAY, on the banner itself.
        rule.onNodeWithContentDescription("Replay").performTouchInput { click(Offset(4f, centerY)) }
        assertEquals(2, wentLive)
    }

    /**
     * With the camera in the middle of the screen's top edge, as on the test phone held upright, each bar
     * lays its parts either side of it where they fit, in the strip the hidden status bar leaves, and
     * otherwise below it; either way no word and no button is under it, and nothing is squeezed onto more
     * lines than below the camera. Only the banner's own surface, which a tap anywhere on goes live, reaches
     * behind it. The camera's bounding rect as the test phone gives it, from the screen's top edge, and as an
     * emulator gave a punch hole's, around the hole alone: taken for one on the bar's sides, that kept the
     * viewer's title to one letter a line. In British English (see [BRITISH]).
     */
    @Test
    fun theBarsGoBesideACameraInTheMiddleWithNothingUnderIt() {
        var banner by mutableStateOf(true)
        var cameraTop by mutableStateOf(0.dp)
        var windowOffset = Offset.Zero
        rule.setContent {
            val density = remember(fontScale) { densityAt(BRITISH, fontScale) }
            CompositionLocalProvider(LocalContext provides BRITISH, LocalDensity provides density) {
                // The camera in the window's coordinates, where the bars look for it, from where this sits in the window.
                var offset by remember { mutableStateOf<Offset?>(null) }
                val camera = with(density) { Rect(CAMERA_LEFT.toPx(), cameraTop.toPx(), CAMERA_RIGHT.toPx(), CAMERA_BOTTOM.toPx()) }
                Column(Modifier.requiredWidth(TEST_PHONE_WIDTH).testTag(BAR).onGloballyPositioned { offset = it.boundsInWindow().topLeft }) {
                    offset?.let { at ->
                        windowOffset = at
                        CompositionLocalProvider(LocalCutout provides listOf(camera.translate(at))) {
                            BesideCutout(Modifier.testTag(TOP)) { cutout ->
                                if (banner) {
                                    ReplayBanner(onLive = {}, cutout = cutout)
                                } else {
                                    ViewingBar(LONGEST_DAY_MS, unreadable = 0, onBack = {}, cutout = cutout)
                                }
                            }
                        }
                    }
                }
            }
        }
        for (shown in listOf(true, false)) {
            for ((scale, top) in listOf(1f, 2f).flatMap { scale -> listOf(0.dp, HOLE_TOP).map { scale to it } }) {
                banner = shown
                fontScale = scale
                cameraTop = top
                rule.waitForIdle()
                val case = "${if (shown) "the banner" else "the viewer's bar"} at a text size of $scale, the camera's rect from $top"
                val camera = with(rule.density) { Rect(CAMERA_LEFT.toPx(), top.toPx(), CAMERA_RIGHT.toPx(), CAMERA_BOTTOM.toPx()) }
                val bar = rule.onNodeWithTag(TOP).fetchSemanticsNode().boundsInWindow(windowOffset)
                assertTrue("$case: the bar at $bar does not start at the top", bar.top <= windowOffset.y + 1)
                // At most the camera's height and two rows of the bar's, as below it with its title on two lines.
                val tallest = with(rule.density) { CAMERA_BOTTOM.toPx() + 2 * TARGET_SIZE.toPx() * scale }
                assertTrue("$case: the bar is ${bar.height} px tall", bar.height <= tallest)
                val words = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
                val controls = rule.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
                    .filterNot { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Replay") }
                assertTrue("$case: nothing to check", words.isNotEmpty() && (shown || controls.isNotEmpty()))
                for (node in words + controls) {
                    val at = node.boundsInWindow(windowOffset).translate(-windowOffset)
                    assertFalse("$case: ${node.config} at $at is under the camera at $camera", at.overlaps(camera))
                }
                // The banner's words fit beside the camera at either size; the viewer's only at the default, and at
                // the largest the bar starts below the camera.
                val firstWord = words.minOf { it.boundsInWindow(windowOffset).top } - windowOffset.y
                val beside = shown || scale == 1f
                assertEquals("$case: its words start at $firstWord px, the camera's bottom at ${camera.bottom}", beside, firstWord < camera.bottom)
                // Beside it, the viewer's PLAYBACK is left of the camera and its day and time right of it (decision 0133).
                if (!shown && beside) {
                    fun named(test: (String) -> Boolean) = words.single { node -> node.config[SemanticsProperties.Text].any { test(it.text) } }
                        .boundsInWindow(windowOffset).translate(-windowOffset)
                    val playback = named { it == "PLAYBACK" }
                    val day = named { it == DAY }
                    assertTrue("$case: PLAYBACK at $playback is not left of the camera at $camera", playback.right <= camera.left)
                    assertTrue("$case: the day at $day is not right of the camera at $camera", day.left >= camera.right)
                }
            }
        }
    }

    /**
     * The day and the time are on one line after PLAYBACK where they fit; and where they do not, they
     * break between them, the time under the day from the same left edge, never right-aligned and never
     * inside the day; and where even the day does not fit after PLAYBACK, the two go under it, from the
     * left edge of its icon.
     * Each width from the smallest window Android allows, 220 dp, to a tablet's, at the default text size. The
     * sweep began at 280 dp until PLAYBACK came 8 dp nearer Back, as a top app bar's title is to its
     * navigation icon, which left the day room beside PLAYBACK there, so only narrower windows put it under.
     * In British English (see [BRITISH]).
     */
    @Test
    fun theDayAndTimeBreakBetweenThemAndNowhereElse() {
        rule.setContent {
            CompositionLocalProvider(LocalContext provides BRITISH) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) { ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 0, onBack = {}) }
            }
        }
        val seen = mutableSetOf<String>()
        for (across in (220..900 step 8).map { it.dp } + listOf(1230.dp)) {
            width = across
            rule.waitForIdle()
            val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            fun named(test: (String) -> Boolean) = texts.single { node -> node.config[SemanticsProperties.Text].any { test(it.text) } }.boundsInRoot
            val playback = named { it == "PLAYBACK" }
            val day = named { it == DAY }
            val time = named { it == TIME }
            val case = "$across: PLAYBACK at $playback, the day at $day, the time at $time"
            val oneLine = time.left > day.right && abs(time.center.y - day.center.y) < 1f
            val broken = abs(time.left - day.left) < 1f && time.top >= day.bottom - 1f
            assertTrue("$case: neither on one line nor broken between them", oneLine || broken)
            val besidePlayback = day.left > playback.right && day.top < playback.bottom
            // The page icon, 20 dp, and 8 dp after it, stand before the word.
            val iconLeft = playback.left - with(rule.density) { (20 + 8).dp.toPx() }
            val underPlayback = abs(day.left - iconLeft) < 1f && day.top >= playback.bottom - 1f
            assertTrue("$case: the day does not follow PLAYBACK", besidePlayback || underPlayback)
            seen += listOf(if (oneLine) "one line" else "broken", if (besidePlayback) "beside" else "under")
        }
        rule.assertTextIsWhole(BAR, "the widest")
        // Each way has been seen, so a layout that never breaks, or always does, fails.
        assertEquals(setOf("one line", "broken", "beside", "under"), seen)
    }

    /**
     * Where no line of the bar is wide enough for the day whole, it is drawn smaller, just enough to fit, and
     * never broken (decision `0132`): in a window 229 dp wide at a text size of 2.0 it broke inside its year,
     * "Mon, 28/12/2" over "026". The day and the time are each whole on one line, as every text on the bar
     * is, from a window 229 dp wide, the narrowest the page check used, to a narrow phone's 360, at the
     * default text size, a larger one and the largest. In British English (see [BRITISH]), whose day is longer
     * than US English's.
     */
    @Test
    fun whereNoLineIsWideEnoughForTheDayItIsDrawnSmallerRatherThanBroken() {
        rule.setContent {
            val density = remember(fontScale) { densityAt(BRITISH, fontScale) }
            CompositionLocalProvider(LocalContext provides BRITISH, LocalDensity provides density) {
                Box(Modifier.requiredWidth(width).testTag(BAR)) { ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 0, onBack = {}) }
            }
        }
        var drawnSmaller = false
        for (scale in listOf(1f, 1.3f, 2f)) {
            for (across in listOf(229.dp, 300.dp, 360.dp)) {
                width = across
                fontScale = scale
                val case = "$across at a text size of $scale"
                // Each space in the day a no-break one, which the check reads as a space.
                rule.assertUnbroken(case, DAY.replace('\u00A0', ' '), TIME.replace('\u00A0', ' '))
                rule.assertTextIsWhole(BAR, case)
                val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
                fun named(text: String) = texts.single { node -> node.config[SemanticsProperties.Text].any { it.text == text } }.boundsInRoot
                // Drawn smaller, its line is lower than the time's, which keeps its size.
                if (named(DAY).height < named(TIME).height - 1) drawnSmaller = true
            }
        }
        // The day has been drawn smaller somewhere, so a sweep that never reached a window too narrow for it fails.
        assertTrue("the day was never drawn smaller", drawnSmaller)
    }

    /** A screen reader hears "Playback" and the day and time in words, once, not the capitals or the digits one by one. */
    @Test
    fun aScreenReaderHearsPlaybackAndTheDayInWords() {
        rule.setContent { Box(Modifier.requiredWidth(411.dp)) { ViewingBar(startWallMs = LONGEST_DAY_MS, unreadable = 0, onBack = {}) } }
        val heard = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).fetchSemanticsNodes()
            .flatMap { it.config[SemanticsProperties.ContentDescription] }
        val playback = heard.single { it.startsWith("Playback, ") }
        assertTrue(playback, "Monday" in playback && "December" in playback && "28" in playback && "2026" in playback)
        // What is drawn is not heard as well.
        val shown = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .flatMap { it.config[SemanticsProperties.Text].map { text -> text.text } }
        assertEquals(emptyList<String>(), shown)
    }

    /** Where [this] node is in the window, from where the test's content sits in it. */
    private fun SemanticsNode.boundsInWindow(windowOffset: Offset): Rect = boundsInRoot.translate(windowOffset)

    private companion object {
        const val BAR = "bar"
        const val TOP = "top"
        const val TITLE = "title"
        const val NAVIGATION = "navigation"

        /** How far apart two colours may be, the differences of their red, green and blue summed, for one antialiased glyph. */
        const val COLOUR_TOLERANCE = 0.04f

        /** 2026-12-28, a Monday, at 23:59 in the device's time zone. */
        val LONGEST_DAY_MS = Calendar.getInstance().apply { set(2026, 11, 28, 23, 59, 0) }.timeInMillis

        /**
         * British English, which the tests of where the day goes lay the bar out in whatever the device's
         * language: where the day fits depends on how long the language writes it. US English, the language
         * of CI's emulator, writes "Mon, 12/28/26" where British English writes "Mon, 28/12/2026", so there a
         * search for "2026" found no day, and at a text size of 2.0 the day fitted beside the camera.
         */
        val BRITISH: Context = InstrumentationRegistry.getInstrumentation().targetContext.let { context ->
            context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.UK) })
        }

        /** The day and the time the viewer's bar writes for [LONGEST_DAY_MS] in [BRITISH] English, to find them by. */
        val DAY: String = RecordingText.weekdayDate(BRITISH, LONGEST_DAY_MS).withoutDirectionMarks()
        val TIME: String = RecordingText.time(BRITISH, LONGEST_DAY_MS).withoutDirectionMarks()

        /** The test phone upright, 1080 px across at 420 dpi, and its camera's bounding rect, x 511 to 569 and y 0 to 103 px. */
        val TEST_PHONE_WIDTH = (1080 / 2.625).dp
        val CAMERA_LEFT = (511 / 2.625).dp
        val CAMERA_RIGHT = (569 / 2.625).dp
        val CAMERA_BOTTOM = (103 / 2.625).dp

        /** Where an emulated punch hole's own bounding rect started, y 45 px. */
        val HOLE_TOP = (45 / 2.625).dp
    }
}
