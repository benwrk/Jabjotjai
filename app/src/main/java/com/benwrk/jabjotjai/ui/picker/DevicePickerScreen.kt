package com.benwrk.jabjotjai.ui.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.benwrk.jabjotjai.R
import com.benwrk.jabjotjai.raw.Sensor
import com.benwrk.jabjotjai.ui.components.CardMainAction
import com.benwrk.jabjotjai.ui.components.Panel
import com.benwrk.jabjotjai.ui.components.SENSOR_MARK
import com.benwrk.jabjotjai.ui.components.ScreenTopBar
import com.benwrk.jabjotjai.ui.components.SensorName
import com.benwrk.jabjotjai.ui.components.appendSensorIcon
import com.benwrk.jabjotjai.ui.components.sensorInlineContent
import com.benwrk.jabjotjai.ui.components.withSensor
import com.benwrk.jabjotjai.ui.theme.clinicalColors
import com.benwrk.jabjotjai.ui.theme.liveStyle
import com.benwrk.jabjotjai.ui.theme.spacing

/**
 * The H10 sensors in range, to choose the one New recording on Main starts with (`docs/spec.md`
 * `one-way-to-start`), under the top app bar the activity gives it. A card at the top holds the scan: while
 * it scans, a spinner with Scanning… in its main action's place, and once it has, Scan again there,
 * filled while no sensor was found, tonal once one was, when choosing one is the main action; under
 * it, centred, how to wake a sensor. Why the last recording stopped and why the scan failed follow
 * in the card, in amber (decision `0043`). Under the card, "Sensors in range" heads a row
 * for each sensor, as "Past recordings" heads Main's, and a tap on one chooses it and returns to
 * Main; with none found, a quiet "No H10 found" stands in the middle of the space left.
 *
 * All of it scrolls, the card and the heading with the sensors, as Main's list does, so that where the
 * window's height is compact the top bar scrolls away with it (`docs/spec.md` `compact-height-top-bars`). Only the
 * sensors scrolled: in a window 891 by 229 dp the card and the heading left them no height.
 *
 * Where New recording has a sensor to start with, [startsWith], the card says which, as New recording names
 * it: "New recording uses ⦿ A1B2C3D4", heard with the sensor's whole name, so the choice is made knowing it.
 */
@Composable
fun DevicePickerScreen(
    viewModel: ScanViewModel,
    failure: String?,
    onPick: (FoundSensor) -> Unit,
    modifier: Modifier = Modifier,
    startsWith: Sensor? = null,
) {
    val found by viewModel.found.collectAsState()
    val scanning by viewModel.scanning.collectAsState()
    val error by viewModel.error.collectAsState()
    val spacing = MaterialTheme.spacing
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(Unit) { viewModel.open() }

    val card: @Composable () -> Unit = {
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
            startsWith?.let { sensor ->
                val name = SensorName.of(sensor.name)
                Text(
                    withSensor(stringResource(R.string.picker_new_recording_uses, SENSOR_MARK), name, name.spokenKind(stringResource(R.string.sensor_spoken))),
                    inlineContent = sensorInlineContent(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = spacing.medium),
                )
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
                    color = MaterialTheme.clinicalColors.warning,
                    modifier = Modifier.padding(top = spacing.small),
                )
            }
            error?.let { Text(it, color = MaterialTheme.clinicalColors.warning, modifier = Modifier.padding(top = spacing.small)) }
        }
    }
    if (found.isNotEmpty()) {
        LazyColumn(
            modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = spacing.large, end = spacing.large, bottom = spacing.extraLarge),
            verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
        ) {
            item(key = "scan") { card() }
            item(key = "heading") {
                // Less the list's spacing above and below it, so it stands where it did over a list of its own.
                Text(
                    stringResource(R.string.picker_in_range),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .padding(top = spacing.large - spacing.extraSmall, bottom = spacing.small - spacing.extraSmall)
                        .semantics { heading() },
                )
            }
            items(found, key = { it.id }) { sensor -> SensorRow(sensor, onPick = { onPick(sensor) }) }
        }
    } else {
        CardOverSpaceLeft(
            card,
            saying = if (scanning) {
                null
            } else {
                { Text(stringResource(R.string.picker_none), style = MaterialTheme.typography.bodyMedium, color = secondary) }
            },
            modifier = modifier.padding(horizontal = spacing.large),
        )
    }
}

/**
 * [card] at the top and, under it, [saying] in the middle of the height left, scrolling where they do not
 * fit, as the card does at a large text size in a short window: a plain column gave the words no height
 * there, and could not scroll, so the top bar could not scroll away either.
 */
@Composable
private fun CardOverSpaceLeft(card: @Composable () -> Unit, saying: (@Composable () -> Unit)?, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Inside the scroll there is no height to share out, so the window's is taken from here.
        val height = constraints.maxHeight
        Layout(
            content = {
                Box { card() }
                Box { saying?.invoke() }
            },
            modifier = Modifier.verticalScroll(rememberScrollState()),
        ) { (top, words), limits ->
            val width = limits.maxWidth
            val placedCard = top.measure(Constraints(minWidth = width, maxWidth = width))
            val placedWords = words.measure(Constraints(maxWidth = width))
            val wordsTop = placedCard.height + ((height - placedCard.height - placedWords.height) / 2).coerceAtLeast(0)
            layout(width, maxOf(height, wordsTop + placedWords.height)) {
                placedCard.place(0, 0)
                placedWords.place((width - placedWords.width) / 2, wordsTop)
            }
        }
    }
}

/**
 * The picker's top app bar. Where "Choose a sensor" does not fit whole, as in a window 229 dp wide,
 * "Sensors" stands in for it, heard as the whole title (decision `0135`).
 */
@Composable
fun PickerTopBar(onBack: () -> Unit, scrollBehavior: TopAppBarScrollBehavior? = null) {
    ScreenTopBar(
        title = stringResource(R.string.picker_title),
        onBack = onBack,
        shortTitle = stringResource(R.string.picker_title_short),
        scrollBehavior = scrollBehavior,
    )
}

/**
 * A sensor in range, as a recording's row is laid out on Main: its name as the title, the icon,
 * then the model small and the id, as "⦿ H10 A1B2C3D4", heard as the whole name, since choosing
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
