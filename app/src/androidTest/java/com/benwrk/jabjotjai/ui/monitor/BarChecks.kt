package com.benwrk.jabjotjai.ui.monitor

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

// What the tests of the monitor's bars ask of each: a target for a finger on every control, and text
// shown whole.

/** A narrow phone upright, the test phone upright, and the test phone on its side. */
internal val PHONE_WIDTHS: List<Dp> = listOf(360.dp, 411.dp, 891.dp)

/** This device at the text size [fontScale], scaled as the operating system scales it, less for larger text. */
internal fun densityAt(context: Context, fontScale: Float): Density =
    Density(context.createConfigurationContext(Configuration(context.resources.configuration).apply { this.fontScale = fontScale }))

private fun SemanticsNode.bounds() = Rect(positionInRoot.x, positionInRoot.y, positionInRoot.x + size.width, positionInRoot.y + size.height)

/**
 * That the bar tagged [bar] has [count] controls, each with at least 48 by 48 dp of its own within the
 * bar's sides, by its layout, without the room Compose's touch handling adds around a smaller control
 * where nothing else claims it. [case] names what was shown.
 */
internal fun ComposeContentTestRule.assertEveryControlTakesAFinger(bar: String, case: String, count: Int) {
    waitForIdle()
    val target = with(density) { 48.dp.toPx() }
    val sides = onNodeWithTag(bar).fetchSemanticsNode().bounds()
    val adjustable = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
    val controls = onAllNodes(hasClickAction() or adjustable).fetchSemanticsNodes().map { node ->
        val name = node.config.getOrNull(SemanticsProperties.ContentDescription) ?: node.config.getOrNull(SemanticsProperties.Text)
        name.toString() to node.bounds()
    }
    assertEquals("$case: ${controls.joinToString("\n") { it.first }}", count, controls.size)
    for ((name, at) in controls) {
        assertTrue("$case: $name takes $at, less than $target px", at.width >= target - 1 && at.height >= target - 1)
        assertTrue("$case: $name at $at is cut by the bar at $sides", at.left >= sides.left - 1 && at.right <= sides.right + 1)
    }
    for ((i, one) in controls.withIndex()) {
        for (other in controls.drop(i + 1)) {
            val overlap = one.second.deflate(1f).overlaps(other.second.deflate(1f))
            assertFalse("$case: ${one.first} at ${one.second} overlaps ${other.first} at ${other.second}", overlap)
        }
    }
}

/** That nothing written in the bar tagged [bar] is cut off, and none of it broken over lines but what [mayWrap]. */
internal fun ComposeContentTestRule.assertTextIsWhole(bar: String, case: String, mayWrap: (String) -> Boolean = { false }) {
    waitForIdle()
    val sides = onNodeWithTag(bar).fetchSemanticsNode().bounds()
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
    assertTrue("$case: no text in the bar", texts.isNotEmpty())
    for (node in texts) {
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue("$case: no layout for ${node.config}", node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
        val layout = layouts.single()
        val text = layout.layoutInput.text.text
        // From its lines, since hasVisualOverflow is true of any plain text with room to spare: its result is
        // laid out again as wide as it was allowed to be (`ParagraphLayoutCache`, Compose BOM 2026.11.01 source,
        // read 2026-12-05). Each line to its last character that shows, since the spaces that pad a value to a
        // fixed width hang past the line's end where they do not fit, unseen.
        val across = (0 until layout.lineCount).maxOf { line ->
            val last = (layout.getLineEnd(line) - 1 downTo layout.getLineStart(line)).firstOrNull { !text[it].isWhitespace() }
            if (last == null) 0f else layout.getBoundingBox(last).right
        }
        val down = layout.multiParagraph.height
        assertTrue("$case: \"$text\" is cut off, $across by $down in ${layout.size}", across <= layout.size.width + 1 && down <= layout.size.height + 1)
        // Lines past a limit are not laid out at all, so the lines above cannot show them.
        assertFalse("$case: \"$text\" is cut to ${layout.lineCount} lines", layout.multiParagraph.didExceedMaxLines)
        assertTrue("$case: \"$text\" is on ${layout.lineCount} lines", layout.lineCount == 1 || mayWrap(text))
        val at = node.bounds()
        assertTrue("$case: \"$text\" at $at is past the bar at $sides", at.left >= sides.left - 1 && at.right <= sides.right + 1)
    }
}
