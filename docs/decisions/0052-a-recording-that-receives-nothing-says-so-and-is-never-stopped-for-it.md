---
number: 0052
title: 'A recording that receives nothing says so, and is never stopped for it'
status: Accepted
component: app
area: capture
date: 2026-12-05
---

# 0052 — A recording that receives nothing says so, and is never stopped for it

Amended by: `0061`, `0071`, `0072`, `0078`

## Context

A recording started while its sensor is asleep or out of range waits for it, and looked almost like
one that records. On the test phone on 2026-12-01 at 21:02, with the H10 asleep, Main's card read
"Recording now" with its length running, and only the connection's icon said "Connecting"; the
notification read "— bpm · Connecting". Polar's SDK tried a direct connection, which timed out after
10 s (`GATT_CONNECTION_TIMEOUT` in logcat), then waited in the background with no limit, and
connected at 21:05:46, within seconds of the strap going on. So a recording could wait all night and
record nothing, with a small icon to say so. A strap that slips off at night ends the same way.

Decision `0051` rejects refusing New recording while the sensor is not heard, since starting and then
putting the strap on is a usual order.

## Decision

The owner chose this on 2026-12-01.

- **Waiting means no frame yet**: no ECG, accelerometer or heart-rate frame since the recording
  started or resumed. A sensor that is connected and sends nothing is waited for too.
- **It is said in words while it lasts**: on Main's card in place of its readings, in the notification
  in place of "— bpm · Connecting", and across the monitor's waveforms.
- **After 5 minutes it is said once, heard**, on the channel of the notices that a recording stopped
  (decisions `0044` and `0045`), naming since when nothing has been recorded. So are 5 minutes with
  nothing received during a recording that had been receiving.
- **The recording is never stopped by it.** The SDK keeps waiting, and connects when the sensor wakes.

What follows from it, chosen in building it:

- **The notice goes once a frame arrives or the recording ends**, since it would no longer be true, and
  is said again only after another 5 minutes with nothing. One left showing by a killed process goes when
  the app next looks for a recording to resume: it would say that a stopped recording still runs.
- **It stands beside a notice that a recording stopped or resumed**, rather than taking its place, so
  neither hides the other.
- **Nothing is said of a raw file that cannot be read.** The app knows what was received from the file,
  so a failed read does not mean that nothing was; the card and the notification say that instead, and a
  notice already given goes.

## Rejected

**Telling it by the connection's state.** A sensor that stays connected and sends nothing would pass
for one that is recorded.

**Stopping the recording after a while.** A sensor that wakes later would find nothing to record into,
and the rest of the night would be lost.

**Saying it every few minutes until it is mended.** A strap taken off on purpose, as for a shower,
would be nagged about, and the channel turned off with the notices that a recording stopped on it.
