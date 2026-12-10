package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where the steel-blue bars across the top of the monitor put their parts (see [planStateBar], decisions
 * `0133` and `0134`), with no camera and beside every shape of camera a phone, a foldable or a tablet may
 * have, at the widths their windows have. In px at 420 dpi, 2.625 px to the dp, as on the test phone.
 *
 * The viewer's bar: Back, 48 dp; the page icon and PLAYBACK, [LEAD] px; and the day and time, [DAY] and
 * [TIME] px with a [SPACE] between them on one line. The widths are what screenshots of the test phone
 * held upright at the default text size gave: Back, the icon and PLAYBACK left 30 dp to spare left of its
 * camera, and the day and time on one line were 3 dp too wide for the right of it.
 */
class StateBarPlanTest {

    /** The viewer's bar [width] px wide, with the camera at [cutout]. */
    private fun viewer(width: Int, cutout: CutoutAtTop?, lead: Int = LEAD, day: Int = DAY) =
        planStateBar(width, SIDE, GAP, BACK, IntSize(BACK, BACK), end = null, listOf(lead(lead), dayAndTime(day)), cutout, CLEAR, startGap = AFTER_BACK)

    private fun lead(width: Int) = BarItem(width, width) { LINE }

    /** One line where it has room for the day, a space and the time, and otherwise two. */
    private fun dayAndTime(day: Int) = BarItem(day, day + SPACE + TIME) { width -> if (width >= day + SPACE + TIME) LINE else 2 * LINE }

    private val StateBarPlan.lead get() = middle[0]
    private val StateBarPlan.day get() = middle[1]
    private val ItemPlace.right get() = left + width
    private val ItemPlace.oneLine get() = width >= DAY + SPACE + TIME

    @Test
    fun withNoCameraEverythingIsOneLineAfterBack() {
        val plan = viewer(PHONE, cutout = null)
        assertEquals(SIDE, plan.startLeft)
        assertEquals(SIDE + BACK + AFTER_BACK, plan.lead.left)
        assertEquals(plan.lead.right + GAP, plan.day.left)
        assertTrue(plan.day.oneLine)
        assertEquals(0, plan.top)
        assertEquals(BACK, plan.height)
    }

    /**
     * The test phone's camera, in the middle of its top edge: PLAYBACK left of it, the day and time right of
     * it, on two lines, the time under the day; and the bar as tall as Back, from the screen's top.
     */
    @Test
    fun withTheCameraInTheMiddlePlaybackIsLeftOfItAndTheDayRightOfIt() {
        val plan = viewer(PHONE, TEST_PHONE_HOLE)
        assertTrue(plan.lead.right <= TEST_PHONE_HOLE.left - CLEAR)
        assertEquals(TEST_PHONE_HOLE.right + CLEAR, plan.day.left)
        assertEquals(PHONE - SIDE, plan.day.right)
        assertTrue("the day and time are on one line", !plan.day.oneLine)
        assertEquals(0, plan.top)
        assertEquals(BACK, plan.height)
    }

    /** The day and time take one line right of the camera where they fit there. */
    @Test
    fun beyondTheCameraTheDayAndTimeKeepToOneLineWhereTheyFit() {
        val plan = viewer(PHONE, TEST_PHONE_HOLE, day = DAY - 8)
        assertEquals(TEST_PHONE_HOLE.right + CLEAR, plan.day.left)
        assertEquals(DAY - 8 + SPACE + TIME, plan.day.width)
    }

    /** Back never goes under a camera in the left corner: it moves past it, and the rest follows it on one line. */
    @Test
    fun aCameraInTheLeftCornerHasBackStartPastIt() {
        val plan = viewer(PHONE, LEFT_CORNER)
        assertEquals(LEFT_CORNER.right + CLEAR, plan.startLeft)
        assertEquals(plan.startLeft + BACK + AFTER_BACK, plan.lead.left)
        assertEquals(plan.lead.right + GAP, plan.day.left)
        // As tall as the camera, the parts beside it.
        assertEquals(0, plan.top)
        assertEquals(LEFT_CORNER.bottom, plan.height)
    }

    /**
     * With a camera in the right corner, everything goes left of it: on the test phone the day and time on one
     * line, since PLAYBACK follows Back as closely as a top app bar's title does, and a longer day broken where
     * it reaches the camera. With the bar's 12 dp after Back, the test phone's day was broken there too.
     */
    @Test
    fun aCameraInTheRightCornerHasEverythingLeftOfIt() {
        val plan = viewer(PHONE, RIGHT_CORNER)
        assertEquals(SIDE, plan.startLeft)
        assertEquals(plan.lead.right + GAP, plan.day.left)
        assertTrue(plan.day.right <= RIGHT_CORNER.left - CLEAR)
        assertTrue(plan.day.oneLine)
        assertEquals(0, plan.top)
        val longer = viewer(PHONE, RIGHT_CORNER, day = DAY + 8)
        assertEquals(RIGHT_CORNER.left - CLEAR, longer.day.right)
        // A tablet's width has room for it all on one line.
        val wide = viewer(TABLET, RIGHT_CORNER.copy(left = TABLET - 136, right = TABLET))
        assertTrue(wide.day.oneLine)
        assertTrue(wide.day.right <= TABLET - 136 - CLEAR)
    }

    /** A notch too wide for PLAYBACK on its left, and for PLAYBACK and the day on its right: the bar goes below it. */
    @Test
    fun aWideNotchHasTheBarBelowIt() {
        val plan = viewer(PHONE, WIDE_NOTCH)
        assertEquals(WIDE_NOTCH.bottom, plan.top)
        assertEquals(SIDE + BACK + AFTER_BACK, plan.lead.left)
        assertTrue(plan.day.top >= WIDE_NOTCH.bottom)
    }

