package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.recordings.DeletedRecording
import com.benwrk.jabjotjai.recordings.RecordingList
import com.benwrk.jabjotjai.ui.recordings.BinSelection.AllChosen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Selecting recordings in the bin to act on together (`docs/rules/ui.md`, "Selecting several"). */
class BinSelectionTest {

    private fun entry(id: String) = DeletedRecording(File("bin", id), deletedWallMs = 0, contents = RecordingList(emptyList(), emptyList()))

    private val a = entry("a")
    private val b = entry("b")
    private val c = entry("c")
    private val inBin = listOf(a, b, c)

    @Test
    fun selectStartsSelectingWithNothingChosen() {
        val started = BinSelection().started()
        assertTrue(started.selecting)
        assertEquals(emptyList<DeletedRecording>(), started.chosen(inBin))
        assertEquals(AllChosen.NONE, started.allChosen(inBin))
    }

    @Test
    fun holdingARecordingStartsSelectingWithItChosen() {
        val held = BinSelection().toggled(b)
        assertTrue(held.selecting)
        assertTrue(b in held)
        assertFalse(a in held)
    }

    @Test
    fun choosingTheLastOneOffKeepsSelecting() {
        assertTrue(BinSelection().toggled(b).toggled(b).selecting)
    }

    @Test
    fun theSelectAllCheckboxIsADashWhenSomeAreChosenAndTicksThemAll() {
        val some = BinSelection().toggled(b)
        assertEquals(AllChosen.SOME, some.allChosen(inBin))
        val all = some.allToggled(inBin)
        assertEquals(AllChosen.ALL, all.allChosen(inBin))
        assertEquals(inBin, all.chosen(inBin))
    }

    @Test
    fun theSelectAllCheckboxWhenAllAreChosenChoosesNoneAndKeepsSelecting() {
        val none = BinSelection().started().allToggled(inBin).allToggled(inBin)
        assertEquals(AllChosen.NONE, none.allChosen(inBin))
        assertTrue(none.selecting)
    }

    @Test
    fun anEmptyBinHasNothingChosen() {
        assertEquals(AllChosen.NONE, BinSelection().started().allChosen(emptyList()))
    }

    @Test
    fun theChosenAreInTheBinsOrderWhateverOrderTheyWereChosenIn() {
        assertEquals(listOf(a, c), BinSelection().toggled(c).toggled(a).chosen(inBin))
    }

    @Test
    fun aChosenRecordingNoLongerInTheBinIsNeitherChosenNorCounted() {
        // b restored, deleted or purged since it was chosen.
        val selection = BinSelection().toggled(a).toggled(b)
        val now = listOf(a, c)
        assertEquals(listOf(a), selection.chosen(now))
        assertEquals(setOf("a"), selection.within(now).ids)
        assertTrue(selection.within(now).selecting)
    }
}
