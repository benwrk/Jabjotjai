package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.recordings.DeletedRecording
import com.benwrk.jabjotjai.recordings.RecordingList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Selecting recordings in the bin to act on together (`docs/spec.md` 0.10 item 2). */
class BinSelectionTest {

    private fun entry(id: String) = DeletedRecording(File("bin", id), deletedWallMs = 0, contents = RecordingList(emptyList(), emptyList()))

    private val a = entry("a")
    private val b = entry("b")
    private val c = entry("c")
    private val inBin = listOf(a, b, c)

    @Test
    fun nothingSelectedIsNotSelecting() {
        assertFalse(BinSelection().selecting)
    }

    @Test
    fun selectingOneStartsSelectingAndSelectingItAgainEndsIt() {
        val one = BinSelection().toggled(b)
        assertTrue(one.selecting)
        assertTrue(b in one)
        assertFalse(a in one)
        assertFalse(one.toggled(b).selecting)
    }

    @Test
    fun selectAllSelectsEveryRecordingInTheBin() {
        assertEquals(setOf("a", "b", "c"), BinSelection().toggled(b).all(inBin).ids)
    }

    @Test
    fun theChosenAreInTheBinsOrderWhateverOrderTheyWereSelectedIn() {
        val selection = BinSelection().toggled(c).toggled(a)
        assertEquals(listOf(a, c), selection.chosen(inBin))
    }

    @Test
    fun aSelectedRecordingNoLongerInTheBinIsNeitherChosenNorCounted() {
        // b restored, deleted or purged since it was selected.
        val selection = BinSelection().toggled(a).toggled(b)
        val now = listOf(a, c)
        assertEquals(listOf(a), selection.chosen(now))
        assertEquals(setOf("a"), selection.within(now).ids)
    }

    @Test
    fun aSelectionWhoseRecordingsAreAllGoneIsNoLongerSelecting() {
        assertFalse(BinSelection().toggled(b).within(listOf(a, c)).selecting)
    }
}
