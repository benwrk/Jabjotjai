package com.benwrk.jabjotjai.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.benwrk.jabjotjai.R

/**
 * A screen's top app bar: its [title], one line, with Back as the navigation icon where [onBack]
 * is given (`docs/rules/ui.md`), and [actions] at the end. Material's small top app bar, on the
 * black of the screen. While a screen is in a mode that Back leaves, such as selecting, the
 * navigation icon is [backIcon], named [backDescription], in place of the arrow, and [beforeTitle]
 * can put a control before the title, such as the checkbox that selects every item. [afterTitle]
 * puts something small after it, such as the version and credit beside the app's name on Main.
 */
@Composable
fun ScreenTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    @DrawableRes backIcon: Int = R.drawable.ic_arrow_back,
    backDescription: String = stringResource(R.string.back),
    beforeTitle: (@Composable () -> Unit)? = null,
    afterTitle: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                beforeTitle?.invoke()
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                afterTitle?.invoke()
            }
        },
        modifier = modifier,
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(painterResource(backIcon), contentDescription = backDescription) }
            }
        },
        actions = actions,
    )
}
