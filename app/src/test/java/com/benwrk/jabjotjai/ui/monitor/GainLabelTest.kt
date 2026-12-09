package com.benwrk.jabjotjai.ui.monitor

import com.benwrk.jabjotjai.monitor.ScaleLadder
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What a waveform's label and the cog menu's gain say of each step (decision `0117`): the ECG's as a
 * multiple of 10 mm/mV and in mm/mV, the accelerometer's in mm/g, each as the step drawn.
 */
class GainLabelTest {

    @Test
    fun everyStepIsWrittenAsTheGainItDraws() {
        val ecg = 0 until ScaleLadder.ECG.size
        assertEquals(listOf("0.25", "0.35", "0.5", "0.71", "1", "1.4", "2", "2.8", "4"), ecg.map { plainNumber(ecgMultiple(it)) })
        assertEquals(listOf("2.5", "3.5", "5", "7.1", "10", "14", "20", "28", "40"), ecg.map { plainNumber(ScaleLadder.ECG.mmPerUnit(it)) })
        assertEquals(
            listOf("1.25", "1.8", "2.5", "3.5", "5", "7.1", "10", "14", "20", "28", "40"),
            (0 until ScaleLadder.ACC.size).map { plainNumber(ScaleLadder.ACC.mmPerUnit(it)) },
        )
    }
}
