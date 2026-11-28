package com.benwrk.jabjotjai.capture

import android.content.Context
import com.polar.sdk.api.PolarBleApi.PolarDeviceDataType
import com.polar.sdk.api.PolarBleApiCallbackProvider
import com.polar.sdk.api.model.PolarAccelerometerData
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarEcgData
import com.polar.sdk.api.model.PolarHrData
import com.polar.sdk.api.model.PolarSensorSetting
import kotlinx.coroutines.flow.Flow

/**
 * The calls the app makes to the sensor, with the Polar SDK's own names and types, so that a test
 * can put a fake sensor where the SDK would be (decision `0021`). The SDK's `PolarBleApi` cannot be
 * stood in for itself: in SDK 9.0.0 it is an abstract class with up to 156 abstract members, of
 * which the app uses these eight. [PolarSensorApi] passes each to the SDK.
 */
interface SensorApi {
    fun setApiCallback(callback: PolarBleApiCallbackProvider)

    fun connectToDevice(identifier: String)

    fun disconnectFromDevice(identifier: String)

    suspend fun requestStreamSettings(identifier: String, feature: PolarDeviceDataType): PolarSensorSetting

    fun startEcgStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarEcgData>

    fun startAccStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarAccelerometerData>

    fun startHrStreaming(identifier: String): Flow<PolarHrData>

    fun searchForDevice(): Flow<PolarDeviceInfo>
}

/** What supplies the app's [SensorApi]: the app's `Application`, or in a test one standing in for it. */
interface SensorApiProvider {
    val sensorApi: SensorApi
}

/** The [SensorApi] the app's `Application` supplies (decision `0021`). */
val Context.sensorApi: SensorApi
    get() = (applicationContext as SensorApiProvider).sensorApi
