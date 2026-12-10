package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import com.benwrk.jabjotjai.R

/**
 * A screen's top app bar whose [title] names the one thing the screen shows and is read whole, as a
 * recording's page is named by the day and time it started: Material's medium flexible top app bar, Back,
 * where [onBack] is given, and [actions] on its first row, as on [ScreenTopBar], and the title on a row of
 * its own below them, the screen's width, in Material's headline style for it. Material asks that a
 * headline not be cut, and that one too long for a small app bar go in a medium flexible or large flexible
 * one, wrapped to two lines at most (decision `0132`). The title breaks only at its spaces ([UnbrokenText]):
 * a day and a time, each one word, go on one line where they fit, and otherwise the day above the time. The
 * bar is as tall as its title, and stays so as the screen scrolls.
 *
 * Where the title does not fit whole on two lines, [shortTitle] stands in for it, heard as the whole title,
 * as on [ScreenTopBar] (decision `0135`); a title with no shorter one, or a shorter one that does not fit
 * either, is drawn smaller until it does.
 */
@Composable
fun HeadlineTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    shortTitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    MediumFlexibleTopAppBar(
        // The bar sets the headline's style around its title, which the text takes.
        title = {
            // The room the title has on its row, to choose the title that fits in it whole.
            BoxWithConstraints {
                val measurer = rememberTextMeasurer()
                val style = LocalTextStyle.current
                fun fitsWhole(text: String): Boolean {
                    val layout = measurer.measure(text, style, constraints = Constraints(maxWidth = constraints.maxWidth))
                    return layout.lineCount <= HEADLINE_LINES && layout.breaksOnlyBetweenWords()
                }
                val shown = if (shortTitle != null && !fitsWhole(title)) shortTitle else title
                UnbrokenText(shown, modifier = if (shown == title) Modifier else Modifier.semantics { contentDescription = title })
            }
        },
        modifier = modifier,
        navigationIcon = { if (onBack != null) NavigationIconButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onClick = onBack) },
        actions = actions,
    )
}

/** The most lines Material wraps a medium flexible top app bar's headline to. */
private const val HEADLINE_LINES = 2
