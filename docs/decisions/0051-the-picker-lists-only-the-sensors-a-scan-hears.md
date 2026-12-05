---
number: 0051
title: 'The picker lists only the sensors a scan hears'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0051 — The picker lists only the sensors a scan hears

The sensor's id here is a placeholder, put in place of the real one on 2026-12-05.

## Context

The picker heads its list "Sensors in range" and shows "No H10 found" when it has none. On the
test phone the paired H10 was listed at exactly -100 dBm on every scan for over ten minutes, with
the strap off, after the app's process was restarted too, where a sensor actually heard reads a
signal that varies, -32 and -64 dBm on the same phone that day. So "No H10 found" could not show
while the sensor stayed paired.

Polar's search does this on purpose: the app's `searchForDevice()` calls `search(true)`, which as
it starts reports each Bluetooth LE device the phone is paired with or connected to
(`BluetoothAdapter.getBondedDevices()` and `BluetoothManager.getDevicesMatchingConnectionStates`),
heard or not, then reports a sensor again at every advertisement it hears. A sensor never heard in
the process carries the advertisement's starting signal, -100 dBm; one heard earlier in the process
keeps its last signal (`BDBleApiImpl.searchForDevice`, `BDDeviceListenerImpl$search$1` and
`$scanCallbackInterface$1`, `BleAdvertisementContent`'s constructor, polar-ble-sdk 9.0.0, read from
its bytecode on 2026-12-01).

## Decision

The owner chose this on 2026-12-01.

- **The picker lists a sensor only once the scan has heard it**: from the second report of one of
  its addresses in that scan, the first being possibly only the search's report of a paired device
  (`HeardSensors`). "No H10 found" then shows when no sensor is heard.
- **Reports are counted by address**, since one sensor can be paired at more than one address: the
  test phone had two entries named "Polar H10 A1B2C3D4", and counted by the sensor's id their one
  report each listed the sensor while it was asleep.

## Rejected

**Listing paired sensors not heard under a heading of their own.** Choosing a sensor only sets the
one New recording uses, and New recording already connects to the last sensor without a scan, so it
would add little beyond a choice of a sleeping sensor among several.

**Leaving out only sensors at -100 dBm.** A paired sensor heard earlier in the same process, as
after a recording, keeps its last real signal in that first report, so it would still be listed
after it had gone.

**Refusing New recording while the chosen sensor is not heard**, which the owner raised. It would
need a scan before every start, which New recording skips to start at once, and it would refuse a
usual order: starting, then putting the strap on, which wakes the sensor. What it guards against, a
recording waiting all night for a sensor that never comes, is in the backlog instead ("Say plainly
while a recording waits for its sensor").

## Evidence

On the test phone (Galaxy S25, Android 17, One UI 9), 2026-12-01. "Heard" is Android's own record of
the scan results it delivered (logcat, `BtScan.ScanController` "onScanResult to scannerId"), and a
scan from the development computer (Windows' `BluetoothLEAdvertisementWatcher`, active scanning),
which the two agreed on throughout.

- **20:38 to 20:52, strap off**: every scan listed "Polar H10 A1B2C3D4, Signal -100 dBm", one at
  20:49 after `am force-stop` and a fresh start. During the scan of 20:48 to 20:50 no result from
  the sensor's address reached any app, and at 20:54 the computer received 636 advertisements, none
  from it.
- **21:24, strap on, the first build of this decision**, which counted reports by the sensor's id:
  61 results from the sensor reached the app's scanner, and the picker listed it at -32 dBm.
- **21:25:40**, the pod unclipped: the last result from the sensor's address. That first build still
  listed it, at -32 dBm through 21:30, the reading left from 21:24, and at -100 dBm after the app was
  restarted at 21:35; the computer heard nothing from it at 21:26 and 21:34. Its two paired entries,
  reported once each as each scan began, counted as two reports of one id.
- **21:38:56 to 21:39:28, counting by address**: "No H10 found", and no result from the sensor's
  address.
- **21:40:52 to 21:41:23, strap on, near the computer**: the picker listed the H10 at -49 dBm; 90
  results reached the app's scanner, at -64 to -46 dBm, and the computer received 36, at -79 to -69
  dBm, their scan responses named "Polar H10 A1B2C3D4".
