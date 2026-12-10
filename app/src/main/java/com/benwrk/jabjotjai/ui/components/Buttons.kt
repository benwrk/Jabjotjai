package com.benwrk.jabjotjai.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.theme.liveStyle
import com.benwrk.jabjotjai.ui.theme.spacing

// Buttons by emphasis (`docs/rules/ui.md`, decision `0026`): one filled button for a screen's main
// action, tonal or outlined for the others, text for the least important and a dialog's actions,
// and the error colour for a destructive one. Each has 8 dp corners, the theme's small shape, where
// Material draws a pill. Each can be [Unavailable]: drawn with that button's disabled colours from
// Material, it still takes the tap that explains why.

/** A screen's main action: the one filled button on it. */
@Composable
fun FilledActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, unavailable: Unavailable? = null) {
    FilledActionButton(AnnotatedString(text), onClick, modifier, unavailable)
}

/** A filled button whose [text] may hold icons drawn by [inlineContent], such as the sensor's (see `Sensor.kt`). */
@Composable
fun FilledActionButton(
    text: AnnotatedString,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    unavailable: Unavailable? = null,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
) {
    Button(
        onClick = unavailable?.explain ?: onClick,
        modifier = modifier.heardAs(unavailable),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors().greyedIf(unavailable),
    ) { Text(text, inlineContent = inlineContent) }
}

/** An action that matters, but less than the screen's main one. */
@Composable
fun TonalActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, unavailable: Unavailable? = null) {
    TonalActionButton(AnnotatedString(text), onClick, modifier, unavailable)
}

/** A tonal button whose [text] may hold icons drawn by [inlineContent], as [FilledActionButton]'s may. */
@Composable
fun TonalActionButton(
    text: AnnotatedString,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    unavailable: Unavailable? = null,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
) {
    FilledTonalButton(
        onClick = unavailable?.explain ?: onClick,
        modifier = modifier.heardAs(unavailable),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.filledTonalButtonColors().greyedIf(unavailable),
    ) { Text(text, inlineContent = inlineContent) }
}

/**
 * A secondary action, in the controls' steel blue. Its border is the outline role, as a segmented
 * button's and a text field's are, rather than Material's fainter default, so it reads as a
 * control on black.
 */
@Composable
fun OutlinedActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, unavailable: Unavailable? = null) {
    OutlinedBase(text, onClick, modifier, unavailable, MaterialTheme.colorScheme.primary)
}

/** One of the least important actions, or a dialog's. */
@Composable
fun TextActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, unavailable: Unavailable? = null) {
    TextBase(text, onClick, modifier, unavailable, MaterialTheme.colorScheme.primary)
}

/** A destructive action, such as Delete or Remove, on a screen or a panel. */
@Composable
fun DestructiveActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, unavailable: Unavailable? = null) {
    OutlinedBase(text, onClick, modifier, unavailable, MaterialTheme.colorScheme.error)
}

/** A destructive action in a dialog, or on a row among others. */
@Composable
fun DestructiveTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, unavailable: Unavailable? = null) {
    TextBase(text, onClick, modifier, unavailable, MaterialTheme.colorScheme.error)
}

/**
 * An outlined button. Greyed, it keeps its outline in the same disabled grey as its text, so it
 * still reads as a button that cannot be used now (decision `0026`: unavailable is shown, not
 * hidden). Material's own disabled outline is the outline colour at 10%
 * (`OutlinedButtonTokens.DisabledContainerOpacity` in Material 3 Compose 1.5.0, read 2026-11-30),
 * which on the app's dark panels left no edge that could be seen: 0x252525 on a 0x222222 panel,
 * measured on the test phone. The outlined step buttons and the segmented choices do the same.
 */
@Composable
private fun OutlinedBase(text: String, onClick: () -> Unit, modifier: Modifier, unavailable: Unavailable?, contentColor: Color) {
    val colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor)
    OutlinedButton(
        onClick = unavailable?.explain ?: onClick,
        modifier = modifier.heardAs(unavailable),
        shape = MaterialTheme.shapes.small,
        colors = colors.greyedIf(unavailable),
        border = BorderStroke(
            ButtonDefaults.outlinedButtonBorder().width,
            if (unavailable == null) MaterialTheme.colorScheme.outline else colors.disabledContentColor,
        ),
    ) { Text(text) }
}

@Composable
private fun TextBase(text: String, onClick: () -> Unit, modifier: Modifier, unavailable: Unavailable?, contentColor: Color) {
    TextButton(
        onClick = unavailable?.explain ?: onClick,
        modifier = modifier.heardAs(unavailable),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.textButtonColors(contentColor = contentColor).greyedIf(unavailable),
    ) { Text(text) }
}

