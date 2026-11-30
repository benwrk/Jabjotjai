package com.benwrk.jabjotjai.ui.recordings

import com.benwrk.jabjotjai.ui.recordings.Selection.AllChosen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Selecting items of a list to act on together, as Main and the bin do, by Material 3's rules
 * (`docs/rules/ui.md`, "Selecting several", decision `0037`).
 */
class SelectionTest {

    private val all = listOf("a", "b", "c")

    @Test
    fun nothingChosenIsNotSelecting() {
        assertFalse(Selection().selecting)
    }

    @Test
    fun holdingAnItemStartsSelectingWithItChosen() {
        val held = Selection().toggled("b")
        assertTrue(held.selecting)
        assertTrue("b" in held)
        assertFalse("a" in held)
    }

    @Test
    fun unchoosingTheLastOneEndsSelecting() {
        assertFalse(Selection().toggled("b").toggled("b").selecting)
    }

    @Test
    fun theSelectAllCheckboxIsADashWhenSomeAreChosenAndTicksThemAll() {
        val some = Selection().toggled("b")
        assertEquals(AllChosen.SOME, some.allChosen(all))
        val everything = some.allToggled(all)
        assertEquals(AllChosen.ALL, everything.allChosen(all))
        assertEquals(all, everything.chosen(all) { it })
    }

    @Test
    fun theSelectAllCheckboxWhenAllAreChosenUnchoosesThemAndEndsSelecting() {
        assertFalse(Selection().toggled("a").allToggled(all).allToggled(all).selecting)
    }

    @Test
    fun theChosenAreInTheListsOrderWhateverOrderTheyWereChosenIn() {
        assertEquals(listOf("a", "c"), Selection().toggled("c").toggled("a").chosen(all) { it })
    }

    @Test
    fun aChosenItemNoLongerInTheListIsNeitherChosenNorCounted() {
        // b restored, moved or deleted since it was chosen.
        val selection = Selection().toggled("a").toggled("b")
        val now = listOf("a", "c")
        assertEquals(listOf("a"), selection.chosen(now) { it })
        assertEquals(setOf("a"), selection.within(now).ids)
    }

    @Test
    fun whenEveryChosenItemIsGoneSelectingEnds() {
        assertFalse(Selection().toggled("b").within(listOf("a", "c")).selecting)
    }
}
