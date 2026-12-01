# Android's scan log shows what Bluetooth actually heard

Whether a sensor is advertising is decided by the operating system's Bluetooth stack, and logcat
records each scan result it delivers to an app's scanner. On the test phone (Galaxy S25, Android 17,
One UI 9) these are `BtScan.ScanController` lines such as `onScanResult to scannerId: 13-
eventType=0x1b, addressType=0, address=XX:XX:XX:XX:0D:73, ... rssi=-46`, the address masked but for
its last two bytes, and `BtScan.ScanManager` lines with `SCAN_START :: appName: …, scannerId: 13`
to tell which scanner is whose (`adb logcat -d -v time`, read 2026-12-01).

That is the layer below Polar's SDK, whose search also reports paired sensors it has not heard
(decision `0051`), so it is the one to ask when a picker's list and the sensor seem to disagree.

**Read the times.** On 2026-12-01 a count of 64 results from the H10, taken without their times, was
wrongly read as the sensor still advertising, minutes after its last result. Group the results by
minute before drawing a conclusion.

The per-filter `Results=` counters in `dumpsys bluetooth_manager` read 0 for every app's filter on
the test phone, including filters that had results, so they are no evidence either way.
