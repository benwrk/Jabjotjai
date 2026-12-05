package android.bluetooth

/**
 * Stands in for Android's class, whose methods throw in a JVM test: the Polar SDK's session asks its
 * Bluetooth device for these (`KeepsConnectingTest`).
 */
@Suppress("unused")
class BluetoothDevice {
    fun getAddress(): String = "02:00:00:00:00:01"
    fun getBondState(): Int = 12
    fun getName(): String = "Polar H10 0FA4E001"
}
