package com.benwrk.jabjotjai.monitor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** What a trace of the chart shows: a waveform, or, if [trend], a value plotted over minutes. */
enum class TraceSignal(val trend: Boolean = false) {
    ECG,

    /** The accelerometer, X, Y and Z together on one scale. */
    ACC,
    ACC_X,
    ACC_Y,
    ACC_Z,

    /** Heart rate as the sensor reported it. */
    HR(trend = true),

    /** Each RR interval the sensor reported. */
    RR(trend = true),
    ;

    /** The gain steps a waveform is drawn at; null for heart rate and RR, which are drawn across a range. */
    val ladder: ScaleLadder?
        get() = when (this) {
            ECG -> ScaleLadder.ECG
            ACC, ACC_X, ACC_Y, ACC_Z -> ScaleLadder.ACC
            HR, RR -> null
        }
}

/** The time across one row of a heart-rate or RR trace. */
enum class TrendSpan(val minutes: Int) {
    MIN_1(1),
    MIN_5(5),
    MIN_15(15),
    MIN_30(30),
    MIN_60(60),
    ;

    val ns: Long get() = minutes * 60_000_000_000L
}

/**
 * How a trace moves: sweeping, as a bedside monitor draws, over what it drew before with a moving
 * cursor; or scrolling, with the newest moment at its right edge (see [TraceStrip]).
 */
enum class TraceDisplay { SWEEP, SCROLL }

/**
 * How a trace is scaled. Kept as JSON, as an object whose `type` says which kind it is, such as
 * `{"type":"step","index":3}`.
 */
@Serializable
sealed interface TraceScale {

    /** Chosen from the trace itself, by [AutoScale] for a waveform and by [trendRange] for heart rate and RR. */
    @Serializable
    @SerialName("auto")
    data object Auto : TraceScale

    /** A waveform drawn at step [index] of its signal's [ScaleLadder]. */
    @Serializable
    @SerialName("step")
    data class Step(val index: Int) : TraceScale
}

/**
 * One trace of the chart, as the user set it (decision `0023`).
 *
 * @param rows how many rows it is folded across, top to bottom, as a bedside monitor cascades its
 *   ECG: one strip of time with one cursor, its label and calibration pulse on its first row
 * @param height each of its rows' share of the chart, against every other row's
 * @param speed how fast a waveform is drawn; also kept for heart rate and RR, which do not use it,
 *   so a trace changed to another signal and back has the speed it had
 * @param span the time across one row of heart rate or RR; kept for a waveform the same way
 * @param scale its own scale, never shared with another trace of its signal
 */
@Serializable
data class ChartTrace(
    val signal: TraceSignal,
    val rows: Int = 1,
    val height: Int = 1,
    val display: TraceDisplay = TraceDisplay.SWEEP,
    val speed: SweepSpeed = SweepSpeed.MM_25,
    val span: TrendSpan = TrendSpan.MIN_15,
    val scale: TraceScale = TraceScale.Auto,
) {
    /** Whether every setting is one the cog menu can set. */
    val isValid: Boolean
        get() = rows in 1..MAX_TRACE_ROWS && height in 1..MAX_ROW_HEIGHT && when (scale) {
            TraceScale.Auto -> true
            is TraceScale.Step -> signal.ladder?.let { scale.index in 0 until it.size } ?: false
        }

    /**
     * This trace showing [signal] instead, scaled automatically, since a step of one signal's ladder
     * means something else on another's; everything else stays.
     */
    fun showing(signal: TraceSignal): ChartTrace = if (signal == this.signal) this else copy(signal = signal, scale = TraceScale.Auto)
}

/** The most rows one trace is folded across. */
const val MAX_TRACE_ROWS = 5

/** The tallest share of the chart one row takes. */
const val MAX_ROW_HEIGHT = 4

/** The most rows the chart holds, across all its traces. */
const val MAX_CHART_ROWS = 10

/** How many rows [traces] take in all. */
fun chartRows(traces: List<ChartTrace>): Int = traces.sumOf { it.rows }

/**
 * The share of the chart's height each row of this trace takes, among [traces], the chart's every
 * trace: its height against the height of every row, so a trace of two rows at height 1 takes as
 * much of the chart as a trace of one row at height 2.
 */
fun ChartTrace.rowShare(traces: List<ChartTrace>): Float = height.toFloat() / traces.sumOf { it.rows * it.height }

/**
 * The most rows any waveform trace of [traces] folds its strip across, so the model can keep that
 * many sweeps; heart-rate and RR traces draw on the recording's whole history instead.
 */
fun mostWaveformRows(traces: List<ChartTrace>): Int = traces.filter { !it.signal.trend }.maxOfOrNull { it.rows } ?: 1

/**
 * The traces a fresh install shows, and Restore defaults brings back: two rows of ECG as one sweep at
 * 25 mm/s, then heart rate and RR at 15 minutes a row, sweeping (`docs/spec.md` 0.7 item 2).
 */
val DEFAULT_CHART_TRACES = listOf(
    ChartTrace(TraceSignal.ECG, rows = 2, speed = SweepSpeed.MM_25),
    ChartTrace(TraceSignal.HR, span = TrendSpan.MIN_15),
    ChartTrace(TraceSignal.RR, span = TrendSpan.MIN_15),
)

private val tracesJson = Json {
    classDiscriminator = "type"
    // Every setting is written, so a default changed later does not change a kept trace.
    encodeDefaults = true
    // A setting a later version adds is passed over.
    ignoreUnknownKeys = true
}

/**
 * The traces as kept in settings: a JSON array of them, top to bottom, such as
 * `[{"signal":"ECG","rows":2,"height":1,"display":"SWEEP","speed":"MM_25","span":"MIN_15","scale":{"type":"auto"}}]`.
 */
fun encodeChartTraces(traces: List<ChartTrace>): String = tracesJson.encodeToString(ListSerializer(ChartTrace.serializer()), traces)

/**
 * The traces [text] keeps, or null if it is not a list [encodeChartTraces] would write: not JSON of
 * traces, empty, holding a setting the cog menu cannot set, or more than [MAX_CHART_ROWS] rows.
 */
fun decodeChartTraces(text: String): List<ChartTrace>? {
    val traces = try {
        tracesJson.decodeFromString(ListSerializer(ChartTrace.serializer()), text)
    } catch (e: IllegalArgumentException) {
        // kotlinx.serialization's SerializationException, which a malformed text or an unknown name throws, is one.
        return null
    }
    return traces.takeIf { it.isNotEmpty() && it.all(ChartTrace::isValid) && chartRows(it) <= MAX_CHART_ROWS }
}

/** Where a heart-rate or RR trace draws each moment when the playhead is at [nowNs]: [span] across each row. */
fun ChartTrace.trendStrip(nowNs: Long): TraceStrip = TraceStrip(nowNs, span.ns, rows, display)
