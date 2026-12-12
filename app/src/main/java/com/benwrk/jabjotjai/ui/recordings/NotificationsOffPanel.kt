package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.NotificationsOff
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.TonalActionButton
import com.benwrk.jabjotjai.ui.components.rememberTurnOnNotifications
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * Main's warning that notifications are off, for as long as they are (decision `0046`): what is
 * lost, titled in amber, as a stop not said can lose a night, and Turn on, tonal, since New
 * recording stays the screen's main action. It has no Not now.
 *
 * On a new install, until the permission has been refused when the app asked, or seen given, or a channel
 * turned off ([NotificationsOff.firstAsk]), it is a neutral step instead: "Allow notifications", what they
 * are for, and Allow, which shows the operating system's dialog (decision `0142`). Nothing has been lost yet,
 * so nothing is warned of.
 */
@Composable
internal fun NotificationsOffPanel(off: NotificationsOff, modifier: Modifier = Modifier) {
    val turnOn = rememberTurnOnNotifications()
    val spacing = MaterialTheme.spacing
    val first = off.firstAsk
    Panel(modifier.fillMaxWidth()) {
        Text(
            stringResource(if (first) R.string.notifications_allow_title else R.string.notifications_off_title),
            style = MaterialTheme.typography.titleMedium,
            color = if (first) Color.Unspecified else MaterialTheme.clinicalColors.warning,
        )
        Text(stringResource(if (first) R.string.notifications_allow_body else off.loss), modifier = Modifier.padding(top = spacing.small))
        TonalActionButton(
            stringResource(if (first) R.string.notifications_allow else R.string.notifications_turn_on),
            onClick = { turnOn(off) },
            modifier = Modifier.padding(top = spacing.medium),
        )
    }
}
