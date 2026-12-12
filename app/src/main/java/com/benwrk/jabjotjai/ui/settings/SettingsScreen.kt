package com.benwrk.jabjotjai.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.rememberAppVersion
import com.benwrk.jabjotjai.ui.components.rememberPageTopBarScroll
import com.benwrk.jabjotjai.ui.components.topBarScroll
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * The settings page, reached from Main's top bar (decision `0141`): what applies to the whole app, in sections
 * under headings, each on a panel, as the cog menu groups the monitor's own. The monitor's settings stay in its
 * cog menu, beside what they change. For now it holds About: the app's name, the version running, the credit
 * as decision `0018` words it, and Third-party licences, which opens the licences of the software the app
 * includes ([onOpenLicences]). A setting for the whole app goes in a section of its own above About.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenLicences: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = MaterialTheme.spacing
    // Where the window's height is compact, the top bar scrolls away with the page.
    val topBarScroll = rememberPageTopBarScroll()
    Column(modifier.fillMaxSize().topBarScroll(topBarScroll)) {
        ScreenTopBar(title = stringResource(R.string.main_settings), onBack = onBack, scrollBehavior = topBarScroll)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
            verticalArrangement = Arrangement.spacedBy(spacing.large),
        ) {
            Section(stringResource(R.string.settings_about)) {
                Column(Modifier.padding(spacing.medium), verticalArrangement = Arrangement.spacedBy(spacing.extraSmall)) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.settings_version, rememberAppVersion()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.settings_credit), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
                // The whole row opens the licences, its chevron saying that a tap leads on.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onOpenLicences)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = spacing.medium, vertical = spacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.licences_title), modifier = Modifier.weight(1f))
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A section of the page under its [heading], on a panel of its own. */
@Composable
private fun Section(heading: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        Text(heading, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(), content = content)
    }
}
