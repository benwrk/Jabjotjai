package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R

/**
 * A screen's top app bar whose [title] names the one thing the screen shows and is read whole, as a
 * recording's page is named by the day and time it started: Material's medium flexible top app bar, Back
 * and [actions] on its first row, as on [ScreenTopBar], and the title on a row of its own below them, the
 * screen's width, in Material's headline style for it. Material asks that a headline not be cut, and that
 * one too long for a small app bar go in a medium flexible or large flexible one, wrapped to two lines at
 * most (decision `0132`). The title breaks only at its spaces ([UnbrokenText]): a day and a time, each one
 * word, go on one line where they fit, and otherwise the day above the time. The bar is as tall as its
 * title, and stays so as the screen scrolls.
 */
@Composable
fun HeadlineTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    MediumFlexibleTopAppBar(
        // The bar sets the headline's style around its title, which the text takes.
        title = { UnbrokenText(title) },
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back)) }
        },
        actions = actions,
    )
}
