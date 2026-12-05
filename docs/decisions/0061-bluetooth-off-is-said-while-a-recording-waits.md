---
number: 0061
title: 'Bluetooth off is said while a recording waits, whatever it received before'
status: Proposed
component: app
area: capture
date: 2026-12-05
---

# 0061 — Bluetooth off is said while a recording waits, whatever it received before

Amends: `0052`

## Context

With the device's Bluetooth off, nothing can connect, so a recording waits for its sensor until
Bluetooth is turned on. Polar's SDK reports Bluetooth's state as soon as the app gives it a callback,
and at each switch (`BDBleApiImpl.setApiCallback` and `stateChanged`, SDK 9.0.0, read from its
decompiled bytecode on 2026-12-05), and the app writes each report into the raw file as `ble_power`.
Nothing on screen read it.

What decision `0052` has the app say while a recording waits was wrong for this cause: "Waiting for the
sensor: put the strap on, electrodes moistened" on Main's card and the monitor, "Put the strap on to
start recording" in the notification, and the same in the notice after 5 minutes, all sending the user
to the strap. And it is said only until the first frame, so Bluetooth switched off after frames had
come, as turning on airplane mode at bedtime does, showed only the red icon of a lost connection and a
dash for the heart rate.

The SDK raises nothing about Bluetooth being off when asked to connect: it parks its session, and
connects it once Bluetooth is on (read from its bytecode in a review of the app on 2026-12-05). The
app also asks it to connect every minute (decision `0057`). So a recording that waits with Bluetooth off
records once Bluetooth is turned on.

## Decision

- **While the device's Bluetooth is off during a recording, the readings give way to saying so**, as
  they give way to the wait for the sensor: in amber on Main's card and across the monitor's chart,
  "Waiting for the sensor: Bluetooth is off on this device, turn it on", and in the notification
  "Waiting for the sensor", "Turn on Bluetooth to record". This holds whatever was received before,
  since nothing more can be until Bluetooth is on.
- **The notice after 5 minutes with nothing received names Bluetooth** when it is off then: "Bluetooth
  is off on this device. Turn it on, or stop the recording."
- **It is read from the raw file's latest `ble_power`**, as everything else on the card is
  (`AGENTS.md`, "Live is a reader tailing the raw file"), and not from a file that cannot be read.
- **The recording is never stopped for it**, as decision `0052` has it for any wait.

## Rejected

**Asking Android whether Bluetooth is on, for the screens.** A second source beside the file, which
could disagree with what the file says was recorded; the file already has it.

**Saying it only until the first frame**, as the wait for the sensor is said. Bluetooth switched off
later stops everything as surely, and the icon of a lost connection does not say why.

## Consequences

- Tested on the JVM, on `raw-reference/2.1/20261130T160236Z-f075.jsonl`, which holds Bluetooth switched
  off twice during a recording, and with the fake sensor on an emulator. Not seen on a phone.
- The monitor shows it only at live, as it shows the wait for the sensor. Played back, the past has the
  dropout's gaps and blank rows.
