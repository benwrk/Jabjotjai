package com.benwrk.jabjotjai.monitor

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps [DisplaySettings] between runs. They describe only how the screen draws and sounds, never
 * what is recorded, so they live in shared preferences rather than in the raw file.
 *
 * One copy is shared by the whole process, because the beep ([BeatBeep]) and the capture service need
 * them as well as the screen. Call [init] before reading [settings].
 */
object DisplaySettingsStore {

    private const val FILE = "display"

    private val mutableSettings = MutableStateFlow(DisplaySettings())
    val settings: StateFlow<DisplaySettings> = mutableSettings.asStateFlow()

    /**
     * Where the settings are kept, once [init] has run. The preferences themselves are held rather
     * than a context, which is all they were needed for.
     */
    private var preferences: SharedPreferences? = null

    /** Loads the saved settings, once per process; later calls do nothing. */
    @Synchronized
    fun init(context: Context) {
        if (preferences != null) return
        val opened = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        preferences = opened
        mutableSettings.value = DisplaySettingsForm.read(opened.all)
    }

    @Synchronized
    fun update(change: (DisplaySettings) -> DisplaySettings) {
        val updated = change(mutableSettings.value)
        mutableSettings.value = updated
        preferences?.let { save(it, updated) }
    }

    private fun save(preferences: SharedPreferences, settings: DisplaySettings) {
        preferences.edit {
            // Once traces are kept, what an earlier version kept in their place is not read again.
            for (key in DisplaySettingsForm.KEPT_BEFORE_TRACES) remove(key)
            for ((key, value) in DisplaySettingsForm.write(settings)) {
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                    else -> error("no way to keep $key, a ${value::class}")
                }
            }
        }
    }
}

/**
 * The form [DisplaySettings] are kept in: one preference each, by name, apart from the chart's
 * traces, which are kept together as JSON (see [encodeChartTraces]). Pure, so the forms kept by
 * earlier versions can be tested as they were written.
 */
object DisplaySettingsForm {

    private const val CALIBRATION_PULSE = "calibration_pulse"
    private const val BEEP = "beep"
    private const val BEEP_IN_BACKGROUND = "beep_in_background"
    private const val BEEP_VOLUME = "beep_volume"
    private const val TIME_FROM_START = "time_from_start"
    private const val CHART_TRACES = "chart_traces"
    private const val CHART_UNDER_CUTOUT = "chart_under_cutout"
    private const val TREND_ROBUST_SCALE = "trend_robust_scale"
    private const val TREND_HIDE_NO_CONTACT = "trend_hide_no_contact"

    /** The longest RR an RR trace scales to, in ms, with 0 for none. */
    private const val RR_CEILING_MS = "rr_ceiling_ms"
    private const val KEEP_SCREEN_ON = "keep_screen_on"
    private const val DIM_WHEN_LOCKED = "dim_when_locked"
    private const val HOLD_ORIENTATION_WHEN_LOCKED = "hold_orientation_when_locked"
    private const val HIDE_HEART_RATE_ON_LOCK_SCREEN = "hide_heart_rate_on_lock_screen"

    /**
     * How many steps of a waveform's gain make a doubling on the ladders the traces' fixed steps are
     * places on ([ScaleLadder.STEPS_PER_DOUBLING]), as decision `0117` had it say. Written, never read:
     * a build from before steps of about √2, installed over this one, keeps traces of its own without
     * removing it, so it cannot say what they were kept by, and the traces say it themselves (see
     * [decodeChartTraces]). It is still written for the builds made between that decision and `0128`,
     * which read a step kept without it as a place on the ladders that only doubled.
     */
    private const val GAIN_STEPS_PER_DOUBLING = "gain_steps_per_doubling"

    // Kept by 0.8 and earlier in place of the traces, and read only to make traces of them.

    /** The one sweep speed of 0.4, which its rows were drawn at. */
    private const val SWEEP = "sweep"
    private const val ECG_AUTO = "ecg_auto"
    private const val ECG_GAIN = "ecg_gain_index"
    private const val ACC_AUTO = "acc_auto"
    private const val ACC_SCALE = "acc_scale_index"
    private const val CHART_ROWS = "chart_rows"

    /** What 0.8 and earlier kept in place of the traces. */
    val KEPT_BEFORE_TRACES = listOf(SWEEP, ECG_AUTO, ECG_GAIN, ACC_AUTO, ACC_SCALE, CHART_ROWS)

