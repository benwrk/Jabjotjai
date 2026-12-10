package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

// What the tests of dates and times ask of the text that shows them: shown whole, and broken over lines only
// between words, a date and a time each being one (decision 0132).

/** Each line of this text as it is laid out, its spaces at its end shown as "␣", for a message. */
internal fun TextLayoutResult.lines(): List<String> {
    val text = layoutInput.text.text
    return (0 until lineCount).map { text.substring(getLineStart(it), getLineEnd(it)).replace(' ', '␣') }
}

/**
 * That every text on screen that [which] picks is shown whole, neither cut short nor cut off, on no more than
 * [mostLines] lines, and that every line but its last ends at a space or a line's own end: a line that ends at
 * any other character broke the word it is in, as "28/11/2" above "026" does. A no-break space is part of the
 * word it is in. Only what is on screen as a screen reader has it: a medium top app bar also composes its
 * collapsed title, hidden while the page is not scrolled, which the unmerged tree holds. [case] names what was
 * shown. At least one text must be picked, so a check of nothing passes for nothing.
 */
internal fun ComposeContentTestRule.assertBrokenOnlyBetweenWords(case: String, mostLines: Int = Int.MAX_VALUE, which: (String) -> Boolean) {
    waitForIdle()
    val laidOut = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).fetchSemanticsNodes()
        .mapNotNull { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            layouts.singleOrNull()?.takeIf { which(it.layoutInput.text.text) }
        }
    assertTrue("$case: none of the texts looked for is shown", laidOut.isNotEmpty())
    for (layout in laidOut) {
        val text = layout.layoutInput.text.text
        val lines = "${layout.lines()} in ${layout.layoutInput.constraints.maxWidth} px"
        assertFalse(
            "$case: \"$text\" is cut to $lines",
            (0 until layout.lineCount).any { layout.isLineEllipsized(it) } || layout.multiParagraph.didExceedMaxLines,
        )
        // Each line to its last character that shows, since spaces at a line's end hang past it unseen.
        val across = (0 until layout.lineCount).maxOf { line ->
            val last = (layout.getLineEnd(line) - 1 downTo layout.getLineStart(line)).firstOrNull { !text[it].isWhitespace() }
            if (last == null) 0f else layout.getBoundingBox(last).right
        }
        assertTrue(
            "$case: \"$text\" is cut off, $across by ${layout.multiParagraph.height} in ${layout.size}, as $lines",
            across <= layout.size.width + 1 && layout.multiParagraph.height <= layout.size.height + 1,
        )
        assertTrue("$case: \"$text\" takes ${layout.lineCount} lines, $lines", layout.lineCount <= mostLines)
        val brokenInside = (0 until layout.lineCount - 1).filter { line ->
            val end = layout.getLineEnd(line, visibleEnd = false)
            end > 0 && !Character.isWhitespace(text[end - 1])
        }
        assertTrue("$case: \"$text\" is broken inside a word, as $lines", brokenInside.isEmpty())
    }
}
