package com.benwrk.jabjotjai.ui.recordings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.TonalActionButton
import com.benwrk.jabjotjai.ui.components.askToRunUnrestricted
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * Main's warning that the user's battery settings restrict the app in the background, for as long
 * as they do (decision `0047`): a recording then ends soon after the app leaves the screen, so it is
 * said before New recording and above the running recording alike. Titled in amber, with the way
 * out and a tonal button to the operating system's request to let the app run unrestricted
 * (decision `0017`), since New recording stays the screen's main action. On One UI 9 that request
 * took the app out of Deep sleeping apps as well as Restricted (test phone, 2026-12-01). It has no
 * Not now: the restriction would end every recording.
 */
@Composable
internal fun BackgroundRestrictedPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val spacing = MaterialTheme.spacing
    Panel(modifier.fillMaxWidth()) {
        Text(stringResource(R.string.restricted_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.clinicalColors.warning)
        Text(stringResource(R.string.restricted_body), modifier = Modifier.padding(top = spacing.small))
        TonalActionButton(
            stringResource(R.string.battery_run_unrestricted),
            onClick = { askToRunUnrestricted(context) },
            modifier = Modifier.padding(top = spacing.medium),
        )
    }
}
