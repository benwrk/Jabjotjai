package com.benwrk.jabjotjai.ui.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which of a chart row's labels is drawn where the row is narrow (see [labelThatFits]). */
class RowLabelTest {

    /** A row's label is drawn whole if it fits at its smallest, and otherwise its first shorter form that does. */
    @Test
    fun theFirstLabelThatFitsIsDrawn() {
        val labels = listOf("ECG · ×0.25 · 2.5 mm/mV · 25 mm/s · auto", "ECG · 2.5 mm/mV · 25 mm/s · auto", "ECG · 2.5 mm/mV · 25 mm/s")

        // Each character 7 wide, as a monospaced label is.
        fun width(label: String) = label.length * 7
        assertEquals(labels[0], labelThatFits(labels, room = 280, width = ::width))
        assertEquals(labels[1], labelThatFits(labels, room = 279, width = ::width))
        assertEquals(labels[1], labelThatFits(labels, room = 224, width = ::width))
        assertEquals(labels[2], labelThatFits(labels, room = 223, width = ::width))
        // Where none fits, the shortest, cut at the row's end.
        assertEquals(labels[2], labelThatFits(labels, room = 100, width = ::width))
        assertEquals(labels[0], labelThatFits(labels.take(1), room = 100, width = ::width))
    }
}
