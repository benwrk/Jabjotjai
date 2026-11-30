package com.benwrk.jabjotjai.ui.monitor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.monitor.DisplaySettings
import com.benwrk.jabjotjai.monitor.RR_CEILINGS_MS
import com.benwrk.jabjotjai.monitor.ScaleLadder
import com.benwrk.jabjotjai.ui.theme.MonitorColors
import java.math.BigDecimal

/**
 * The monitor's display controls: the chart's traces (see [TracesEditor]), then the settings for the
 * whole monitor.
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
    onDismiss: () -> Unit,
) {
    // Fully open at once: half open, a device in landscape shows only the first row or two.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        // The sheet has a window of its own, which would bring the status bar back over the monitor.
        HideStatusBar()
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.display_title), style = MaterialTheme.typography.titleMedium)

            TracesEditor(settings.traces, stepInUse, rangeInUse) { traces -> onChange { it.copy(traces = traces) } }

            Toggle(
                title = stringResource(R.string.display_pulse),
                hint = stringResource(R.string.display_pulse_hint),
                checked = settings.calibrationPulse,
                onCheckedChange = { shown -> onChange { it.copy(calibrationPulse = shown) } },
            )

            Toggle(
                title = stringResource(R.string.display_under_cutout),
                hint = stringResource(R.string.display_under_cutout_hint),
                checked = settings.chartUnderCutout,
                onCheckedChange = { under -> onChange { it.copy(chartUnderCutout = under) } },
            )

            // How the heart-rate and RR traces treat values that would mislead them; the raw file keeps all.
            Toggle(
                title = stringResource(R.string.display_trend_robust),
                hint = stringResource(R.string.display_trend_robust_hint),
                checked = settings.trendRobustScale,
                onCheckedChange = { robust -> onChange { it.copy(trendRobustScale = robust) } },
            )
            Toggle(
                title = stringResource(R.string.display_trend_no_contact),
                hint = stringResource(R.string.display_trend_no_contact_hint),
                checked = settings.trendHideNoContact,
                onCheckedChange = { hide -> onChange { it.copy(trendHideNoContact = hide) } },
            )
            Choices(stringResource(R.string.display_rr_ceiling)) {
                FilterChip(
                    selected = settings.rrCeilingMs == null,
                    onClick = { onChange { it.copy(rrCeilingMs = null) } },
                    label = { Text(stringResource(R.string.display_rr_ceiling_none)) },
                )
                for (ceiling in RR_CEILINGS_MS) {
                    FilterChip(
                        selected = settings.rrCeilingMs == ceiling,
                        onClick = { onChange { it.copy(rrCeilingMs = ceiling) } },
                        label = { Text(stringResource(R.string.display_rr_ceiling_ms, ceiling)) },
                    )
                }
            }

            // The beep itself is switched on and its volume set on the playback bar.
            Toggle(
                title = stringResource(R.string.display_beep_background),
                hint = stringResource(R.string.display_beep_background_hint),
                checked = settings.beepInBackground,
                enabled = settings.beep,
                onCheckedChange = { keep -> onChange { it.copy(beepInBackground = keep) } },
            )

            Toggle(
                title = stringResource(R.string.display_keep_screen_on),
                hint = stringResource(R.string.display_keep_screen_on_hint),
                checked = settings.keepScreenOn,
                onCheckedChange = { keep -> onChange { it.copy(keepScreenOn = keep) } },
            )

            // What locking the monitor also does; the lock itself is beside Stop on the top bar.
            Toggle(
                title = stringResource(R.string.display_lock_dim),
                hint = stringResource(R.string.display_lock_dim_hint),
                checked = settings.dimWhenLocked,
                onCheckedChange = { dim -> onChange { it.copy(dimWhenLocked = dim) } },
            )
            Toggle(
                title = stringResource(R.string.display_lock_hold_orientation),
                hint = stringResource(R.string.display_lock_hold_orientation_hint),
                checked = settings.holdOrientationWhenLocked,
                onCheckedChange = { hold -> onChange { it.copy(holdOrientationWhenLocked = hold) } },
            )

            // Asks first: one tap would otherwise lose a layout of traces built up over time.
            var askingToRestore by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { askingToRestore = true }) { Text(stringResource(R.string.display_restore)) }
            if (askingToRestore) {
                AlertDialog(
                    onDismissRequest = { askingToRestore = false },
                    title = { Text(stringResource(R.string.display_restore_title)) },
                    text = {
                        HideStatusBar()
                        Text(stringResource(R.string.display_restore_body))
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            askingToRestore = false
                            onChange { DisplaySettings() }
                        }) { Text(stringResource(R.string.display_restore_confirm)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { askingToRestore = false }) { Text(stringResource(R.string.display_restore_keep)) }
                    },
                )
            }
        }
    }
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) Color.Unspecified else MonitorColors.Secondary)
            Text(hint, color = MonitorColors.Secondary, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun Choices(title: String, chips: @Composable RowScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = chips)
    }
}

/** An ECG step as a multiple of the conventional 10 mm/mV: ×0.25 to ×4. */
fun ecgMultiple(index: Int): Float = ScaleLadder.ECG.mmPerUnit(index) / 10f

/** A setting's value without trailing zeros: 6.25, 12.5, 25. */
fun plainNumber(value: Float): String = BigDecimal(value.toString()).stripTrailingZeros().toPlainString()