/**
 * An icon button that a screen reader hears as [description], what it does and, on a row, to which
 * item. Holding it shows [tooltip] in Material's plain tooltip (`docs/rules/ui.md`, decision
 * `0037`): by default the same words, or for a row's button only the action, since the finger is
 * already on the row. In the grey of secondary text, or the error colour where [destructive].
 * Material 3 1.5.0 marks its
 * tooltip "experimental and is likely to change or to be removed in the future" (the compiler,
 * 2026-12-01), so an update may need this changed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconActionButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    unavailable: Unavailable? = null,
    tooltip: String = description,
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Tooltipped(tooltip) {
        IconButton(
            onClick = unavailable?.explain ?: onClick,
            modifier = modifier.semantics { contentDescription = description }.heardAs(unavailable),
            colors = IconButtonDefaults.iconButtonColors(contentColor = tint).greyedIf(unavailable),
        ) { Icon(painterResource(icon), contentDescription = null) }
    }
}

/**
 * A top app bar's navigation icon, Back or what stands in for it, drawn as Material draws one: an icon
 * button in the colour Material gives a top app bar's navigation icon
 * (`TopAppBarDefaults.topAppBarColors().navigationIconContentColor`), so it reads the same on a bar of the
 * app's own, as the monitor's steel-blue bar, as on a screen's top app bar, rather than in the grey of a
 * row's actions. A screen reader hears it as [description], which holding it shows, as [IconActionButton]'s does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavigationIconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = TopAppBarDefaults.topAppBarColors().navigationIconContentColor
    Tooltipped(description) {
        IconButton(
            onClick = onClick,
            modifier = modifier.semantics { contentDescription = description },
            colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
        ) { Icon(painterResource(icon), contentDescription = null) }
    }
}

/**
 * A value between an outlined button that lowers it and one that raises it, each named for a
 * screen reader, and either one [Unavailable] at the end of the value's range.
 */
@Composable
fun Stepper(
    value: String,
    lowerDescription: String,
    raiseDescription: String,
    onLower: () -> Unit,
    onRaise: () -> Unit,
    modifier: Modifier = Modifier,
    lowerUnavailable: Unavailable? = null,
    raiseUnavailable: Unavailable? = null,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)) {
        StepButton(R.drawable.ic_remove, lowerDescription, onLower, lowerUnavailable)
        Text(value, style = MaterialTheme.typography.bodyLarge)
        StepButton(R.drawable.ic_add, raiseDescription, onRaise, raiseUnavailable)
    }
}

@Composable
private fun StepButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, unavailable: Unavailable?) {
    val colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
    OutlinedIconButton(
        onClick = unavailable?.explain ?: onClick,
        modifier = Modifier.semantics { contentDescription = description }.heardAs(unavailable),
        shape = MaterialTheme.shapes.small,
        colors = colors.greyedIf(unavailable),
        border = BorderStroke(
            IconButtonDefaults.outlinedIconButtonBorder(enabled = true).width,
            if (unavailable == null) MaterialTheme.colorScheme.outline else colors.disabledContentColor,
        ),
    ) { Icon(painterResource(icon), contentDescription = null) }
}

/** These colours, or where [unavailable], the disabled ones drawn on a button that stays enabled. */
internal fun ButtonColors.greyedIf(unavailable: Unavailable?): ButtonColors =
    if (unavailable == null) this else copy(containerColor = disabledContainerColor, contentColor = disabledContentColor)

/** These colours, or where [unavailable], the disabled ones drawn on a button that stays enabled. */
private fun IconButtonColors.greyedIf(unavailable: Unavailable?): IconButtonColors =
    if (unavailable == null) this else copy(containerColor = disabledContainerColor, contentColor = disabledContentColor)

/** A destructive item in a menu, such as Delete, in the error colour. */
@Composable
fun DestructiveMenuItem(text: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error),
    )
}

/**
 * [content], an icon-only control, with [tooltip] shown in Material's plain tooltip while it is held
 * (`docs/rules/ui.md`). [IconActionButton] has it already; a control drawn another way, such as one
 * with a badge, takes it from here. Material 3 1.5.0 marks the tooltip experimental (see
 * [IconActionButton]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Tooltipped(tooltip: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState(),
        content = content,
    )
}

/**
 * A card's main action, across the card and as tall as the running recording's ECG strip, so a
 * card's main action has the same size wherever it is: Allow and Scan again in the picker. Filled
 * as the screen's [main] action, and tonal while something else is.
 */
@Composable
fun CardMainAction(
    text: AnnotatedString,
    onClick: () -> Unit,
    main: Boolean = true,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
) {
    val modifier = Modifier.fillMaxWidth().height(MaterialTheme.liveStyle.stripHeight)
    if (main) {
        FilledActionButton(text, onClick, modifier, inlineContent = inlineContent)
    } else {
        TonalActionButton(text, onClick, modifier, inlineContent = inlineContent)
    }
}
