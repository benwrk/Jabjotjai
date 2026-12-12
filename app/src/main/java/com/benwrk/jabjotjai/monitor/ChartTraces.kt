package com.benwrk.jabjotjai.monitor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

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

    /** The steps heart rate and RR are drawn across a range in; null for a waveform, which has a [ladder]. */
    val rangeSteps: RangeSteps?
        get() = when (this) {
            HR -> RangeSteps.HR
            RR -> RangeSteps.RR
            ECG, ACC, ACC_X, ACC_Y, ACC_Z -> null
        }
}

/**
 * How a heart-rate or RR trace's range is set, in the unit it is drawn in, bpm or ms: an automatic
 * range is rounded out to multiples of [step] and is at least [minRange] tall (see [trendRange]); a
 * fixed one has its low and high set in steps of [step], from 0 to [highest].
 *
 * @param initial the fixed range offered when there is no automatic one to start from
 */
class RangeSteps(val step: Int, val minRange: Int, val highest: Int, val initial: TraceScale.Range) {

    /** Whether [range] is one the cog menu can set. */
    fun allows(range: TraceScale.Range): Boolean =
        range.low >= 0 && range.low < range.high && range.high <= highest && range.low % step == 0 && range.high % step == 0

    /** A fixed range from [low] to [high], rounded out to steps and kept within 0 and [highest]. */
    fun fixed(low: Int, high: Int): TraceScale.Range {
        val bottom = (Math.floorDiv(low, step) * step).coerceIn(0, highest - step)
        val top = (-Math.floorDiv(-high, step) * step).coerceIn(bottom + step, highest)
        return TraceScale.Range(bottom, top)
    }

    companion object {
        /** Heart rate, in bpm. */
        val HR = RangeSteps(step = 10, minRange = 40, highest = 300, initial = TraceScale.Range(40, 180))

        /** RR intervals, in ms, up to the longest RR an automatic range can be set to count (see [RR_CEILINGS_MS]). */
        val RR = RangeSteps(step = 100, minRange = 400, highest = 3_000, initial = TraceScale.Range(400, 1_600))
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
    val ms: Long get() = minutes * 60_000L
}

/**
 * How a trace moves: sweeping, as a bedside monitor draws, over what it drew before with a moving
 * cursor; or scrolling, with the newest moment at its right edge (see [TraceStrip]).
 */
enum class TraceDisplay { SWEEP, SCROLL }

/**
 * Where a waveform's band sits at a fixed gain (decision `0117`). An automatic gain always follows the
 * trace, as [FOLLOWS] does.
 */
enum class Baseline {
    /**
     * The band follows the trace's own level, as an automatic gain moves it: only once the trace has
     * drifted past [AutoScale.RECENTRE_FRACTION] of its row, so it stays still at rest. An accelerometer
     * axis, which carries gravity, stays on its row.
     */
    FOLLOWS,

    /** The band's middle line is zero, so the trace's level can be read against it. */
    ZERO,
}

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

