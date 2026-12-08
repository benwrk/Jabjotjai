---
number: 0080
title: 'A missing stream is got back by connecting the sensor again, not by starting it again on the same connection'
status: Accepted
component: app
area: capture
date: 2026-12-08
---

# 0080 — A missing stream is got back by connecting the sensor again, not by starting it again on the same connection

Amends: `0057`
Amended by: `0098`

## Context

Decision `0057` had a stream that failed, or ended, while the sensor stayed connected started again on
the same connection, after a pause of 1 s that doubled up to a minute; and a stream silent for 20 s
while another delivered ended by the app and started again the same way. That a sensor streams again
after such a restart has never been seen. What has been seen to bring them back is a new connection:
in `raw-reference/2.1/20261130T160236Z-f075.jsonl` ECG and motion failed, the connection dropped, and
on the next connection all three streams started again and delivered.

What Polar's SDK and its own app do (SDK 9.0.0, read 2026-12-08):

- **Every command to the sensor's measurement service runs under one lock and waits up to 30 s for its
  answer**, which nothing interrupts (`BlePMDClient.kt`: `synchronized(controlPointMutex)`, line 268;
  `pmdCpResponseQueue.poll(30, TimeUnit.SECONDS)`, line 225). A command whose answer does not come holds
  up every later one, a start included, for those 30 s.
- **A stream's collection ending while the sensor is connected has the SDK send the sensor a stop
  command** (`BDBleApiImpl.startStreaming`, lines 1587 to 1610). Disconnecting first moves the SDK's
  session to closing at once (`disconnectFromDevice`), and then it sends none.
- **A start refused because the sensor is already streaming fails with `ERROR_ALREADY_IN_STATE`**, which
  Polar called unrecoverable on that connection (polar-ble-sdk issue 186, 2021-09-14, read 2026-12-08).
- **Polar issue 912** (SDK 9.0.0, open): the accelerometer and PPG stopped while heart rate went on.
  Polar answered on 2026-12-03: "reconnecting … and restarting the ACC and PPG subscriptions is a
  reasonable workaround" (read 2026-12-08).
- **Polar's example app restarts its streams only after connecting again**
  (`OnlineRecordingViewModel.handleStreamError`, tag 9.0.0, read 2026-12-08).

## Decision

- **A stream that goes missing while the sensor is connected is got back by disconnecting the sensor and
  connecting it again**, which starts every stream on the new connection. Missing is what the app already
  detects: a stream that fails or ends (`stream_error`, as before), one silent for 20 s while another
  delivers (written as `stream_error` at that moment, "silent while another stream delivered, so the
  sensor is connected again"), and ECG and motion the SDK finds unavailable (decision `0057`). Getting
  every stream back soon matters more than keeping the others recording through it.
- **A stream is never started again on the connection it went missing on.** One started on a connection
  is left alone for the rest of it, whatever became of it.
- **The app disconnects first**, before any collection is ended, so the SDK sends no stop command whose
  answer could hold up the next connection's starts for 30 s. A silent stream's collection is left open
  until the disconnection ends it. The streams that fail once the app has begun disconnecting are not
  written as failing: the disconnection opens their gaps.
- **The disconnection waits a pause first**: 5 s, then twice the last each time, up to 10 minutes, as
  `0057` already paused before disconnecting for streaming found unavailable, since each disconnection
  costs every other stream a few seconds. A stream that goes missing a minute or more into a connection
  starts the pauses again from 5 s. The 5 s also lets a disconnection already on its way be reported
  first, as ECG and motion failed 23 ms before one in `raw-reference/2.1/20261130T160236Z-f075.jsonl`.
- **If every missing stream has delivered again by the end of the pause, the sensor stays connected**,
  as a silent stream can come back by itself.
- **The SDK is then asked to connect at once**, as after any disconnection the app made (decision
  `0057`).

What follows from it, chosen in building it:

- **The pause before disconnecting for streaming found unavailable no longer goes back to 5 s when a
  later look finds it available**, but by the rule above: a stream failing on every connection would
  otherwise reconnect every 5 s for good, the SDK reporting streaming ready as each connection starts.
- **A stream that goes missing and the disconnection that follows are one dropout**, as streams that go
  out together are (decision `0064`): the missing stream goes out first and the disconnection takes the
  others while it is out.

## Rejected

**Starting the missing stream again on the same connection**, as `0057` did. Never seen to bring a
stream back; a stop or start the sensor does not answer holds the SDK's lock for 30 s; and a sensor
still streaming refuses the start for good on that connection (issue 186).

**Disconnecting at once, with no pause.** A stream that fails on every connection would cost the others
a few seconds every few seconds all night.

**Ending the silent stream's collection before disconnecting**, as `0057` ended it before starting it
again. The SDK would send the sensor a stop command first.

**Keeping the pauses of `0057`'s restarts, 1 s doubling to a minute.** A disconnection costs every
stream, where a restart cost one.

## Consequences

- `docs/spec.md` 0.13 items 5 and 8 change, and 0.13 gains the item this adds.
- `PolarH10LinkTest` checks that a failed or silent stream has the sensor disconnected with every other
  collection still open, that no stream is started twice on one connection, and that a silent stream
  that comes back in the pause keeps the connection; `KeepsConnectingTest` that a stream failing on
  every connection is connected again less and less often, through the SDK's own connection handling;
  `RecordingWithFakeSensorTest` the file a failed and a silent stream leave, with the fake sensor.
- A failed stream's own collection has ended before the app knows of it, and the SDK may already have
  sent its stop command; the next connection's start can then wait for it, which the app cannot shorten.
- None of it has been seen on the test phone: no stream has failed or fallen silent alone there since
  decision `0057`.
