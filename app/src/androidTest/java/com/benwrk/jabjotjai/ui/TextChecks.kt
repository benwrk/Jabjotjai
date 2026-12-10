package com.benwrk.jabjotjai.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

// What the tests of text that must never break ask of it (`docs/rules/ui.md`): an identifier, an address,
// or a number with its unit or percent sign, drawn whole on one line; and text never cut short.

/**
 * That each of [tokens] is drawn, and wherever it is, on one line and whole: no line breaks inside it,
 * none of it is left out for an ellipsis or a line limit, and none of it runs past the edge of the text
 * it is in. A space in a token matches a no-break space too, which is how one is kept from breaking.
 * [case] names what was shown.
 */
internal fun ComposeContentTestRule.assertUnbroken(case: String, vararg tokens: String) {
    waitForIdle()
    val layouts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        .map { node ->
            val results = mutableListOf<TextLayoutResult>()
            assertTrue("$case: no layout for ${node.config}", node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results))
            results.single()
        }
    for (token in tokens) {
        // Each place it is drawn, as the text is laid out, a no-break space read as a space.
        val places = layouts.flatMap { layout ->
            val text = layout.layoutInput.text.text.replace(NO_BREAK_SPACE, ' ')
            generateSequence(text.indexOf(token).takeIf { it >= 0 }) { from -> text.indexOf(token, from + 1).takeIf { it >= 0 } }
                .map { start -> layout to start }
                .toList()
        }
        assertTrue("$case: \"$token\" is not drawn; the texts are ${layouts.map { it.layoutInput.text.text }}", places.isNotEmpty())
        for ((layout, start) in places) {
            val text = layout.layoutInput.text.text
            val end = start + token.length - 1
            val line = layout.getLineForOffset(start)
            assertTrue("$case: \"$token\" breaks over lines in \"$text\"", layout.getLineForOffset(end) == line)
            assertFalse("$case: \"$token\" is cut short with an ellipsis in \"$text\"", layout.isLineEllipsized(line))
            // Lines past a limit are not laid out at all, so a token on one would not show.
            assertTrue("$case: \"$token\" is past the last line shown of \"$text\"", line < layout.lineCount && !layout.multiParagraph.didExceedMaxLines)
            // From its line's start, since the result is laid out again as wide as the text was allowed to
            // be (see `assertTextIsWhole`): a line aligned to its end then starts far right of where it is
            // drawn. On an emulator the heart rate's "73", aligned to its end, had its last digit at 453 px
            // in a text 79 px wide (`RunningReadingsTest`).
            val reach = layout.getBoundingBox(end).right - layout.getLineLeft(line)
            assertTrue("$case: \"$token\" reaches $reach, past the edge of \"$text\" at ${layout.size.width}", reach <= layout.size.width + 1)
        }
    }
}

/**
 * That no text drawn is cut short: none ends in an ellipsis, none has lines left out for a limit, and
 * none runs past its own edge. There is text to check, so a screen that drew none does not pass. [case]
 * names what was shown.
 */
internal fun ComposeContentTestRule.assertNothingCut(case: String) {
    waitForIdle()
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
    assertTrue("$case: no text is drawn", texts.isNotEmpty())
    for (node in texts) {
        val results = mutableListOf<TextLayoutResult>()
        assertTrue("$case: no layout for ${node.config}", node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results))
        val layout = results.single()
        val text = layout.layoutInput.text.text
        for (line in 0 until layout.lineCount) assertFalse("$case: \"$text\" is cut short with an ellipsis", layout.isLineEllipsized(line))
        assertFalse("$case: \"$text\" is cut to ${layout.lineCount} lines", layout.multiParagraph.didExceedMaxLines)
        // Each line's width, from its start, as in assertUnbroken.
        val widest = (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
        assertTrue("$case: \"$text\" is $widest wide, past its edge at ${layout.size.width}", widest <= layout.size.width + 1)
    }
}

private const val NO_BREAK_SPACE = '\u00A0'
