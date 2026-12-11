---
number: 0119
title: 'The capture service follows a recording and ends a segment off the main thread'
status: Accepted
component: app
area: capture
date: 2026-12-10
---

# 0119 — The capture service follows a recording and ends a segment off the main thread

## Context

The capture service and the screens share one process and its main thread. Capture writes on a thread
of its own, but two things of the service ran on the main thread, as the backlog's entry "Prove a
recording holds up on a constrained emulator, and keep a frozen screen from ending it", which this
decision closes, set out:

- **Following the recording**: the reader behind `Capture.live`, which Main's card, the beep and the
  notification read, the notification's updates and the notices that nothing is received (`liveScope`,
  on `Dispatchers.Main.immediate`).
- **Ending a segment when the operating system destroys the service**: `onDestroy` waited, on the main
  thread, for the capture thread to end the segment (`runBlocking`), which takes as long as the sensor
  takes to disconnect and its streams to drain.

No low-end phone is tried (`docs/wont-fix.md`), so an emulator stands in: API 37, one core (its qemu
process pinned to two of the host's efficiency cores), and 4 GB, which the emulator would not go below
for this image ("Increasing RAM size to 4096MB"), with 2 GB of it taken by a file in a RAM disk, leaving
750 to 790 MB available. The fake sensor (decision `0021`) now tells that it is connecting and
connected on the main thread, as SDK 9.0.0 does (`BDBleApiImpl.startDevicesStateMonitor`, read from its
bytecode), so a held main thread holds up its reconnecting as the real one would. The measurements
below were taken with it also telling the disconnection there, after its streams had ended, which made
one test's dropout reasons depend on timing; it tells the disconnection at once again, as before.

## Evidence

Measured on that emulator on 2026-12-10 with a probe that times every message the main thread handles,
through `Looper`'s message logging, and samples its stack. The service as it was and as it is ran under
the same conditions: the same fake sensor and tests, each build compiled ahead of time
(`cmd package compile -m speed`), and the host's CPU 13 to 14 % busy at the start. Both builds predate
the monitor's reading moving off the main thread (decision `0122`), so what the screens take of it is
the monitor's as it was then.

| While recording                                                         | Before                                     | After                                          |
| ----------------------------------------------------------------------- | ------------------------------------------ | ---------------------------------------------- |
| Main thread held 4 s, the monitor replaying at 8×: live readings in 3.5 s | none                                     | 4, the first after 479 ms                      |
| Service destroyed mid-segment, the sensor taking 2 s to disconnect      | one main-thread message of 4,061 ms        | longest 91 ms                                  |
| Screen off, 15 s                                                        | 240 messages, busy 0.9 %                   | 1 message, busy 0.0 %                          |
| App in the background, screen on, 15 s                                  | busy 3.5 %                                 | busy 1.2 %                                     |
| A dropout while the main thread was held: its end after the main thread was let go | 0.65 to 1.5 s                  | 0.85 to 1.4 s                                  |

Both ways, the file was written on while the main thread was held (9 lines in its first second), Main or
the monitor on screen kept the main thread 86 to 97 % busy, which is the screens' own work (`docs/
backlog.md`, "Measure the monitor's work and take it off the main thread"), and the service's two start
commands took 14 to 56 ms of it.

**Under load** from `adb shell`, two shell loops spinning and a loop writing 200 MB to `/data` with
`fsync` and deleting it, run only under a guard that stopped the load and the emulator once the host ran
low on disk or memory:

- The new tests (`CaptureOffTheMainThreadTest`) passed in every run, three of them.
- The capture tests, 52 of them, recording with the fake sensor, dropouts among them: all passed as it
  is, in 694 s; two failed as it was, in 868 s, one run each.
- No run's exit records (`dumpsys activity exit-info`) show an app not responding.
- With the monitor replaying at 8× as well, neither finished: as it was, the run was ended at its
  40-minute limit; as it is, no ECG frame reached the file within 5 minutes of starting. The fake sensor
  makes its frames inside the app's process, on the same starved core, where a real sensor's come over
  Bluetooth, and the probe samples the main thread's stack every 10 ms, so that case measured the
  emulator more than the service.
- Once, without load but with the host's CPU 96 to 100 % busy with four other emulators, the app was
  not responding ("Input dispatching timed out", after 5,010 ms) while the runtime took 4.5 s to suspend
  all its threads, a pause of the whole process.

**Through a night**, on the same emulator with the screen off and no load, a recording with the fake
sensor and a 10 s dropout every 2 hours ran 4 h 57 min (2026-12-10, 05:05 to 10:02), until the test
harness's own memory ended it. The fake sensor kept every frame it sent, for tests that compare them
with the file, and it runs in the app's process: the capture thread then ran out of the app's heap
(`OutOfMemoryError` at its 192 MiB limit). A heap dump taken after held exactly the frames the file
held, 29,637 ECG, 93,690 accelerometer (93,693 sent) and 17,688 heart-rate frames, 170 of its 187 MB,
and about 17 MB besides. The app ended the segment with an end record, reason `error`, and published
the failure; the process did not exit, and nothing says it was not responding. The file, in schema 3.0,
has no hole in `t_ns` but the fake sensor's seams between passes, the same size at every pass, and the
two dropouts, which its dropout records cover: no frame was lost.

**Through a whole night**, once the fake sensor kept the frames it sends only for a test that compares
them, between that test's mark and its end: on the same emulator, made the same way (835 MB available),
both APKs compiled ahead of time, with the screen off, no load and a 10 s dropout every 2 hours, a
recording ran 8 h 31 min (2026-12-11, 13:21 to 21:52) until its harness stopped it. Read with
`dumpsys meminfo` every 20 minutes, the app's heap held 3.2 to 5.0 MiB of its 192 MiB, rising by about
0.2 MiB an hour, why not looked into, and the process 39 to 42 MiB in all. The file, in schema 4.0, 302
MB in 242,078 lines, ends with its end record, reason `user_stop`. The app finds in it the four dropouts
made, 46.9 s lost in all; its `t_ns` has no hole but those and the fake sensor's seams between passes,
one size in each stream and one a pass; and no ECG or accelerometer frame came more than 1 s after the
one before but across them. The process's only exit record is the force stop that ended the harness.

## Decision

**Following the recording runs on a thread of its own** (`jabjotjai-live`): the live reader, the
notification's updates and the notices that nothing is received. A screen that holds the main thread
holds up none of them, and none of them holds up a screen. Cancelling them, before the notification is
taken down, happens on that thread, and each checks that it is still active just before it posts, so
none can post the notification or a notice again afterwards.

**A destroyed service ends its segment on the capture thread, and `onDestroy` waits for it for at most
500 ms**, never cutting it short; the recording's end is published and the wake lock let go on the main
thread once it is done. The wait is for the process: while a service's `onDestroy` runs, the operating
system keeps its process as one executing a service, and once it has returned a process with nothing on
screen may be cached and its partial wake lock disabled. In the case decision `0047` saw, the app
restricted and the screen off, the device could then sleep part-way through the ending, and the end
record and the notice that the recording stopped would come late, or never if the process were frozen
and killed meanwhile. That ending was over 11 ms after the stop (decision `0047`), so the wait covers an
ending that is not held up, and the screens wait half a second at most where they waited 2.4 to 4.1 s.
What the operating system does was read from source by a review of this change, not seen on a device
(android17-release: `ActiveServices.stopInBackgroundLocked`, `OomAdjusterImpl`, and
`PowerManagerService.setWakeLockDisabledStateLocked`, read 2026-12-10).

**A service started meanwhile waits for every ending still under way** before acting on what it was
asked, in the order asked: each ending waits for the one before it, so a service destroyed while its own
start waited does not let the next go ahead early. Started at once, it would take the segment still
ending for its own, mark what is remembered of it as ended, and let recovery look at it while it is
captured. A start that waits is put in the foreground at once, saying the recording is starting, as the
operating system requires of a service started with `startForegroundService`. Destroyed before it runs,
it is said not to have gone ahead: Main says "the operating system stopped the app's service before
it could start", and a resume the watchdog or the restart of the device made says it could not be
resumed.

## Rejected

**Waiting in `onDestroy` until the ending is over**, as before: the screens froze for as long as the
sensor took to disconnect and its streams to drain, 2.4 to 4.1 s with a disconnect of 2 s, and an ending
that hung held the main thread until the app was declared not responding.

**Cutting the ending short at a time limit**: an ending cut short leaves a file without its end record,
for recovery to mend.

## Consequences

- The SDK still calls `deviceConnecting`, `deviceConnected` and `deviceDisconnected` on the main
  thread, and starts the streams only once `deviceConnected` has returned there, so a held main thread
  still delays reconnecting by as long, as the table shows.
- A screen that holds the main thread while a touch waits 5 s still has the app declared not responding,
  whose dialog in the foreground "lets the user force quit the app", and otherwise "it's silently
  stopped" (developer.android.com/topic/performance/vitals/anr and /training/articles/perf-anr, read
  2026-11-30, as the backlog quotes them), capture with it. Whether capture should run in a process of
  its own is left to decide, with this evidence: `docs/backlog.md`, "Decide whether capture runs in a
  process of its own".
- An ending longer than 500 ms carries on with the process no longer kept as one executing a service, as
  every ending did in this decision's first form.
- An ending that hangs now waits without a sign, and every later start with it, where it held the main
  thread until the app was declared not responding and recovery ran. Nothing is known to hang: the
  disconnection is asked for once, and the streams are given `PolarH10Link.DRAIN_MS`, 1 s, to drain, then
  cancelled. An ending seen to hang, in a log or a test, would call for a time limit that ends the file as
  cut short and says so.
- A start that comes while a destroyed service is still ending is in the foreground while it waits, so
  the time the operating system allows a service to get there no longer runs out on it, as it did,
  crashing the app, on CI's API 36 emulator on 2026-12-09 (`ForegroundServiceDidNotStartInTimeException`,
  see `CaptureService.ended`).
- `CaptureOffTheMainThreadTest` fails if the live reading, the notification or a destroyed service's
  ending goes back onto the main thread, if an ending that is not held up is not over before the
  service's stop lets go of the main thread, if a start stops waiting for every earlier ending, or if a
  start destroyed while it waits goes without a word.
