---
number: 0057
title: 'The app keeps the sensor connected itself, rather than leaving it to the SDK'
status: Accepted
component: app
area: capture
date: 2026-12-05
---

# 0057 — The app keeps the sensor connected itself, rather than leaving it to the SDK

Amends: `0028`
Amended by: `0080`

## Context

A recording called Polar's `connectToDevice` once, as it started, and left every reconnection to the
SDK. That held on the test phone, where the sensor has reconnected after every dropout so far. It
does not hold everywhere: `connectToDevice` "does not wait at all. It assumes that device is ready
for connection" (Polar on polar-ble-sdk issue 812, read 2026-12-05).

What SDK 9.0.0 does with its session for the sensor (`ConnectionHandler`, `GattCallback` and
`BDBleApiImpl`, read from its bytecode on 2026-12-05):

| What happened                                                                | The session |
| ---------------------------------------------------------------------------- | ----------- |
| Android gave up on an attempt to connect                                     | Parked      |
| The connection was lost                                                      | Parked      |
| An attempt reached the SDK's own limit of 30 s                               | Closed      |
| The link came up, and reading the sensor's services failed or took over 10 s | Closed      |
| The device's own side ended the connection (GATT status 22)                  | Closed      |

A parked session waits for the sensor with no limit. A closed one is never tried again. Asked to
connect a session it is still closing, the SDK does nothing.

Android gives an attempt 30 s as well (`DIRECT_CONNECT_TIMEOUT`, AOSP `connection_manager.cc`, in
android16-release), and the SDK handles Android's answer 500 ms late, so on such a phone the SDK's
limit comes first and closes the session. A log from a Pixel 8 with Android 17 shows it: "Connection
watchdog triggered: SESSION_OPENING timed out after 30000ms, forcing disconnect" (polar-ble-sdk issue
894, SDK 8.4.0). On the test phone Android gives up after 10 s, and the SDK parks. So a recording
started more than 30 s before the strap went on could stay disconnected all night on one phone and
not on the other, and on either, one reconnection that failed at the edge of reach was the last.

Two things the SDK does not look after on a connection that stays up either:

- **Whether ECG and the accelerometer can stream is looked at only as the sensor connects.** If
  switching on their notifications fails, the SDK calls them unavailable for that connection
  (`BDBleApiImpl.setupDevice`), and the recording went on with the heart rate alone and no word of
  it. Not seen to happen.
- **A stream can go silent with its collection still open**, as the heart rate did for a whole
  recording on 2026-11-27. The SDK switches the sensor's heart-rate notifications off when any one
  collection of them ends, and holds collections of its own (`BleHrClient.observeHrNotifications`),
  which may be how. Decision `0028` records the silence and leaves the stream silent.

## Decision

- **While the sensor is not connected, the app asks the SDK to connect again**, until it is or the
  recording stops: 1 s after the SDK closes its session, attempts starting at least 10 s apart, and
  60 s after it parks one. Every 60 s from then on it asks again whatever the SDK last reported, as a
  net, in case the SDK stopped trying without a word.
- **Which of the two the SDK did is worked out from what it reports**, since it does not say: a
  disconnection reported while connected means parked unless the SDK blames the pairing, as it does
  for GATT status 22, and one reported while not connected means closed. The recovery action it
  reports does not tell them apart.
- **ECG and the accelerometer found unavailable are written as a `stream_error` of each**, and the
  sensor is disconnected and connected again for the SDK to look again: after 5 s, then after pauses
  that double up to 10 minutes, since each costs a few seconds of heart rate.
- **A stream silent for 20 s while another delivers is started again**, through the same pauses as a
  stream that fails, and has a gap as one does. With every stream silent nothing is started again:
  the connection has stalled, and its frames may still arrive, late (decision `0028`).

## Rejected

**Asking once after each disconnection.** The attempt that follows can end closed too, and does on
every phone that gives it 30 s.

**Asking at once, parked or not.** It cancels the SDK's unlimited wait for an attempt that has a
limit, where that wait is seen to work.

**Asking only where the SDK closed its session.** It rests on a reading of one version of the SDK,
and a wrong reading would lose the night again.

**Longer and longer pauses between attempts**, to spare the battery. A sensor put on during a pause
goes unrecorded until it ends. What the attempts cost has not been measured; for a parked session the
SDK keeps scanning all the while, and answers one advertisement with an attempt of its own.

**Starting a silent stream again at the 10 s it is written as silent.** The one stall seen lasted 5 s
on every stream and lost nothing, and a longer one could end between two streams' frames.

## Consequences

- Where the SDK closes its session, a recording waiting for its sensor writes `connecting` and
  `disconnected` about every 31 s.
- `KeepsConnectingTest` drives the SDK's own `ConnectionHandler`, so an SDK upgrade that changes the
  table above fails it.
- None of this has been seen on a device yet: not the attempts of a phone that gives each 30 s, not
  streaming found unavailable, and not a silent stream delivering again once started again.
