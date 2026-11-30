package com.benwrk.jabjotjai.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * An on/off setting (`docs/rules/ui.md`): its [title] and [hint], and a switch, the whole row
 * taking the tap, so it reads to a screen reader as one switch. Where [unavailable], the row is
 * drawn with Material's disabled colours for a list item and a switch, and a tap explains why.
 */
@Composable
fun SwitchRow(
    title: String,
    hint: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    unavailable: Unavailable? = null,
) {
    val text = ListItemDefaults.colors()
    val tap = if (unavailable == null) {
        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
    } else {
        Modifier.clickable(role = Role.Switch, onClick = unavailable.explain).heardAs(unavailable)
    }
    Row(
        modifier.fillMaxWidth().then(tap).padding(vertical = MaterialTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.large),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (unavailable == null) text.contentColor else text.disabledContentColor,
            )
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unavailable == null) text.supportingContentColor else text.disabledSupportingContentColor,
                )
            }
        }
        // No action of its own: the row takes the tap, so the switch and its words are one target.
        Switch(checked = checked, onCheckedChange = null, colors = SwitchDefaults.colors().let { if (unavailable == null) it else it.greyed() })
    }
}

/** These colours with the disabled ones drawn as the enabled, on a switch that stays enabled. */
private fun SwitchColors.greyed(): SwitchColors = copy(
    checkedThumbColor = disabledCheckedThumbColor,
    checkedTrackColor = disabledCheckedTrackColor,
    checkedBorderColor = disabledCheckedBorderColor,
    checkedIconColor = disabledCheckedIconColor,
    uncheckedThumbColor = disabledUncheckedThumbColor,
    uncheckedTrackColor = disabledUncheckedTrackColor,
    uncheckedBorderColor = disabledUncheckedBorderColor,
    uncheckedIconColor = disabledUncheckedIconColor,
)
