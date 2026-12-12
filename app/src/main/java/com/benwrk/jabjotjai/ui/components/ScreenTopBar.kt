package com.benwrk.jabjotjai.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.benwrk.jabjotjai.R

/**
 * A screen's top app bar: its [title], one line, with Back as the navigation icon where [onBack]
 * is given (`docs/rules/ui.md`), drawn as every top bar's Back is ([NavigationIconButton]), and [actions]
 * at the end. Material's small top app bar, on the
 * black of the screen. While a screen is in a mode that Back leaves, such as selecting, the
 * navigation icon is [backIcon], named [backDescription], in place of the arrow, and [beforeTitle]
 * can put a control before the title, such as the checkbox that selects every item. [afterTitle]
 * puts something small after it, such as the version and credit beside the app's name on Main, given
 * the room the title leaves it.
 *
 * The title is never cut short: Material 3 says "Don't truncate the headline text" and "Don't wrap text
 * in a small app bar" (m3.material.io/components/app-bars/guidelines, Headline, read 2026-12-10). Where
 * it does not fit whole, [shortTitle] stands in for it, heard as the whole title; what is after it has
 * only the room left. A title with no shorter one that fits, too long even alone, is drawn smaller just
 * enough to fit whole ([OneLineTitle]), as Main's name is beside the bin and the settings in a window
 * 229 dp wide.
 *
 * With [scrollBehavior], as where the window's height is compact ([rememberPageTopBarScroll]), it scrolls
 * away with the page's content, in the same colour throughout: the content is below it, never behind it.
 */
@Composable
fun ScreenTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    shortTitle: String? = null,
    @DrawableRes backIcon: Int = R.drawable.ic_arrow_back,
    backDescription: String = stringResource(R.string.back),
    beforeTitle: (@Composable () -> Unit)? = null,
    afterTitle: (@Composable (room: Dp) -> Unit)? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = TopAppBarDefaults.topAppBarColors()
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                beforeTitle?.invoke()
                // The room the title has after what stands before it, to choose the title that fits in it.
                BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                    val measurer = rememberTextMeasurer()
                    val style = LocalTextStyle.current
                    fun widthOf(text: String) = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
                    val across = constraints.maxWidth
                    val shown = if (shortTitle != null && widthOf(title) > across) shortTitle else title
                    val room = with(LocalDensity.current) { (across - widthOf(shown)).coerceAtLeast(0).toDp() }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val heard = if (shown == title) Modifier else Modifier.semantics { contentDescription = title }
                        if (widthOf(shown) > across) OneLineTitle(shown, heard) else Text(shown, maxLines = 1, modifier = heard)
                        afterTitle?.invoke(room)
                    }
                }
            }
        },
        modifier = modifier,
        navigationIcon = {
            if (onBack != null) NavigationIconButton(backIcon, backDescription, onClick = onBack)
        },
        actions = actions,
        colors = colors.copy(scrolledContainerColor = colors.containerColor),
        scrollBehavior = scrollBehavior,
    )
}

/**
 * A top app bar's title on one line, as a small bar's title is: at its style's own size where it fits, and
 * otherwise smaller, by steps, just enough that it fits whole, never cut (decision `0135`). At its smallest,
 * two fifths of that size, as [UnbrokenText]'s smallest, what still does not fit is clipped.
 */
@Composable
internal fun OneLineTitle(text: String, modifier: Modifier = Modifier) {
    val size = LocalTextStyle.current.fontSize
    Text(
        text,
        modifier = modifier,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        autoSize = TextAutoSize.StepBased(minFontSize = size * SMALLEST_TITLE_SHARE, maxFontSize = size, stepSize = size * TITLE_STEP_SHARE),
    )
}

/** The smallest [OneLineTitle] is drawn, as a share of its style's size: two fifths, as [UnbrokenText]'s smallest. */
private const val SMALLEST_TITLE_SHARE = 0.4f

/** How much smaller each size [OneLineTitle] tries is, as a share of its style's size. */
private const val TITLE_STEP_SHARE = 0.025f
