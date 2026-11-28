package com.benwrk.jabjotjai.raw

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RawFileEndTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun file(text: String): File = File(folder.root, "f.jsonl").apply { writeText(text) }

    @Test
    fun aFileShorterThanThePartReadKeepsItsFirstLine() {
        assertEquals(listOf("one", "two"), RawFileEnd.lastLineTexts(file("one\ntwo\n"), tailBytes = 100))
    }

    @Test
    fun aLineBegunBeforeThePartReadIsLeftOut() {
        // The last 6 bytes are "e\ntwo\n": the "e" ends "one", which began before them.
        assertEquals(listOf("two"), RawFileEnd.lastLineTexts(file("one\ntwo\n"), tailBytes = 6))
    }

    @Test
    fun aPartThatStartsJustAfterANewlineKeepsItsFirstLine() {
        // The last 4 bytes are "two\n", and the byte before them is the newline ending "one".
        assertEquals(listOf("two"), RawFileEnd.lastLineTexts(file("one\ntwo\n"), tailBytes = 4))
        assertEquals(listOf("one", "two"), RawFileEnd.lastLineTexts(file("one\ntwo\n"), tailBytes = 8))
    }

    @Test
    fun aTornLastLineIsLeftOut() {
        assertEquals(listOf("one"), RawFileEnd.lastLineTexts(file("one\ntw"), tailBytes = 100))
        assertEquals(emptyList<String>(), RawFileEnd.lastLineTexts(file("on"), tailBytes = 100))
        assertEquals(emptyList<String>(), RawFileEnd.lastLineTexts(file(""), tailBytes = 100))
    }

    @Test
    fun aLineTheWholePartFallsInsideIsNotReturned() {
        // Only "ee" of "threee" is read: neither its start nor its end.
        assertEquals(emptyList<String>(), RawFileEnd.lastLineTexts(file("one\nthreee"), tailBytes = 2))
    }
}
