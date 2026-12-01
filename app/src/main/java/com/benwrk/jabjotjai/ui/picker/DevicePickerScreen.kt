package com.benwrk.jabjotjai.ui.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.ui.components.CardMainAction
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.SensorName
import com.benwrk.jabjotjai.ui.components.appendSensorIcon
import com.benwrk.jabjotjai.ui.components.sensorInlineContent
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.liveStyle
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * The H10 sensors in range, to choose the one New recording on Main starts with (`docs/spec.md`
 * 0.11 item 3), under the top app bar the activity gives it. A card at the top holds the scan: while
 * it scans, a spinner with Scanning… in its main action's place, and once it has, Scan again there,
 * filled while no sensor was found, tonal once one was, when choosing one is the main action; under
 * it, centred, how to wake a sensor. Why the last recording stopped and why the scan failed follow
 * in the card, as technical faults, in light blue. Under the card, "Sensors in range" heads a row
 * for each sensor, as "Past recordings" heads Main's, and a tap on one chooses it and returns to
 * Main; with none found, a quiet "No H10 found" stands in the middle of the space left.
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
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(Unit) { viewModel.scan() }

    Column(modifier.fillMaxSize().padding(horizontal = spacing.large)) {
        Panel(Modifier.fillMaxWidth()) {
            if (scanning) {
                Box(Modifier.fillMaxWidth().height(MaterialTheme.liveStyle.stripHeight), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.medium)) {
                        CircularProgressIndicator(Modifier.size(SPINNER_SIZE), strokeWidth = SPINNER_STROKE)
                        Text(stringResource(R.string.picker_scanning), color = secondary)
                    }
                }
            } else {
                CardMainAction(AnnotatedString(stringResource(R.string.picker_scan)), onClick = viewModel::scan, main = found.isEmpty())
            }
            Text(
                stringResource(R.string.picker_hint),
                style = MaterialTheme.typography.bodySmall,
                color = secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.medium),
            )
            failure?.let {
                Text(
                    stringResource(R.string.picker_failed, it),
                    color = MaterialTheme.clinicalColors.technical,
                    modifier = Modifier.padding(top = spacing.small),
                )
            }
            error?.let { Text(it, color = MaterialTheme.clinicalColors.technical, modifier = Modifier.padding(top = spacing.small)) }
        }
        if (found.isNotEmpty()) {
            Text(
                stringResource(R.string.picker_in_range),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = spacing.large, bottom = spacing.small).semantics { heading() },
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
                contentPadding = PaddingValues(bottom = spacing.extraLarge),
            ) {
                items(found, key = { it.id }) { sensor -> SensorRow(sensor, onPick = { onPick(sensor) }) }
            }
        } else if (!scanning) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.picker_none), style = MaterialTheme.typography.bodyMedium, color = secondary)
            }
        }
    }
}

/**
 * A sensor in range, as a recording's row is laid out on Main: its name as the title, the icon,
 * then the model small and the id, as "⦿ H10 600D732D", heard as the whole name, since choosing
 * between sensors the model counts too; and its signal under it. A tap does [onPick].
 */
@Composable
private fun SensorRow(sensor: FoundSensor, onPick: () -> Unit) {
    val spacing = MaterialTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(), onClick = onPick) {
        Column(Modifier.padding(horizontal = spacing.medium, vertical = spacing.small)) {
            val name = SensorName.of(sensor.name)
            val modelStyle = MaterialTheme.typography.labelSmall
            Text(
                buildAnnotatedString {
                    appendSensorIcon(name.maker ?: stringResource(R.string.sensor_spoken))
                    append(" ")
                    name.model?.let { model ->
                        withStyle(SpanStyle(fontSize = modelStyle.fontSize, color = secondary)) { append(model) }
                        append(" ")
                    }
                    append(name.id)
                },
                inlineContent = sensorInlineContent(),
            )
            Text(stringResource(R.string.picker_rssi, sensor.rssiDbm), style = MaterialTheme.typography.bodySmall, color = secondary)
        }
    }
}

/** The scanning spinner: as tall as the line of text beside it, with a line to match. */
private val SPINNER_SIZE = 20.dp
private val SPINNER_STROKE = 2.dp
