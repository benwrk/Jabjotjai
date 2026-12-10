package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.LIST_PANE_WIDTH
import com.benwrk.jabjotjai.ui.READABLE_WIDTH
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * Main where the window has room for two panes (decision `0136`): Material's list-detail layout, as its
 * fixed-and-flexible panes across the whole window. [list], Main itself, is the fixed pane,
 * [LIST_PANE_WIDTH] wide at the window's start; the page's pane, the flexible one, takes the rest of the
 * window after Material's spacer, and in it the page of the recording chosen, [page], keeps to
 * [READABLE_WIDTH] in the middle, as a page that covers the window keeps to it in the middle of the window.
 * With no page chosen, the pane says where one comes from, as Material has a placeholder there, while
 * there are [recordings] to choose from; with none it stays empty. A page replaces the one before it by
 * fading, as the list stays where it is.
 */
@Composable
internal fun MainWithPage(
    page: String?,
    recordings: Boolean,
    list: @Composable () -> Unit,
    pageOf: @Composable (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MaterialTheme.spacing
    Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(spacing.extraLarge)) {
        Box(Modifier.width(LIST_PANE_WIDTH).fillMaxHeight()) { list() }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = READABLE_WIDTH).fillMaxSize()) {
                Crossfade(page, label = "page beside the list") { shown ->
                    if (shown != null) {
                        pageOf(shown)
                    } else if (recordings) {
                        Box(Modifier.fillMaxSize().padding(spacing.large), contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(R.string.main_page_beside_none),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}
