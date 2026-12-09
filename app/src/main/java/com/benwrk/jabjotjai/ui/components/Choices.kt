package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.theme.spacing

/** A setting's [title] above the control that sets it, as a bedside monitor's setup window lays one out. */
@Composable
fun Setting(title: String, modifier: Modifier = Modifier, control: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        control()
    }
}

/**
 * Two to five exclusive [options] as one segmented button row across the width (`docs/rules/ui.md`);
 * more are a [MenuChoice]. The chosen one is filled in the controls' steel blue and ticked, so
 * colour is not the only sign of it. Its ends have the theme's small corners, where Material draws
 * a pill, and each segment has less padding than Material's, so five short labels fit across a
 * phone held upright. An option that is [unavailable] is greyed and explains itself when tapped. A
 * label a screen reader would misread, as "5m" for metres, is said as [spoken] gives it.
 */
@Composable
fun <T> SegmentedChoices(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    unavailable: @Composable (T) -> Unavailable? = { null },
    spoken: (@Composable (T) -> String)? = null,
) {
    require(options.size in 2..5) { "${options.size} choices: two to five are a segmented row, more are a menu" }
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    val padding = PaddingValues(horizontal = MaterialTheme.spacing.small, vertical = MaterialTheme.spacing.small)
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            val greyed = unavailable(option)
            SegmentedButton(
                selected = option == selected,
                onClick = greyed?.explain ?: { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size, MaterialTheme.shapes.small),
                modifier = Modifier.heardAs(greyed),
                colors = if (greyed == null) colors else colors.greyed(),
                contentPadding = padding,
            ) {
                val said = spoken?.invoke(option)
                Text(label(option), modifier = if (said != null) Modifier.semantics { contentDescription = said } else Modifier)
            }
        }
    }
}

/**
 * These colours with an unchosen segment drawn as a disabled one, on a segment that stays enabled.
 * Its border takes the disabled text's grey, as a greyed button's does (see `Buttons.kt`), so the
 * row's outline stays whole.
 */
private fun SegmentedButtonColors.greyed(): SegmentedButtonColors = copy(
    inactiveContainerColor = disabledInactiveContainerColor,
    inactiveContentColor = disabledInactiveContentColor,
    inactiveBorderColor = disabledInactiveContentColor,
)

/**
 * More than five exclusive [options], as an exposed dropdown menu (`docs/rules/ui.md`): a read-only
 * field titled [title] showing [shown], the chosen option unless given, that opens the list, where
 * the chosen one is ticked. [leading], where given, draws something before each option and before
 * the chosen one in the field, such as a signal's colour.
 */
@Composable
fun <T> MenuChoice(
    title: String,
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    shown: String? = null,
    leading: (@Composable (T) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = shown ?: selected?.let { label(it) }.orEmpty(),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(title) },
            leadingIcon = if (leading != null && selected != null) ({ leading(selected) }) else null,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in options) {
                val chosen = option == selected
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    modifier = Modifier.semantics { this.selected = chosen },
                    leadingIcon = leading?.let { draw -> { draw(option) } },
                    trailingIcon = if (chosen) ({ Icon(painterResource(R.drawable.ic_check), contentDescription = null) }) else null,
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}
