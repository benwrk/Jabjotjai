package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * A raised dark grey panel, as a bedside monitor's setup windows are (decision `0026`), holding a
 * list row or a group of settings. [color] is one of the scheme's surface containers: the default
 * on the black of a screen, a higher one on a sheet, which is itself a panel. What is drawn on it
 * takes the matching text colour, and is clipped to its corners, a tap's ripple included. With
 * [onClick], the whole panel takes a tap. [border] edges it, as [chosenBorder] marks the one chosen.
 */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentPadding: PaddingValues = PaddingValues(MaterialTheme.spacing.medium),
    onClick: (() -> Unit)? = null,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val inside: @Composable () -> Unit = { Column(Modifier.padding(contentPadding), content = content) }
    if (onClick == null) {
        Surface(modifier, shape = MaterialTheme.shapes.medium, color = color, border = border, content = inside)
    } else {
        Surface(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.medium, color = color, border = border, content = inside)
    }
}

/**
 * The edge of a panel marked as the one chosen, as the row whose page shows beside a list: the
 * controls' steel blue, as wide as Material's outlined button's edge.
 */
@Composable
fun chosenBorder(): BorderStroke = BorderStroke(ButtonDefaults.outlinedButtonBorder().width, MaterialTheme.colorScheme.primary)

/**
 * A small square in a signal's colour, beside a control that names the signal (decision `0026`);
 * split into stripes for a signal of several [colors], such as the accelerometer's three axes.
 */
@Composable
fun Swatch(colors: List<Color>, modifier: Modifier = Modifier) {
    Row(modifier.size(SWATCH_SIZE).clip(MaterialTheme.shapes.extraSmall)) {
        for (color in colors) Box(Modifier.weight(1f).fillMaxHeight().background(color))
    }
}

/** A swatch's side: about a capital letter's height in the body text beside it. */
private val SWATCH_SIZE = 12.dp
