---
number: 0061
title: 'Bluetooth off is asked to be turned on before a recording, and said while one waits'
status: Proposed
component: app
area: capture
date: 2026-12-05
---

# 0061 — Bluetooth off is asked to be turned on before a recording, and said while one waits

Amends: `0052`

## Context

With the device's Bluetooth off, nothing can connect, so a recording waits for its sensor until
Bluetooth is turned on. New recording checked only the Bluetooth permissions, never whether Bluetooth
was on, and the recording started as usual. Polar's SDK reports Bluetooth's state as soon as the app
gives it a callback, and at each switch (`BDBleApiImpl.setApiCallback` and `stateChanged`, SDK 9.0.0,
read from its decompiled bytecode on 2026-12-05), and the app writes each report into the raw file as
`ble_power`. Nothing on screen read it.

What decision `0052` has the app say while a recording waits was wrong for this cause: "Waiting for the
sensor: put the strap on, electrodes moistened" on Main's card and the monitor, "Put the strap on to
start recording" in the notification, and the same in the notice after 5 minutes, all sending the user
to the strap. And it is said only until the first frame, so Bluetooth switched off after frames had
come, as turning on airplane mode at bedtime does, showed only the red icon of a lost connection and a
dash for the heart rate.

The SDK raises nothing about Bluetooth being off: asked to connect, it parks its session, and connects
it once Bluetooth is on; asked to scan, it only logs "Skipped scan start, because of ble power off", so
the picker scanned for 30 s and said "No H10 found" under the advice to moisten the electrodes (read
from its bytecode in a review of the app on 2026-12-05). The app also asks it to connect every minute
(decision `0057`). So a recording that waits with Bluetooth off records once Bluetooth is turned on.

An app cannot turn Bluetooth on itself: from Android 13 "applications are not allowed to enable/disable
Bluetooth". It can show the operating system's request, `ACTION_REQUEST_ENABLE`, "a system activity
that allows the user to turn on Bluetooth", which needs `BLUETOOTH_CONNECT` and returns "once Bluetooth
has completed turning on, or the user has decided not to turn Bluetooth on" (`BluetoothAdapter`, SDK 37
source, read 2026-12-05).

## Decision

- **Before a recording the user starts with a tap, Bluetooth that is off is asked to be turned on**,
  with the operating system's request, after the Bluetooth permissions and before the question about
  notifications: New recording and Resume on Main, and Resume in a notice. A resume the app makes by
  itself asks nothing. Where the request cannot be shown, nothing is asked.
- **The recording starts whatever is answered.**
- **The picker says Bluetooth is off in place of its scan**, with Turn on Bluetooth, the same request,
  as its main action, and scans once Bluetooth is on, from the quick settings too.
- **While the device's Bluetooth is off during a recording, the readings give way to saying so**, as
  they give way to the wait for the sensor: in amber on Main's card and across the monitor's chart,
  "Waiting for the sensor: Bluetooth is off on this device, turn it on", and in the notification
  "Waiting for the sensor", "Turn on Bluetooth to record". This holds whatever was received before,
  since nothing more can be until Bluetooth is on.
- **The notice after 5 minutes with nothing received names Bluetooth** when it is off then: "Bluetooth
  is off on this device. Turn it on, or stop the recording."
- **On a recording's screens it is read from the raw file's latest `ble_power`**, as everything else on
  the card is (`AGENTS.md`, "Live is a reader tailing the raw file"), and not from a file that cannot be
  read. Before a start and in the picker, where there is no file, the operating system is asked.
- **The recording is never stopped for it**, as decision `0052` has it for any wait.

## Rejected

**Starting nothing when the request is refused.** A start is not refused for the sensor not being
there yet (decision `0051`), and Bluetooth turned on a moment later, from the quick settings, would find
nothing recording. Refusing the request and dismissing it give the same answer, so a start lost to a
stray tap could not be told from one declined. Which of the two the owner wants is theirs to say; this
one keeps what the screen says honest either way.

**Asking the operating system whether Bluetooth is on, for a recording's screens.** A second source
beside the file, which could disagree with what the file says was recorded; the file already has it.

**Saying it only until the first frame**, as the wait for the sensor is said. Bluetooth switched off
later stops everything as surely, and the icon of a lost connection does not say why.

## Consequences

- The order of the questions, and that the recording starts whatever the request's answer, are tested
  on the JVM (`StartQuestionsTest`); what is said, on `raw-reference/2.1/20261130T160236Z-f075.jsonl`,
  which holds Bluetooth switched off twice during a recording, and with the fake sensor on an emulator;
  the picker's card, with Bluetooth switched by `cmd bluetooth_manager` on an emulator.
- Seen on an API 37 emulator on 2026-12-05, with Bluetooth switched off by `cmd bluetooth_manager`:
  New recording showed the operating system's "Jabjotjai wants to turn on Bluetooth", with Deny and
  Allow; the emulator was turned to landscape while it showed, and Deny started the recording, whose
  first event was `ble_power` `off`. Main's card and the monitor then said "Waiting for the sensor:
  Bluetooth is off on this device, turn it on", and the notification "Turn on Bluetooth to record";
  once Bluetooth was switched on, the monitor and the notification went back to putting the strap on.
  Not yet seen on a phone.
- The monitor shows it only at live, as it shows the wait for the sensor. Played back, the past has the
  dropout's gaps and blank rows.
