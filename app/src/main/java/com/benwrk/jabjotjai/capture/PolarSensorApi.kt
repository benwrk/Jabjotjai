package com.benwrk.jabjotjai.capture

import com.polar.sdk.api.PolarBleApi
import com.polar.sdk.api.PolarBleApi.PolarDeviceDataType
import com.polar.sdk.api.PolarBleApiCallbackProvider
import com.polar.sdk.api.model.PolarAccelerometerData
import com.polar.sdk.api.model.PolarDeviceInfo
import com.polar.sdk.api.model.PolarEcgData
import com.polar.sdk.api.model.PolarHrData
import com.polar.sdk.api.model.PolarSensorSetting
import kotlinx.coroutines.flow.Flow

/**
 * The sensor as the Polar SDK reaches it: each call goes to [api] unchanged, and nothing else
 * happens here, so the tests' fake sensor stands in for exactly this (decision `0021`).
 */
class PolarSensorApi(private val api: PolarBleApi) : SensorApi {

    override fun setApiCallback(callback: PolarBleApiCallbackProvider) = api.setApiCallback(callback)

    override fun connectToDevice(identifier: String) = api.connectToDevice(identifier)

    override fun disconnectFromDevice(identifier: String) = api.disconnectFromDevice(identifier)

    override suspend fun requestStreamSettings(identifier: String, feature: PolarDeviceDataType): PolarSensorSetting =
        api.requestStreamSettings(identifier, feature)

    override fun startEcgStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarEcgData> =
        api.startEcgStreaming(identifier, sensorSetting)

    override fun startAccStreaming(identifier: String, sensorSetting: PolarSensorSetting): Flow<PolarAccelerometerData> =
        api.startAccStreaming(identifier, sensorSetting)

    override fun startHrStreaming(identifier: String): Flow<PolarHrData> = api.startHrStreaming(identifier)

    override fun searchForDevice(): Flow<PolarDeviceInfo> = api.searchForDevice()
}
