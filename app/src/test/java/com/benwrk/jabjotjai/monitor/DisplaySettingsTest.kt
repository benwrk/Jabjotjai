package com.benwrk.jabjotjai.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DisplaySettingsTest {

    /**
     * What a fresh install has and what "Restore defaults" brings back, each as `docs/spec.md` sets
     * it, so that changing one is a decision with a test to change rather than a slip.
     */
    @Test
    fun theDefaultsAreTheOnesTheSpecSets() {
        val defaults = DisplaySettings()
        assertEquals(DEFAULT_CHART_TRACES, defaults.traces)
        assertEquals(true, defaults.calibrationPulse)
        assertEquals(false, defaults.beep)
        assertEquals(false, defaults.beepInBackground)
        assertEquals(1f, defaults.beepVolume)
        assertEquals(false, defaults.timeFromStart)
        assertEquals(false, defaults.chartUnderCutout)
        assertEquals(true, defaults.trendRobustScale)
        assertEquals(true, defaults.trendHideNoContact)
        assertEquals(2_000, defaults.rrCeilingMs)
        assertEquals(true, defaults.keepScreenOn)
        assertEquals(false, defaults.dimWhenLocked)
        assertEquals(true, defaults.holdOrientationWhenLocked)
        assertEquals(false, defaults.hideHeartRateOnLockScreen)
    }

    @Test
    fun nothingKeptReadsAsAFreshInstall() {
        assertEquals(DisplaySettings(), DisplaySettingsForm.read(emptyMap<String, Any>()))
    }

    /**
     * Settings restored from a backup that another version of the app made may hold a setting as a type
     * this one does not put it as, or a value it no longer offers. Each falls back to its default rather
     * than failing to read, which would keep the app from starting (decision `0088`).
     */
    @Test
    fun aSettingOfAnotherTypeOrAValueNoLongerOfferedReadsAsItsDefault() {
        val kept = mapOf(
            "chart_traces" to 7,
            "beep" to "yes",
            "beep_volume" to 2,
            "rr_ceiling_ms" to 1_234,
            "keep_screen_on" to 1,
            "hide_heart_rate_on_lock_screen" to "true",
        )
        assertEquals(DisplaySettings(), DisplaySettingsForm.read(kept))
        // Traces of a signal this version does not know.
        assertEquals(DEFAULT_CHART_TRACES, DisplaySettingsForm.read(mapOf("chart_traces" to """[{"signal":"PPG"}]""")).traces)
    }

    @Test
    fun settingsAreKeptAndReadBack() {
        val settings = DisplaySettings(
            traces = listOf(
                ChartTrace(TraceSignal.ACC_Y, rows = 3, height = 2, TraceDisplay.SCROLL, SweepSpeed.MM_50, scale = TraceScale.Step(3)),
                ChartTrace(TraceSignal.RR, height = 4, span = TrendSpan.MIN_30, scale = TraceScale.Range(300, 2_500)),
            ),
            calibrationPulse = false,
            beep = true,
            beepInBackground = true,
            beepVolume = 0.25f,
            timeFromStart = true,
            chartUnderCutout = true,
            trendRobustScale = false,
            trendHideNoContact = false,
            rrCeilingMs = null,
            keepScreenOn = false,
            dimWhenLocked = true,
            holdOrientationWhenLocked = false,
            hideHeartRateOnLockScreen = true,
        )
        val kept = DisplaySettingsForm.write(settings)
        assertEquals(settings, DisplaySettingsForm.read(kept))
        // What 0.8 kept in place of the traces is not written again, so it cannot be read again.
        for (key in DisplaySettingsForm.KEPT_BEFORE_TRACES) assertFalse(key, key in kept)
    }

    /**
     * Exactly what 0.8 kept, types included, with a layout of every kind it had: a cascade, a joined
     * graph, a separate row of the signal above, a fixed ECG gain and an automatic accelerometer scale.
     * Set in 0.8.0's cog menu on an emulator and read back from its `shared_prefs/display.xml`,
     * 2026-11-30.
     */
    private val keptBy08: Map<String, Any> = mapOf(
        "sweep" to "MM_25",
        "beep" to false,
        "acc_scale_index" to 2,
        "trend_robust_scale" to true,
        "rr_ceiling_ms" to 2000,
        "beep_in_background" to false,
        "chart_under_cutout" to false,
        "ecg_auto" to false,
        "beep_volume" to 1.0f,
        "time_from_start" to false,
        "calibration_pulse" to true,
        "chart_rows" to "ECG@MM_12_5,>ECG@MM_25,ACC@MM_25,+ACC@MM_25,HR@MIN_5~SCROLL,HR@MIN_1~SWEEP",
        "ecg_gain_index" to 3,
        "dim_when_locked" to false,
        "trend_hide_no_contact" to true,
        "acc_auto" to true,
    )

    @Test
    fun theLayout08KeptBecomesTracesThatDrawTheSame() {
        assertEquals(
            DisplaySettings(
                traces = listOf(
                    // The two cascaded ECG rows at the speed of the first, with ECG's one gain, ×2, step 3 of the five 0.8 had.
                    ChartTrace(TraceSignal.ECG, rows = 2, speed = SweepSpeed.MM_12_5, scale = TraceScale.Step(6)),
                    // The two accelerometer rows joined into one graph twice as tall as one row.
                    ChartTrace(TraceSignal.ACC, height = 2, speed = SweepSpeed.MM_25, scale = TraceScale.Auto),
                    ChartTrace(TraceSignal.HR, display = TraceDisplay.SCROLL, span = TrendSpan.MIN_5),
                    // A separate row of the signal above, a trace of its own.
                    ChartTrace(TraceSignal.HR, display = TraceDisplay.SWEEP, span = TrendSpan.MIN_1),
                ),
            ),
            DisplaySettingsForm.read(keptBy08),
        )
    }

    @Test
    fun settingsKeptBeforeThereWereRowsGetTheRows08ShowedWithTheGainKept() {
        // What 0.3 kept: no rows, so 0.4 to 0.8 showed their default rows, at the gains kept.
        val keptBy03 = mapOf(
            "sweep" to "MM_12_5",
            "ecg_auto" to false,
            "ecg_gain_index" to 1,
            "acc_auto" to true,
            "acc_scale_index" to 2,
            "calibration_pulse" to false,
        )
        assertEquals(
            DisplaySettings(
                traces = listOf(
                    ChartTrace(TraceSignal.ECG, rows = 2, speed = SweepSpeed.MM_25, scale = TraceScale.Step(2)),
                    ChartTrace(TraceSignal.HR, span = TrendSpan.MIN_15),
                    ChartTrace(TraceSignal.RR, span = TrendSpan.MIN_15),
                ),
                calibrationPulse = false,
            ),
            DisplaySettingsForm.read(keptBy03),
        )
    }

    @Test
    fun rowsKeptBy04AreReadAtTheOneSpeedItKept() {
        val keptBy04 = mapOf("sweep" to "MM_6_25", "chart_rows" to "ECG,ECG,+ECG,ACC_Z")
        assertEquals(
            listOf(ChartTrace(TraceSignal.ECG, rows = 2, height = 2, speed = SweepSpeed.MM_6_25), ChartTrace(TraceSignal.ACC_Z, speed = SweepSpeed.MM_6_25)),
            DisplaySettingsForm.read(keptBy04).traces,
        )
    }

    @Test
    fun rows08CouldNotReadBecomeTheTracesItShowedInstead() {
        val kept = mapOf("chart_rows" to "ECG@MM_25,PPG@MM_25", "ecg_auto" to false, "ecg_gain_index" to 4)
        assertEquals(
            listOf(ChartTrace(TraceSignal.ECG, rows = 2, scale = TraceScale.Step(8))) + DEFAULT_CHART_TRACES.drop(1),
            DisplaySettingsForm.read(kept).traces,
        )
    }

    @Test
    fun keptTracesAreReadInPlaceOfAnythingKeptBefore() {
        val traces = listOf(ChartTrace(TraceSignal.RR, rows = 4))
        assertEquals(traces, DisplaySettingsForm.read(keptBy08 + ("chart_traces" to encodeChartTraces(traces))).traces)
        // Traces kept that cannot be read are not made up from what was kept before them.
        assertEquals(DEFAULT_CHART_TRACES, DisplaySettingsForm.read(keptBy08 + ("chart_traces" to "[]")).traces)
    }

    /**
     * Traces as 0.12 kept them: a fixed step was its place on ladders that only doubled, here ECG at
     * ×2, step 3 of 2.5 to 40 mm/mV, and the Z axis at 40 mm/g, step 5 of 1.25 to 40, with nothing to
     * say which ladder. With steps of about √2 between those, each is the same gain at twice its place
     * (decision `0117`), and a step kept since says it is a place on these.
     */
    @Test
    fun aGainKeptOnTheLaddersThatOnlyDoubledIsTheSameGainOnTheFinerOnes() {
        val keptBy012 = mapOf(
            "chart_traces" to
                """[{"signal":"ECG","rows":2,"height":1,"display":"SWEEP","speed":"MM_25","span":"MIN_15","scale":{"type":"step","index":3}},""" +
                """{"signal":"ACC_Z","rows":1,"height":1,"display":"SWEEP","speed":"MM_25","span":"MIN_15","scale":{"type":"step","index":5}},""" +
                """{"signal":"HR","rows":1,"height":1,"display":"SWEEP","speed":"MM_25","span":"MIN_15","scale":{"type":"range","low":40,"high":180}}]""",
        )
        val read = DisplaySettingsForm.read(keptBy012).traces
        assertEquals(listOf(TraceScale.Step(6), TraceScale.Step(10), TraceScale.Range(40, 180)), read.map { it.scale })
        assertEquals(20f, ScaleLadder.ECG.mmPerUnit((read[0].scale as TraceScale.Step).index))
        assertEquals(40f, ScaleLadder.ACC.mmPerUnit((read[1].scale as TraceScale.Step).index))

        // Kept again, and read back, it stays ×2, not ×4.
        val keptAgain = DisplaySettingsForm.write(DisplaySettingsForm.read(keptBy012))
        assertEquals(2, keptAgain["gain_steps_per_doubling"])
        assertEquals(read, DisplaySettingsForm.read(keptAgain).traces)
    }

    /**
     * Muting and unmuting, from the monitor's speaker or the notification (decision `0097`), keep the
     * volume, unless unmuting finds it near nothing, when the beep comes back at full; whatever the beep
     * was, each sets what it says.
     */
    @Test
    fun muteAndUnmuteSetWhatTheySayAndUnmutingNearNothingComesBackAtFull() {
        val quiet = DisplaySettings(beep = true, beepVolume = 0.4f, beepInBackground = true)
        assertEquals(quiet.copy(beep = false), quiet.withBeep(on = false))
        assertEquals(quiet.copy(beep = false), quiet.copy(beep = false).withBeep(on = false))
        assertEquals(quiet, quiet.copy(beep = false).withBeep(on = true))
        assertEquals(quiet, quiet.withBeep(on = true))
        assertEquals(quiet.copy(beepVolume = 1f), quiet.copy(beep = false, beepVolume = 0.05f).withBeep(on = true))
        assertEquals(
            "at the least kept",
            quiet.copy(beepVolume = MIN_UNMUTED_VOLUME),
            quiet.copy(beep = false, beepVolume = MIN_UNMUTED_VOLUME).withBeep(on = true),
        )
    }
}
