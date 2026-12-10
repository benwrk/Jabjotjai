package com.benwrk.jabjotjai.monitor

/** The speeds a monitor conventionally draws a waveform at, sweeping or scrolling, in millimetres of screen per second. */
enum class SweepSpeed(val mmPerSecond: Float) {
    MM_6_25(6.25f),
    MM_12_5(12.5f),
    MM_25(25f),
    MM_50(50f),
}

/**
 * The scale steps one band offers, smallest first, each in millimetres of screen per display unit
 * (a millivolt or a g). Samples arrive in thousandths of that unit: microvolts or milli-g.
 *
 * @param standardIndex the step a fixed scale starts at
 * @param minSpanSamples the smallest stretch auto scaling will fill the band with, so a flat
 *   trace is not blown up until its noise fills the screen
 */
class ScaleLadder(
    private val mmPerUnit: FloatArray,
    val standardIndex: Int,
    val minSpanSamples: Int,
) {
    val size: Int get() = mmPerUnit.size

    fun mmPerUnit(index: Int): Float = mmPerUnit[index]

    fun mmPerSample(index: Int): Float = mmPerUnit[index] / SAMPLES_PER_UNIT

    /** The largest step at which [spanSamples] takes at most [limitMm], or the smallest step if none does. */
    fun largestFitting(spanSamples: Int, limitMm: Float): Int {
        for (i in mmPerUnit.indices.reversed()) {
            if (spanSamples * mmPerSample(i) <= limitMm) return i
        }
        return 0
    }

    companion object {
        /** Microvolts per millivolt, and milli-g per g. */
        const val SAMPLES_PER_UNIT: Float = 1_000f

        /**
         * How many steps of a ladder make a doubling: each step is about √2 times the one below it, so
         * every other step doubles (decision `0117`). The ladders of 0.12 and earlier only doubled, so
         * their steps are every other one of these, and a trace that kept a step by its place on those
         * says so by having no baseline (see [decodeChartTraces], decision `0128`).
         */
        const val STEPS_PER_DOUBLING = 2

        /**
         * ECG gain from ×0.25 to ×4 of the conventional 10 mm/mV, in steps of about √2: ×0.25, ×0.35,
         * ×0.5, ×0.71, ×1, ×1.4, ×2, ×2.8 and ×4. A step between two doublings is √2 times the one
         * below, rounded to two figures, so the label states the gain drawn exactly. Samples are
         * microvolts.
         */
        val ECG = ScaleLadder(floatArrayOf(2.5f, 3.5f, 5f, 7.1f, 10f, 14f, 20f, 28f, 40f), standardIndex = 4, minSpanSamples = 500)

        /**
         * Accelerometer scale, in millimetres per g, in steps of about √2 as [ECG]'s. The smallest step
         * fits the sensor's whole ±8 g range in a band about 20 mm tall. Samples are milli-g.
         */
        val ACC = ScaleLadder(
            floatArrayOf(1.25f, 1.8f, 2.5f, 3.5f, 5f, 7.1f, 10f, 14f, 20f, 28f, 40f),
            standardIndex = 4,
            minSpanSamples = 100,
        )
    }
}

/**
 * How the monitor draws and sounds, as the user set it.
 *
 * @param traces the chart's traces, top to bottom, each with its own scale (see [ChartTrace])
 * @param calibrationPulse each ECG trace shows a 1 mV pulse on its first row
 * @param beep a beep at each beat while the monitor is on screen: off is muted
 * @param beepVolume the beep's own level, from 0 to 1, under the media volume; see [beepGain]
 * @param beepInBackground with [beep], keep beeping while the monitor is not on screen as well
 * @param timeFromStart the timeline's time counts from the recording's start rather than back from live
 * @param chartUnderCutout the monitor uses the space around the camera cut-out: it reaches every edge of the
 *   screen, the bar at its top laid out either side of the camera, and its traces pass behind the camera,
 *   with no text or target under it (decision `0134`); its name and its stored key are from when it was the
 *   chart's alone
 * @param trendRobustScale RR traces scale to their usual values, leaving out a stray interval such as a
 *   missed beat's (see [TrendFilter.robust]); heart rate always fits every value (decision `0027`)
 * @param trendHideNoContact heart-rate and RR traces leave out values sent without skin contact
 * @param rrCeilingMs RR traces count no longer interval than this towards their scale; null for no limit
 * @param keepScreenOn the screen stays on while the monitor shows, rather than going off at the
 *   device's own screen timeout
 * @param dimWhenLocked the screen is turned down while the monitor is locked
 * @param holdOrientationWhenLocked the screen keeps its orientation while the monitor is locked,
 *   however the device is turned
 * @param hideHeartRateOnLockScreen on the device's lock screen the notification says only that a
 *   recording is running, and for how long
 */
data class DisplaySettings(
    val traces: List<ChartTrace> = DEFAULT_CHART_TRACES,
    val calibrationPulse: Boolean = true,
    val beep: Boolean = false,
    val beepInBackground: Boolean = false,
    val beepVolume: Float = 1f,
    val timeFromStart: Boolean = false,
    val chartUnderCutout: Boolean = false,
    val trendRobustScale: Boolean = true,
    val trendHideNoContact: Boolean = true,
    val rrCeilingMs: Int? = DEFAULT_RR_CEILING_MS,
    val keepScreenOn: Boolean = true,
    val dimWhenLocked: Boolean = false,
    val holdOrientationWhenLocked: Boolean = true,
    val hideHeartRateOnLockScreen: Boolean = false,
)

/** Where a band's middle line sits, in sample units, and which step of its ladder it draws at. */
data class BandScale(val index: Int, val centre: Int)

/**
 * The gain the beep is played at: the square of [DisplaySettings.beepVolume], so the slider's lower
 * half is not nearly as loud as its top, as a straight line from 0 to 1 would be. The device's media
 * volume applies on top.
 */
val DisplaySettings.beepGain: Float get() = beepVolume * beepVolume

/**
 * These settings with the beep on, or muted, as the monitor's speaker and the notification's Mute beep
 * and Unmute beep set it (decision `0097`): unmuting a volume left near nothing, below
 * [MIN_UNMUTED_VOLUME], brings it back to full, so that the beep is heard.
 */
fun DisplaySettings.withBeep(on: Boolean): DisplaySettings =
    if (on) copy(beep = true, beepVolume = if (beepVolume < MIN_UNMUTED_VOLUME) 1f else beepVolume) else copy(beep = false)

/** The least volume unmuting keeps: one below it is taken back to full. */
const val MIN_UNMUTED_VOLUME = 0.1f

/** The longest RR interval an RR trace counts towards its scale, unless set otherwise: 30 a minute. */
const val DEFAULT_RR_CEILING_MS = 2_000

/** The longest RR intervals the display settings offer, besides none. */
val RR_CEILINGS_MS = listOf(1_500, 2_000, 3_000)

/**
 * How the heart-rate traces treat values that would mislead them. Every value with skin contact sets
 * the scale, however [DisplaySettings.trendRobustScale] is set: none of the 36,786 heart rates the
 * sensor sent over a night asleep and a treadmill run strayed from its neighbours, so leaving any out
 * only flattened real ones (decision `0027`). Heart rate has no ceiling.
 */
val DisplaySettings.heartRateFilter: TrendFilter get() = TrendFilter(robust = false, hideNoContact = trendHideNoContact)

/** How the RR traces treat values that would mislead them. */
val DisplaySettings.rrFilter: TrendFilter get() = TrendFilter(trendRobustScale, trendHideNoContact, rrCeilingMs)
