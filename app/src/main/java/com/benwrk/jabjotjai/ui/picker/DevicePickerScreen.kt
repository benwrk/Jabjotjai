package com.benwrk.jabjotjai.ui.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.SensorName
import com.benwrk.jabjotjai.ui.components.appendSensorIcon
import com.benwrk.jabjotjai.ui.components.sensorInlineContent
import com.benwrk.jabjotjai.ui.components.OutlinedActionButton
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * Lists the H10 sensors in range, each on a panel that starts a recording when tapped, under the
 * top app bar the activity gives it. Scan again is outlined: picking a sensor is the main action.
 * Why the last recording stopped and why the scan failed are technical faults, in light blue.
 */
@Composable
fun DevicePickerScreen(
    viewModel: ScanViewModel,
    failure: String?,
    onPick: (FoundSensor) -> Unit,
    modifier: Modifier = Modifier,
) {
    val found by viewModel.found.collectAsState()
    val scanning by viewModel.scanning.collectAsState()
    val error by viewModel.error.collectAsState()
    val spacing = MaterialTheme.spacing

    LaunchedEffect(Unit) { viewModel.scan() }

    Column(modifier.fillMaxSize().padding(horizontal = spacing.large), verticalArrangement = Arrangement.spacedBy(spacing.large)) {
        Text(stringResource(R.string.picker_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        failure?.let { Text(stringResource(R.string.picker_failed, it), color = MaterialTheme.clinicalColors.technical) }
        error?.let { Text(it, color = MaterialTheme.clinicalColors.technical) }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.medium)) {
            if (scanning) {
                CircularProgressIndicator(Modifier.size(SPINNER_SIZE), strokeWidth = SPINNER_STROKE)
                Text(stringResource(R.string.picker_scanning), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                OutlinedActionButton(stringResource(R.string.picker_scan), onClick = viewModel::scan)
                if (found.isEmpty()) Text(stringResource(R.string.picker_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
            contentPadding = PaddingValues(bottom = spacing.extraLarge),
        ) {
            items(found, key = { it.id }) { sensor ->
                Panel(Modifier.fillMaxWidth(), onClick = { onPick(sensor) }) {
                    // Choosing between sensors, the model counts too: the icon, then the model small
                    // and the id, as "⦿ H10 600D732D", heard as the whole name.
                    val name = SensorName.of(sensor.name)
                    val modelStyle = MaterialTheme.typography.labelSmall
                    val modelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    Text(
                        buildAnnotatedString {
                            appendSensorIcon(name.maker ?: stringResource(R.string.sensor_spoken))
                            append(" ")
                            name.model?.let { model ->
                                withStyle(SpanStyle(fontSize = modelStyle.fontSize, color = modelColor)) { append(model) }
                                append(" ")
                            }
                            append(name.id)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        inlineContent = sensorInlineContent(),
                    )
                    Text(
                        stringResource(R.string.picker_rssi, sensor.rssiDbm),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The scanning spinner: as tall as the line of text beside it, with a line to match. */
private val SPINNER_SIZE = 20.dp
private val SPINNER_STROKE = 2.dp
