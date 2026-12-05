package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.capture.ResumedBeep
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.RR_CEILINGS_MS
import com.benwrk.jabjotjai.monitor.ScaleLadder
import com.benwrk.jabjotjai.ui.components.DestructiveTextButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.SegmentedChoices
import com.benwrk.jabjotjai.ui.components.Setting
import com.benwrk.jabjotjai.ui.components.SwitchRow
import com.benwrk.jabjotjai.ui.components.TextActionButton
import com.benwrk.jabjotjai.ui.components.unavailableBecause
import com.benwrk.jabjotjai.ui.theme.spacing
import kotlinx.coroutines.launch
import java.math.BigDecimal

/**
 * The monitor's display controls, the cog menu: the chart's traces (see [TracesEditor]), then the
 * settings for the whole monitor on one panel, each on/off setting a switch, as a bedside monitor's
 * setup window lists them. Restore defaults, the least used, is a text button that asks first, and
 * under it another opens the licences of the software the app includes.
 * Whatever is greyed says why in a snackbar at the sheet's foot when tapped.
 *
 * @param stepInUse the gain step each waveform trace is drawn at now, by its place in the chart
 * @param rangeInUse the range each heart-rate or RR trace is drawn across now, by its place
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplaySheet(
    settings: DisplaySettings,
    stepInUse: (Int) -> Int?,
    rangeInUse: (Int) -> Pair<Int, Int>?,
    onChange: ((DisplaySettings) -> DisplaySettings) -> Unit,
    onOpenLicences: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val explain: (String) -> Unit = { reason ->
        scope.launch {
            // A tap on another greyed control replaces the reason shown, rather than queueing behind it.
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(reason)
        }
    }
    // Fully open at once: half open, a device in landscape shows only the first row or two.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) {
        // The sheet has a window of its own, which would bring the status bar back over the monitor.
        HideStatusBar()
        Box {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
                verticalArrangement = Arrangement.spacedBy(spacing.large),
            ) {
                Text(stringResource(R.string.display_title), style = MaterialTheme.typography.titleLarge)

                TracesEditor(settings.traces, stepInUse, rangeInUse, explain) { traces -> onChange { it.copy(traces = traces) } }

                Panel(
                    Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentPadding = PaddingValues(horizontal = spacing.medium, vertical = spacing.extraSmall),
                ) {
                    SwitchRow(
                        title = stringResource(R.string.display_pulse),
                        hint = stringResource(R.string.display_pulse_hint),
                        checked = settings.calibrationPulse,
                        onCheckedChange = { shown -> onChange { it.copy(calibrationPulse = shown) } },
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = stringResource(R.string.display_under_cutout),
                        hint = stringResource(R.string.display_under_cutout_hint),
                        checked = settings.chartUnderCutout,
                        onCheckedChange = { under -> onChange { it.copy(chartUnderCutout = under) } },
                    )
                    HorizontalDivider()
                    // How the heart-rate and RR traces treat values that would mislead them; the raw file keeps all.
                    SwitchRow(
                        title = stringResource(R.string.display_trend_robust),
                        hint = stringResource(R.string.display_trend_robust_hint),
                        checked = settings.trendRobustScale,
                        onCheckedChange = { robust -> onChange { it.copy(trendRobustScale = robust) } },
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = stringResource(R.string.display_trend_no_contact),
                        hint = stringResource(R.string.display_trend_no_contact_hint),
                        checked = settings.trendHideNoContact,
                        onCheckedChange = { hide -> onChange { it.copy(trendHideNoContact = hide) } },
                    )
                    HorizontalDivider()
                    Setting(stringResource(R.string.display_rr_ceiling), Modifier.padding(vertical = spacing.small)) {
                        SegmentedChoices(
                            options = listOf(null) + RR_CEILINGS_MS,
                            selected = settings.rrCeilingMs,
                            label = { ceiling -> ceiling?.toString() ?: stringResource(R.string.display_rr_ceiling_none) },
                            onSelect = { ceiling -> onChange { it.copy(rrCeilingMs = ceiling) } },
                        )
                    }
                    HorizontalDivider()
                    // The beep itself is switched on and its volume set on the playback bar.
                    SwitchRow(
                        title = stringResource(R.string.display_beep_background),
                        hint = ResumedBeep.backgroundHint(LocalResources.current),
                        checked = settings.beepInBackground,
                        onCheckedChange = { keep -> onChange { it.copy(beepInBackground = keep) } },
                        unavailable = if (settings.beep) null else unavailableBecause(stringResource(R.string.display_unavailable_beep), explain),
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = stringResource(R.string.display_hide_heart_rate),
                        hint = stringResource(R.string.display_hide_heart_rate_hint),
                        checked = settings.hideHeartRateOnLockScreen,
                        onCheckedChange = { hide -> onChange { it.copy(hideHeartRateOnLockScreen = hide) } },
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = stringResource(R.string.display_keep_screen_on),
                        hint = stringResource(R.string.display_keep_screen_on_hint),
                        checked = settings.keepScreenOn,
                        onCheckedChange = { keep -> onChange { it.copy(keepScreenOn = keep) } },
                    )
                    HorizontalDivider()
                    // What locking the monitor also does; the lock itself is beside Stop on the top bar.
                    SwitchRow(
                        title = stringResource(R.string.display_lock_dim),
                        hint = stringResource(R.string.display_lock_dim_hint),
                        checked = settings.dimWhenLocked,
                        onCheckedChange = { dim -> onChange { it.copy(dimWhenLocked = dim) } },
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = stringResource(R.string.display_lock_hold_orientation),
                        hint = stringResource(R.string.display_lock_hold_orientation_hint),
                        checked = settings.holdOrientationWhenLocked,
                        onCheckedChange = { hold -> onChange { it.copy(holdOrientationWhenLocked = hold) } },
                    )
                }

                // Asks first: one tap would otherwise lose a layout of traces built up over time, so
                // its confirmation is drawn as a destructive action.
                var askingToRestore by rememberSaveable { mutableStateOf(false) }
                TextActionButton(stringResource(R.string.display_restore), onClick = { askingToRestore = true })
                if (askingToRestore) {
                    AlertDialog(
                        onDismissRequest = { askingToRestore = false },
                        title = { Text(stringResource(R.string.display_restore_title)) },
                        text = {
                            HideStatusBar()
                            Text(stringResource(R.string.display_restore_body))
                        },
                        confirmButton = {
                            DestructiveTextButton(stringResource(R.string.display_restore_confirm), onClick = {
                                askingToRestore = false
                                onChange { DisplaySettings() }
                            })
                        },
                        dismissButton = {
                            TextActionButton(stringResource(R.string.display_restore_keep), onClick = { askingToRestore = false })
                        },
                    )
                }
                TextActionButton(stringResource(R.string.licences_title), onClick = onOpenLicences)
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(spacing.large))
        }
    }
}

/** An ECG step as a multiple of the conventional 10 mm/mV: ×0.25 to ×4. */
fun ecgMultiple(index: Int): Float = ScaleLadder.ECG.mmPerUnit(index) / 10f

/** A setting's value without trailing zeros: 6.25, 12.5, 25. */
fun plainNumber(value: Float): String = BigDecimal(value.toString()).stripTrailingZeros().toPlainString()