    /** Heart rate or RR drawn from [low] at the bottom to [high] at the top, in bpm or ms (see [RangeSteps]). */
    @Serializable
    @SerialName("range")
    data class Range(val low: Int, val high: Int) : TraceScale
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
 * @param baseline where a waveform's band sits while its gain is fixed; kept while it is automatic, and
 *   for heart rate and RR, which do not use it, the same way as [speed]. A trace kept before there was
 *   this choice reads as following, the default, though its band was then fixed at zero: following is
 *   what keeps an accelerometer axis, which carries gravity, on its row, where zero left it far off
 *   (decision `0117`). Kept, it also says that [scale]'s step is a place on today's ladders, so it is
 *   written in every trace for as long as a step is kept by its place (see [BASELINE]).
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
    val baseline: Baseline = Baseline.FOLLOWS,
) {
    /** Whether its band follows the trace: always with an automatic gain, and with a fixed one unless set at zero. */
    val bandFollowsTrace: Boolean get() = scale == TraceScale.Auto || baseline == Baseline.FOLLOWS

    /** Whether every setting is one the cog menu can set. */
    val isValid: Boolean
        get() = rows in 1..MAX_TRACE_ROWS && height in 1..MAX_ROW_HEIGHT && when (scale) {
            TraceScale.Auto -> true
            is TraceScale.Step -> signal.ladder?.let { scale.index in 0 until it.size } ?: false
            is TraceScale.Range -> signal.rangeSteps?.allows(scale) ?: false
        }

    /**
     * This trace showing [signal] instead, scaled automatically, since a step or a range of one
     * signal means something else on another; everything else stays.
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
 * How much waveform a chart needs read: [keepNs], what its traces would show at the slowest speed,
 * which the models keep, so a trace slowed down fills at once; and [shownNs], what they show at the
 * speeds they are at, which is all that each step of a drag reads, and what opening the monitor shows
 * before the rest has been read.
 */
data class ChartHistory(val keepNs: Long, val shownNs: Long) {

    /** How much of the end of a segment's file holds [keepNs]. */
    val keepBytes: Long get() = keepNs / 1_000_000_000L * MOST_BYTES_PER_SECOND

    /** How much of the end of a segment's file holds [shownNs]. */
    val shownBytes: Long get() = shownNs / 1_000_000_000L * MOST_BYTES_PER_SECOND

    companion object {
        /** More than a segment's file takes: the reference recordings take up to 10.5 kB a second. */
        const val MOST_BYTES_PER_SECOND = 12_000L

        /**
         * Read however little the traces show, since the vitals and where a band sits are read from it
         * too: the last [AutoScale.LOOKBACK_NS] a band follows while the timeline is dragged, with a
         * second to spare for when frames arrive. The step needs no more: it stays as it was while the
         * finger is down, and fits what the screen shows once it is lifted (decision `0118`), which the
         * read the player then makes holds.
         */
        const val LEAST_SHOWN_NS = AutoScale.LOOKBACK_NS + AutoScale.BIN_NS

        /**
         * What [traces] need: a sweep of [MonitorModel.DEFAULT_KEEP_NS] for each row of the waveform
         * trace of the most rows, and less in proportion at a faster speed. Heart-rate and RR traces
         * draw on the recording's whole history instead.
         */
        fun of(traces: List<ChartTrace>): ChartHistory {
            val waveforms = traces.filter { !it.signal.trend }
            val slowest = SweepSpeed.entries.minOf { it.mmPerSecond }
            val shownNs = waveforms.maxOfOrNull { (MonitorModel.DEFAULT_KEEP_NS * it.rows * (slowest / it.speed.mmPerSecond).toDouble()).toLong() } ?: 0L
            return ChartHistory(
                keepNs = MonitorModel.DEFAULT_KEEP_NS * (waveforms.maxOfOrNull { it.rows } ?: 1),
                shownNs = maxOf(shownNs, LEAST_SHOWN_NS),
            )
        }
    }
}

/**
 * The traces a fresh install shows, and Restore defaults brings back: two rows of ECG as one sweep at
 * 25 mm/s, then heart rate and RR at 15 minutes a row, sweeping (`docs/spec.md` `chart-defaults`).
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
 * `[{"signal":"ECG","rows":2,"height":1,"display":"SWEEP","speed":"MM_25","span":"MIN_15","scale":{"type":"auto"},"baseline":"FOLLOWS"}]`.
 */
fun encodeChartTraces(traces: List<ChartTrace>): String = tracesJson.encodeToString(ListSerializer(ChartTrace.serializer()), traces)

/**
 * The name [ChartTrace.baseline] is kept under, which also says which ladder a trace's fixed step is a
 * place on (decision `0128`). Every release with steps of about √2 writes it in every trace, since the
 * defaults are written too, and no release before them knows it: 0.9 to 0.12 read traces with
 * `ignoreUnknownKeys` as [tracesJson] does, passing it over, and keep them again from their own
 * [ChartTrace], which has no field for it. So a trace kept with it was kept by a release with these
 * ladders, and one kept without it by a release whose ladders only doubled, whatever else the settings
 * hold. The one build between them, which had the new ladders but did not yet write this, reads wrongly.
 */
private const val BASELINE = "baseline"

/**
 * The traces [text] keeps, or null if it is not a list [encodeChartTraces] would write: not JSON of
 * traces, empty, holding a setting the cog menu cannot set, or more than [MAX_CHART_ROWS] rows. A fixed
 * step of a trace kept without a baseline is read as its place on the ladders of 0.12 and earlier, which
 * only doubled, and becomes the step of today's ladder at the same gain (see [BASELINE] and
 * [stepOnDoublingLadder]).
 */
fun decodeChartTraces(text: String): List<ChartTrace>? {
    val traces = try {
        tracesJson.parseToJsonElement(text).jsonArray.map { kept ->
            val trace = tracesJson.decodeFromJsonElement(ChartTrace.serializer(), kept)
            val step = trace.scale as? TraceScale.Step
            if (step == null || BASELINE in kept.jsonObject) trace else trace.copy(scale = TraceScale.Step(stepOnDoublingLadder(step.index)))
        }
    } catch (e: IllegalArgumentException) {
        // kotlinx.serialization's SerializationException, which a malformed text or an unknown name throws,
        // is one, as is what jsonArray throws for text that is not a list.
        return null
    }
    return traces.takeIf { it.isNotEmpty() && it.all(ChartTrace::isValid) && chartRows(it) <= MAX_CHART_ROWS }
}

/**
 * The step of today's ladders at the gain kept as step [index] of the ladders of 0.12 and earlier,
 * which only doubled: those are every other step of today's (see [ScaleLadder.STEPS_PER_DOUBLING]), so a
 * gain kept as ×2, step 3 of five, is step 6 of nine.
 */
fun stepOnDoublingLadder(index: Int): Int = index * ScaleLadder.STEPS_PER_DOUBLING

/** Where a heart-rate or RR trace draws each moment when the playhead is at [nowNs]: [span] across each row. */
fun ChartTrace.trendStrip(nowNs: Long): TraceStrip = TraceStrip(nowNs, span.ns, rows, display)

/**
 * The range a heart-rate or RR trace is drawn across from [trends] when the playhead is at [nowNs]:
 * its fixed range, or one fitted to the values [filter] counts in what its strip shows. With [hold],
 * the scale it drew at last is kept while those values still fit it (see [heldTrendScale]), and the
 * values are looked at again only once they may have changed (see [TrendScaleHold.rangeFor]);
 * without, it is worked out afresh. Null while it is automatic and there is nothing to fit it to.
 */
fun ChartTrace.trendRangeAt(trends: List<TrendSnapshot>, nowNs: Long, filter: TrendFilter, hold: TrendScaleHold? = null): Pair<Int, Int>? {
    (scale as? TraceScale.Range)?.let { return it.low to it.high }
    val steps = signal.rangeSteps ?: return null
    val fromNs = trendStrip(nowNs).fromNs
    if (hold == null) return trendRange(trends, fromNs, nowNs, steps.step, steps.minRange, filter)
    return hold.rangeFor(trends, fromNs, nowNs, filter, steps.step, steps.minRange)
}
