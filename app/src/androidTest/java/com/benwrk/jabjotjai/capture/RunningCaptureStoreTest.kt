package com.benwrk.jabjotjai.capture

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A recording that an update interrupts is resumed only if the new version can read what the old one
 * remembered. These write it as released versions did, under their own keys: what
 * [RunningCaptureStore] writes it reads back, whatever its keys are renamed to. Versions 0.3 to 0.11
 * wrote the same five keys to the `capture` preferences, and 0.12 added the process's id (each
 * version's tag, read 2026-12-05).
 */
@RunWith(AndroidJUnit4::class)
class RunningCaptureStoreTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences("capture", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "raw/20261128T101112Z-0a1b.jsonl")

    @After
    fun forget() = preferences.edit(commit = true) { clear() }

    @Test
    fun whatVersions03To011RememberedIsRead() {
        preferences.edit(commit = true) { putAsVersions03To011() }
        assertEquals(remembered(pid = null), RunningCaptureStore.load(context))
    }

    @Test
    fun whatVersion012RememberedIsRead() {
        preferences.edit(commit = true) {
            putAsVersions03To011()
            putInt("pid", 4321)
        }
        assertEquals(remembered(pid = 4321), RunningCaptureStore.load(context))
    }

    private fun SharedPreferences.Editor.putAsVersions03To011() {
        putString("session", "20261128T101112Z-0a1b")
        putString("file", file.path)
        putString("sensor_id", "0FA4E001")
        putString("sensor_name", "Polar H10 0FA4E001")
        putString("sensor_address", "02:00:00:00:00:01")
    }

    private fun remembered(pid: Int?) = RunningCapture(
        segment = "20261128T101112Z-0a1b",
        file = file,
        sensorId = "0FA4E001",
        sensorName = "Polar H10 0FA4E001",
        sensorAddress = "02:00:00:00:00:01",
        pid = pid,
    )
}