    /**
     * The settings [kept] holds, as shared preferences give them all at once, each value as the type
     * it was put as. Anything missing or no longer valid falls back to its default. Where no traces
     * are kept, they are made from what 0.8 and earlier kept in their place (see [RowsKeptBy08]). A fixed
     * gain kept as a place on the ladders of 0.12 and earlier, which only doubled, is read as the step of
     * today's at the same gain, so a gain kept as ×2 is still ×2, even where such a build was installed
     * over this one and kept it after this one had (see [decodeChartTraces]).
     */
    fun read(kept: Map<String, *>): DisplaySettings {
        val defaults = DisplaySettings()
        fun boolean(key: String, default: Boolean) = kept[key] as? Boolean ?: default
        return DisplaySettings(
            traces = when (val traces = kept[CHART_TRACES]) {
                null -> tracesKeptBefore(kept)
                else -> (traces as? String)?.let(::decodeChartTraces) ?: defaults.traces
            },
            calibrationPulse = boolean(CALIBRATION_PULSE, defaults.calibrationPulse),
            beep = boolean(BEEP, defaults.beep),
            beepInBackground = boolean(BEEP_IN_BACKGROUND, defaults.beepInBackground),
            beepVolume = (kept[BEEP_VOLUME] as? Float ?: defaults.beepVolume).coerceIn(0f, 1f),
            timeFromStart = boolean(TIME_FROM_START, defaults.timeFromStart),
            chartUnderCutout = boolean(CHART_UNDER_CUTOUT, defaults.chartUnderCutout),
            trendRobustScale = boolean(TREND_ROBUST_SCALE, defaults.trendRobustScale),
            trendHideNoContact = boolean(TREND_HIDE_NO_CONTACT, defaults.trendHideNoContact),
            rrCeilingMs = when (val ceiling = kept[RR_CEILING_MS] as? Int ?: defaults.rrCeilingMs ?: 0) {
                0 -> null
                in RR_CEILINGS_MS -> ceiling
                else -> defaults.rrCeilingMs
            },
            keepScreenOn = boolean(KEEP_SCREEN_ON, defaults.keepScreenOn),
            dimWhenLocked = boolean(DIM_WHEN_LOCKED, defaults.dimWhenLocked),
            holdOrientationWhenLocked = boolean(HOLD_ORIENTATION_WHEN_LOCKED, defaults.holdOrientationWhenLocked),
            hideHeartRateOnLockScreen = boolean(HIDE_HEART_RATE_ON_LOCK_SCREEN, defaults.hideHeartRateOnLockScreen),
        )
    }

    /**
     * What [read] reads [settings] back from: each preference by name, as the type it is put as, and
     * [GAIN_STEPS_PER_DOUBLING], which only earlier builds read.
     */
    fun write(settings: DisplaySettings): Map<String, Any> = mapOf(
        CALIBRATION_PULSE to settings.calibrationPulse,
        BEEP to settings.beep,
        BEEP_IN_BACKGROUND to settings.beepInBackground,
        BEEP_VOLUME to settings.beepVolume,
        TIME_FROM_START to settings.timeFromStart,
        CHART_TRACES to encodeChartTraces(settings.traces),
        GAIN_STEPS_PER_DOUBLING to ScaleLadder.STEPS_PER_DOUBLING,
        CHART_UNDER_CUTOUT to settings.chartUnderCutout,
        TREND_ROBUST_SCALE to settings.trendRobustScale,
        TREND_HIDE_NO_CONTACT to settings.trendHideNoContact,
        RR_CEILING_MS to (settings.rrCeilingMs ?: 0),
        KEEP_SCREEN_ON to settings.keepScreenOn,
        DIM_WHEN_LOCKED to settings.dimWhenLocked,
        HOLD_ORIENTATION_WHEN_LOCKED to settings.holdOrientationWhenLocked,
        HIDE_HEART_RATE_ON_LOCK_SCREEN to settings.hideHeartRateOnLockScreen,
    )

    /**
     * The traces that draw the chart as 0.8 and earlier drew it from what [kept] holds: its rows, or
     * where none were kept or they could not be read, the rows it then showed, with the one ECG gain
     * and one accelerometer scale each of their traces was drawn at.
     */
    private fun tracesKeptBefore(kept: Map<String, *>): List<ChartTrace> {
        val sweep = SweepSpeed.entries.firstOrNull { it.name == kept[SWEEP] } ?: SweepSpeed.MM_25
        val ecg = scaleKeptBefore(kept[ECG_AUTO], kept[ECG_GAIN], ScaleLadder.ECG)
        val acc = scaleKeptBefore(kept[ACC_AUTO], kept[ACC_SCALE], ScaleLadder.ACC)
        return (kept[CHART_ROWS] as? String)?.let { RowsKeptBy08.traces(it, sweep, ecg, acc) }
            ?: checkNotNull(RowsKeptBy08.traces(RowsKeptBy08.DEFAULT, sweep, ecg, acc)) { "the rows 0.8 showed by default cannot be read" }
    }

    /**
     * One signal's scale as 0.8 and earlier kept it: automatic unless [auto] is false, and then the step
     * of [ladder] at the gain of step [index] of the ladder 0.8 had, which only doubled.
     */
    private fun scaleKeptBefore(auto: Any?, index: Any?, ladder: ScaleLadder): TraceScale {
        if (auto as? Boolean != false) return TraceScale.Auto
        return TraceScale.Step((index as? Int)?.let(::stepOnDoublingLadder)?.takeIf { it in 0 until ladder.size } ?: ladder.standardIndex)
    }
}
