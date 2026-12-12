package com.benwrk.jabjotjai.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R

/**
 * Material's expand icon at the end of a row that opens and closes with a tap, saying which a tap will do:
 * expand more while the row is closed, expand less while it is [open]. Drawn only: the row tells a screen
 * reader whether it is open ([openState]). In the grey of secondary text unless [tint] is given.
 */
@Composable
fun ExpandIcon(open: Boolean, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(painterResource(if (open) R.drawable.ic_expand_less else R.drawable.ic_expand_more), contentDescription = null, tint = tint, modifier = modifier)
}

/** What a screen reader hears as the state of a row that opens and closes with a tap: Open or Closed, as [open] says. */
@Composable
fun openState(open: Boolean): String = stringResource(if (open) R.string.section_open else R.string.section_closed)
