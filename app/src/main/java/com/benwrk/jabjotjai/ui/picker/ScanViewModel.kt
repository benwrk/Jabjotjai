package com.benwrk.jabjotjai.ui.picker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.benwrk.jabjotjai.capture.sensorApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

/** A sensor seen in a scan, with the Bluetooth address it was advertising from. */
data class FoundSensor(val id: String, val name: String, val address: String, val rssiDbm: Int)

/** Scans for H10 sensors for a while and lists those it hears ([HeardSensors]), strongest signal first. */
class ScanViewModel(application: Application) : AndroidViewModel(application) {

    private val mutableFound = MutableStateFlow<List<FoundSensor>>(emptyList())
    val found: StateFlow<List<FoundSensor>> = mutableFound.asStateFlow()

    private val mutableScanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = mutableScanning.asStateFlow()

    private val mutableError = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = mutableError.asStateFlow()

    /** The picker's last scan, running or done; null while the picker is closed. */
    private var job: Job? = null

    /**
     * Scans as the picker opens. Called again while it is open, as when the device is turned and the
     * activity is recreated, it leaves the scan and what it has found as they are.
     */
    fun open() {
        if (job == null) scan()
    }

    fun scan() {
        job?.cancel()
        mutableFound.value = emptyList()
        mutableError.value = null
        job = viewModelScope.launch {
            mutableScanning.value = true
            try {
                val heard = HeardSensors()
                withTimeoutOrNull(SCAN_MS.milliseconds) {
                    getApplication<Application>().sensorApi.searchForDevice().collect { info ->
                        if (!info.name.contains(H10_NAME)) return@collect
                        val sensor = FoundSensor(id = info.deviceId, name = info.name, address = info.address, rssiDbm = info.rssi)
                        mutableFound.value = heard.report(sensor)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableError.value = e.message ?: e.toString()
            } finally {
                mutableScanning.value = false
            }
        }
    }

    /** Ends the scan as the picker closes, rather than letting it run on until it times out. */
    fun close() {
        job?.cancel()
        job = null
    }

    override fun onCleared() = close()

    private companion object {
        const val SCAN_MS = 30_000L

        /**
         * H10s advertise as "Polar H10 <device id>", as the test sensor did in every scan (the header's
         * `sensor.name` in each reference recording, 2026-11-27 to 2026-11-30). Polar's documentation
         * does not say (polar-ble-sdk `documentation/products/PolarH10.md`, read 2026-12-01).
         */
        const val H10_NAME = "H10"
    }
}