    /**
     * A foldable's narrow cover screen with the camera in the middle: too narrow for PLAYBACK left of it, so
     * PLAYBACK and the day go right of it, the day under PLAYBACK, which is still lower than the bar below
     * the camera.
     */
    @Test
    fun onANarrowCoverScreenEverythingButBackGoesRightOfTheCamera() {
        val hole = CutoutAtTop(COVER / 2 - 29, COVER / 2 + 29, 100)
        val plan = viewer(COVER, hole)
        assertEquals(0, plan.top)
        assertEquals(hole.right + CLEAR, plan.lead.left)
        assertEquals(hole.right + CLEAR, plan.day.left)
        assertTrue(plan.day.top >= plan.lead.top + LINE)
        assertTrue(plan.middle.all { it.right <= COVER - SIDE })
    }

    /** Below the camera, a window too narrow for PLAYBACK and the day side by side has the day on a line of its own, after Back. */
    @Test
    fun inANarrowWindowTheDayGoesUnderPlaybackNotIntoIt() {
        val narrow = SIDE + BACK + AFTER_BACK + LEAD + GAP + DAY - 1 + SIDE
        val plan = viewer(narrow, cutout = null)
        assertEquals(plan.lead.left, plan.day.left)
        assertTrue(plan.day.top >= plan.lead.top + LINE)
        // Where it does fit beside PLAYBACK, broken.
        val beside = viewer(narrow + 1, cutout = null)
        assertEquals(beside.lead.right + GAP, beside.day.left)
        assertTrue(!beside.day.oneLine)
    }

    /** In the smallest window Android allows, 220 by 220 dp, the day is squeezed into what there is rather than past the bar's end. */
    @Test
    fun inTheSmallestWindowTheDayIsKeptWithinTheBar() {
        val smallest = (220 * 2.625f).toInt()
        val plan = viewer(smallest, cutout = null)
        assertTrue(plan.middle.all { it.right <= smallest - SIDE })
        assertEquals(smallest - SIDE - plan.day.left, plan.day.width)
    }

    /** The banner: REPLAY at its start and its button at its end, either side of the camera in the middle, past one in a corner. */
    @Test
    fun theBannerGoesEitherSideOfTheCameraOrPastIt() {
        fun banner(
            width: Int,
            cutout: CutoutAtTop?,
        ) = planStateBar(width, SIDE, GAP, BACK, IntSize(REPLAY, LINE), IntSize(BUTTON, BACK), emptyList(), cutout, CLEAR)
        val middle = banner(PHONE, TEST_PHONE_HOLE)
        assertEquals(SIDE, middle.startLeft)
        assertEquals(PHONE - SIDE - BUTTON, middle.endLeft)
        assertEquals(0, middle.top)
        val left = banner(PHONE, LEFT_CORNER)
        assertEquals(LEFT_CORNER.right + CLEAR, left.startLeft)
        val right = banner(PHONE, RIGHT_CORNER)
        assertEquals(RIGHT_CORNER.left - CLEAR - BUTTON, right.endLeft)
        // Beside the notch the viewer's bar goes below, REPLAY fits left of it and the button right of it.
        val notch = banner(PHONE, WIDE_NOTCH)
        assertEquals(0, notch.top)
        assertTrue(notch.endLeft >= WIDE_NOTCH.right + CLEAR)
    }

    @Test
    fun aFlowTakesANewLineOnlyForWhatDoesNotFitOnThisOne() {
        val flow = flowItems(listOf(lead(100), lead(100), lead(100)), from = 0, to = 250, gap = 10)!!
        assertEquals(listOf(0, 110, 0), flow.places.map { it.left })
        assertEquals(listOf(0, 0, LINE), flow.places.map { it.top })
        assertEquals(2 * LINE, flow.height)
        // An item wider than a whole line has no place, but where it may be squeezed.
        assertEquals(null, flowItems(listOf(lead(300)), from = 0, to = 250, gap = 10))
        assertEquals(250, flowItems(listOf(lead(300)), from = 0, to = 250, gap = 10, squeezed = true)!!.places.single().width)
    }

    private companion object {
        const val SIDE = 11
        const val GAP = 32

        /** From Back to PLAYBACK's icon, 4 dp, as Material's top app bar puts its title after its navigation icon. */
        const val AFTER_BACK = 11
        const val CLEAR = 11
        const val BACK = 126
        const val LINE = 53

        /** The page icon, its gap and PLAYBACK. */
        const val LEAD = 252
        const val DAY = 355
        const val SPACE = 22
        const val TIME = 120
        const val REPLAY = 270
        const val BUTTON = 290

        /** The test phone upright, 1080 px across, and its camera's bounding rect, x 511 to 569 and y 0 to 103 px. */
        const val PHONE = 1080
        val TEST_PHONE_HOLE = CutoutAtTop(511, 569, 103)

        /** A punch hole in either corner, as Android's emulated one, x and y 0 to 136 px. */
        val LEFT_CORNER = CutoutAtTop(0, 136, 136)
        val RIGHT_CORNER = CutoutAtTop(PHONE - 136, PHONE, 136)

        /** A notch across the middle of the top edge, 137 dp wide. */
        val WIDE_NOTCH = CutoutAtTop(360, 720, 120)

        /** A foldable's cover screen 330 dp across, and a tablet 1230 dp across. */
        const val COVER = 866
        const val TABLET = 3229
    }
}
