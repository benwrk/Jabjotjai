package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CutoutTest {

    // A camera hole at the left edge of a landscape screen, halfway down.
    private val camera = listOf(Rect(left = 0f, top = 500f, right = 100f, bottom = 580f))

    @Test
    fun somethingUnderTheCameraMovesClearOfItWithTheGapToSpare() {
        val label = Rect(left = 20f, top = 520f, right = 220f, bottom = 540f)
        assertEquals(84f, clearanceRight(label, camera, gap = 4f))
    }

    @Test
    fun somethingBesideTheCameraStaysWhereItIs() {
        // Above the hole, as the top band's label is.
        assertEquals(0f, clearanceRight(Rect(20f, 20f, 220f, 40f), camera, gap = 4f))
        // Already to its right.
        assertEquals(0f, clearanceRight(Rect(110f, 520f, 300f, 540f), camera, gap = 4f))
        // No cut-out at all.
        assertEquals(0f, clearanceRight(Rect(20f, 520f, 220f, 540f), emptyList(), gap = 4f))
    }

    @Test
    fun aBarTheCameraOverlapsKeepsInFromThatSideOnly() {
        // A hole in a corner, as some devices have, here the bottom left of a landscape screen.
        val corner = listOf(Rect(left = 0f, top = 980f, right = 90f, bottom = 1080f))
        val topBar = Rect(left = 0f, top = 0f, right = 2340f, bottom = 110f)
        val playbackBar = Rect(left = 0f, top = 930f, right = 2340f, bottom = 1080f)
        assertEquals(0f to 0f, edgeClearance(topBar, corner, gap = 4f))
        assertEquals(94f to 0f, edgeClearance(playbackBar, corner, gap = 4f))
        // The same hole at the top right, as the device turned round puts it.
        val turned = listOf(Rect(left = 2250f, top = 0f, right = 2340f, bottom = 100f))
        assertEquals(0f to 94f, edgeClearance(topBar, turned, gap = 4f))
        assertEquals(0f to 0f, edgeClearance(playbackBar, turned, gap = 4f))
    }

    @Test
    fun aHoleMidwayDownTheEdgeLeavesBothBarsReachingTheEdges() {
        assertEquals(0f to 0f, edgeClearance(Rect(0f, 0f, 2340f, 110f), camera, gap = 4f))
        assertEquals(0f to 0f, edgeClearance(Rect(0f, 930f, 2340f, 1080f), camera, gap = 4f))
    }

    @Test
    fun somethingAtTheRightEdgeMovesLeftOfACameraThere() {
        val right = listOf(Rect(left = 2240f, top = 500f, right = 2340f, bottom = 580f))
        val scaleLabel = Rect(left = 2300f, top = 510f, right = 2330f, bottom = 530f)
        assertEquals(94f, clearanceLeft(scaleLabel, right, gap = 4f))
        assertEquals(0f, clearanceLeft(Rect(2300f, 10f, 2330f, 30f), right, gap = 4f))
    }

    // A bar at the top of the screen beside the camera (decision 0134), on the test phone held upright:
    // 1080 px across, its camera's bounding rect x 511 to 569 and y 0 to 103 (`DisplayCutout`, 2026-12-10).

    private val testPhoneCamera = Rect(left = 511f, top = 0f, right = 569f, bottom = 103f)
    private val hole = CutoutAtTop(left = 511, right = 569, bottom = 103)

    /** How far down a bar its first row reaches at least: 48 dp at 420 dpi. */
    private val firstRow = 126f

    @Test
    fun theCameraLiesAcrossTheTopOfTheBarAtTheTopOfTheScreenOnly() {
        val topBar = Rect(0f, 0f, 1080f, 300f)
        assertEquals(hole, cutoutAtTop(topBar, listOf(testPhoneCamera), firstRow))
        // The top bar below the steel-blue bar, 126 px down, starts below the camera.
        assertNull(cutoutAtTop(Rect(0f, 126f, 1080f, 426f), listOf(testPhoneCamera), firstRow))
        // A bar kept in from the screen's sides has the camera in its own coordinates.
        assertEquals(CutoutAtTop(left = 471, right = 529, bottom = 103), cutoutAtTop(Rect(40f, 0f, 1040f, 300f), listOf(testPhoneCamera), firstRow))
        // The phone on its side has the camera halfway down its left edge, in the chart.
        assertNull(cutoutAtTop(Rect(0f, 0f, 2340f, 130f), camera, firstRow))
        // Before the bar is placed, nothing is taken to reach into it.
        assertNull(cutoutAtTop(Rect.Zero, listOf(testPhoneCamera), firstRow))
    }

    /**
     * A camera at the top and another at the bottom, as Android's emulated "double" cut-out has: only the top
     * one is the bar at the top's to go beside. The bottom one is kept clear of whole by the monitor's padding
     * (`MonitorScreen`), so the playback bar is never over it; held on its side, both are on the sides, and
     * neither lies across the top.
     */
    @Test
    fun aCameraAtTheBottomTooIsNotTheTopBarsToGoBeside() {
        val bottom = Rect(left = 511f, top = 2237f, right = 569f, bottom = 2340f)
        assertEquals(hole, cutoutAtTop(Rect(0f, 0f, 1080f, 300f), listOf(testPhoneCamera, bottom), firstRow))
        val sideways = listOf(Rect(0f, 511f, 103f, 569f), Rect(2237f, 511f, 2340f, 569f))
        assertNull(cutoutAtTop(Rect(0f, 0f, 2340f, 130f), sideways, firstRow))
    }

    /**
     * A punch hole whose bounding rect is the hole alone, below the screen's top edge, as an emulator's was
     * (`dumpsys window displays`, 2026-12-10), lies across the first row all the same: taken as reaching into
     * the bar only from its top, it was taken as overlapping the bar's sides, which kept in from both until
     * the title had one letter to a line.
     */
    @Test
    fun aHoleBelowTheScreensEdgeLiesAcrossTheFirstRowAllTheSame() {
        val holeAlone = Rect(left = 511f, top = 45f, right = 569f, bottom = 103f)
        assertEquals(hole, cutoutAtTop(Rect(0f, 0f, 1080f, 300f), listOf(holeAlone), firstRow))
        // Below the first row, it is not the first row's to go beside.
        assertNull(cutoutAtTop(Rect(0f, 0f, 1080f, 300f), listOf(Rect(511f, 130f, 569f, 190f)), firstRow))
    }

    @Test
    fun withTheCameraInTheMiddleTheRowGoesEitherSideOfIt() {
        // The top bar's first row: the sensor at the start; the battery, then Stop and the lock 42 px on, at the end.
        val lefts =
            besideCutout(
                1080,
                side = 32,
                hole,
                clear = 11,
                start = listOf(RowPart(297)),
                end = listOf(RowPart(147), RowPart(273, gapBefore = 42)),
                between = 84,
            )
        assertEquals(listOf(32, 586, 775), lefts)
    }

    @Test
    fun partsThatWouldReachTheCameraMoveOnPastIt() {
        // The sensor and the clock: the clock, which would reach the camera, starts past it.
        val lefts = besideCutout(1080, side = 32, hole, clear = 11, start = listOf(RowPart(297), RowPart(200, gapBefore = 42)), end = emptyList(), between = 84)
        assertEquals(listOf(32, 580), lefts)
        // From the end, the battery moves left of the camera.
        val fromEnd =
            besideCutout(1080, side = 32, hole, clear = 11, start = emptyList(), end = listOf(RowPart(147), RowPart(400, gapBefore = 42)), between = 84)
        assertEquals(listOf(500 - 147, 648), fromEnd)
    }

    @Test
    fun theCameraHoldsTheTwoGroupsApartWhereTheyMeetIt() {
        // The start ends at the camera's left and the end starts at its right, 80 px apart, less than the
        // 84 px kept between the two groups elsewhere.
        val lefts = besideCutout(1080, side = 32, hole, clear = 11, start = listOf(RowPart(468)), end = listOf(RowPart(468)), between = 84)
        assertEquals(listOf(32, 580), lefts)
    }

    @Test
    fun aRowThatDoesNotFitBesideTheCameraHasNoPlaceThere() {
        // The end, too wide for the right of the camera, moves left of it and meets the start.
        assertNull(
            besideCutout(
                1080,
                side = 32,
                hole,
                clear = 11,
                start = listOf(RowPart(297)),
                end = listOf(RowPart(147), RowPart(300, gapBefore = 42)),
                between = 84,
            ),
        )
        // One part wider than either side of the camera.
        assertNull(besideCutout(1080, side = 32, hole, clear = 11, start = listOf(RowPart(520)), end = emptyList(), between = 84))
    }

    @Test
    fun withTheCameraInACornerTheRowStartsPastIt() {
        // Android's emulated punch hole, at the top left: x and y 0 to 136.
        val corner = CutoutAtTop(left = 0, right = 136, bottom = 136)
        val lefts = besideCutout(1080, side = 11, corner, clear = 11, start = listOf(RowPart(126), RowPart(400)), end = listOf(RowPart(273)), between = 32)
        assertEquals(listOf(147, 273, 796), lefts)
        // The same at the top right: the end comes in to its left.
        val right = CutoutAtTop(left = 944, right = 1080, bottom = 136)
        assertEquals(listOf(11, 660), besideCutout(1080, side = 11, right, clear = 11, start = listOf(RowPart(126)), end = listOf(RowPart(273)), between = 32))
    }

    // A waterfall screen's curved edges (decision 0134), which no bounding rect gives: on a phone 1080 by
    // 2340 px, curved 60 px in at its left and right held upright, and so at its top and bottom on its side.

    @Test
    fun aWaterfallScreensCurvedSidesAreAStripDownEachSideUprightAndItsTopOnItsSide() {
        val upright = waterfallEdges(1080f, 2340f, left = 60f, top = 0f, right = 60f)
        assertEquals(listOf(Rect(0f, 0f, 60f, 2340f), Rect(1020f, 0f, 1080f, 2340f)), upright.sides)
        assertNull(upright.top)
        val sideways = waterfallEdges(2340f, 1080f, left = 0f, top = 60f, right = 0f)
        assertEquals(emptyList<Rect>(), sideways.sides)
        assertEquals(Rect(0f, 0f, 2340f, 60f), sideways.top)
        // A screen without curved edges has none.
        val flat = waterfallEdges(1080f, 2340f, left = 0f, top = 0f, right = 0f)
        assertEquals(emptyList<Rect>(), flat.sides)
        assertNull(flat.top)
    }

    /** A row's label at its left and a trend's scale at its right move clear of the curved sides, as of a camera there. */
    @Test
    fun theChartsLabelsMoveClearOfTheCurvedSides() {
        val sides = waterfallEdges(1080f, 2340f, left = 60f, top = 0f, right = 60f).sides
        assertEquals(56f, clearanceRight(Rect(8f, 1200f, 300f, 1240f), sides, gap = 4f))
        assertEquals(54f, clearanceLeft(Rect(1030f, 1200f, 1070f, 1240f), sides, gap = 4f))
    }

    /** On its side, the curved top lies across the bar at the top, which has no room beside it and goes below it. */
    @Test
    fun theBarAtTheTopGoesBelowACurvedTop() {
        val top = waterfallEdges(2340f, 1080f, left = 0f, top = 60f, right = 0f).top!!
        val bar = Rect(0f, 0f, 2340f, 160f)
        val across = cutoutAtTop(bar, listOf(top), reach = 126f)
        assertEquals(CutoutAtTop(left = 0, right = 2340, bottom = 60), across)
        assertNull(besideCutout(2340, side = 32, across!!, clear = 11, start = listOf(RowPart(300)), end = listOf(RowPart(300)), between = 84))
    }
}
