---
number: 0122
title: "The monitor reads on a thread of its own at the main thread's priority, and copies the past at most once a frame"
status: Accepted
component: app
area: ui
date: 2026-12-10
---

# 0122 — The monitor reads on a thread of its own at the main thread's priority, and copies the past at most once a frame

## Context

The monitor shows what its readers fold out of the raw files: each line taken into a `MonitorModel`,
and a snapshot copied out of it for the screen. Reading and decoding ran on `Dispatchers.IO`
(`flowOn`), but taking each line in and copying each snapshot ran wherever the reader was collected:
the main thread, which also composes and draws the monitor, answers touches and, through the Polar
SDK, hears the sensor connect (`docs/backlog.md`, "Prove a recording holds up on a constrained
emulator").

A snapshot copies all the waveform kept: at the default traces, two rows of ECG, 80 s of ECG at
130 Hz and of the three accelerometer axes at 200 Hz, about 700 KB. At live one is made each time the
reader has caught up with the file, about 8 a second. Played back, one was made at every line ahead of
the playhead: at 8× about 65 a second, more than a screen of 60 Hz draws. Opening the monitor folds
80 s of the file's end, about 650 lines, and 20 s of it besides, so that the traces fill before the
whole of it has been read.

Each line reached the main thread as a message of its own, between frames. On an emulator of one
core, where a frame of the monitor took 50 to 100 ms, that paced the reading to the frames: opening
the monitor took 47 to 50 s to show the whole sweep kept, and at 8× the reading never caught up with
the playhead, so the past stood still (Evidence).

## Decision

- **The monitor reads, takes each line in and copies what it shows on one thread of its own**, which
  each `MonitorViewModel` keeps for as long as it lives: the live waveforms (`liveWaves`) and the past
  played back, moments dragged to included (`RecordingPlayer`). The main thread only sets or shows
  what it is given; a snapshot or moment it has not taken by the time the next is made is passed over.
- **That thread runs at the main thread's priority**, set from it each time the monitor comes on
  screen. While the app is in front the operating system raises the main thread to nice -10, and
  RenderThread to -4 or -10, and leaves `Dispatchers.IO`'s threads at 0 (`ps -T` and the probe below
  on an API 37 emulator, 2026-12-10). So where the monitor keeps a single core busy, a reader on
  `Dispatchers.IO` gets what those two leave; at the main thread's priority it gets the share the
  reading had on the main thread, without waiting behind its frames. `Process.setThreadPriority`
  throws `SecurityException` where the process may not use a priority
  (developer.android.com/reference/android/os/Process, read 2026-12-10); there the process may set
  any of its threads as high as nice -20 (`Max nice priority 40` in `/proc/<pid>/limits`), and the
  reading thread was seen at -10. A priority refused is logged and leaves the thread as it was.
- **Capture comes first, and the reading thread does not delay it.** Capture's own threads, the one
  that stamps each frame as it arrives and the one that writes and syncs, run at nice 0 in the same
  process, below the reader. On one core, with the fake sensor recording and the monitor replaying at
  8×, frames were stamped and written about as late with the reader at -10 as at -4 or 0, within the
  spread between runs, and as in each run's own 10 s on Main before the monitor opened; as the monitor
  opens they were stamped and written sooner at -10, its burst of reading being over sooner; and in
  every case sooner than when the reading ran on the main thread (Evidence).
- **A moment of the past is copied at most once a frame**, a sixtieth of a second of real time: within
  a frame of the last moment copied, a line the playhead reaches before the frame ends is taken in to
  be copied with the next, and otherwise the next waits for the frame to end. So what is shown is at
  most a frame behind the playhead.
- **At live a snapshot is still made only once the reader has caught up with the file**, which it
  looks at every 20 ms, so at most 50 a second; the sensor sends about 8 lines a second.
- **Opening the monitor starts its shorter read first**, so that on the one thread the traces fill
  from it before the whole is read.
- **A finished recording's heart-rate and RR history is copied out where it was read**, on
  `Dispatchers.IO`, rather than on the main thread once read. That read stays on `Dispatchers.IO`, at
  its own priority: it is one long read with a bar that shows how far it has got, not work for each
  frame.
- **The player tells of a file it cannot read on its reading thread**, as it already told of a
  segment it passes over; the view model's error is a `StateFlow`, which any thread may set.

## Evidence

Measured with a probe kept out of the tree, run as an instrumented test against the debug build, with
the fake sensor and the default traces: the main thread's and every other thread's CPU from their
`schedstat`, each frame's phases from `FrameMetrics`, ART's own count of bytes allocated, and how often
a collector on another thread saw a new snapshot or moment. Each run records for about 2 minutes,
opens the monitor, measures 20 s at live, then plays the recording back at 8× from its start 3
minutes in and measures 20 s of that. API 37 emulators: one of 4 cores and 4 GB, and one of 1 core
pinned to two of the host's efficiency cores, with 2 GB of its 4 GB taken by a ballast, leaving about
0.75 GB. The host was 10 to 93 % busy with other work, so runs of one build differ; each pair below
was run interleaved, minutes apart, on one boot.

One core, about 2 GB:

| | before | after |
| --- | --- | --- |
| Opening: first waveforms | 12.7 s, 17.0 s | 3.4 s, 3.0 s |
| Opening: the whole sweep kept | 47.0 s, 48.7 s | 8.8 s, 8.6 s |
| 8×: moments of the past shown a second | 0, 0 | 14.6, 11.4 |
| 8×: frames a second | 15.5, 11.5 | 15.7, 12.2 |
| 8×: main thread's CPU, ms a second | 412, 488 | 338, 415 |
| Live: frames a second | 16.4, 10.7 | 13.0, 11.9 |

A frame of the monitor took 50 to 100 ms in either build, and the main thread ran 340 to 540 ms a
second: drawing, not reading, is what holds that screen back now.

The first version of this change read on `Dispatchers.IO`. On the one core, in three runs against two
of the build before it on the same boot, it was no better: 20.1 to 22.7 s to the first waveforms
against 19.1 and 19.5, 48.7 to 49.4 s to the whole sweep against 48.6 and 50.3, and no moment of the
past shown at 8× in any. At 8× those threads ran about 60 ms a second more than before the monitor
opened, where the reading thread of this decision ran 136 to 139.

Four cores, 4 GB:

| | before | after |
| --- | --- | --- |
| 8×: main thread's CPU, ms a second | 345 | 285, 292 |
| 8×: of it outside frames | 88 | 27, 44 |
| 8×: moments of the past shown a second | 57 | 46, 48 |
| 8×: allocated, MB a second | 47.8 | 41.8, 41.8 |
| Opening: the whole sweep kept | 0.86 s | 0.81 s, 0.73 s |
| Live: main thread's CPU, ms a second | 238 | 217, 234 |

Earlier runs of the build before, with the host busier, gave 416 and 685 ms a second of main thread
at 8×, 100 and 123 of it outside frames, and 42 frames a second in the busier; the version on
`Dispatchers.IO` gave 333 and 372, and 31 and 34. Frames ran at 58 to 60 a second in every run on four
cores but that one. Fewer moments of the past are shown a second than before, at most one a frame,
and so fewer copied.

Capture, on one core with the fake sensor recording and the monitor replaying, the reading thread's
priority set by the probe, not the app, in runs interleaved on one boot. "Stamp to written" is from a
frame's stamp, `mono_ns`, to its line appearing in the file, seen through a `FileObserver` on a thread
at nice -19; "due to stamp" is from when the fake sensor's replay had an ECG or accelerometer frame
fall due to its stamp. The fake's frames are taken on capture's intake thread, woken by kotlinx's
`DefaultExecutor`, both at nice 0; a real sensor's come through the SDK's threads. The 99th percentile
and the longest, in ms, two runs each but where one is given:

| Reading | 8×: stamp to written | 8×: due to stamp | Opening: stamp to written | Opening: due to stamp |
| --- | --- | --- | --- | --- |
| On the main thread, before | 193 / 239, 93 / 151 | 169 / 177, 65 / 128 | 197 / 320, 134 / 187 | 116 / 251, 111 / 198 |
| Own thread, nice -10 | 38 / 44, 42 / 69 | 75 / 91, 50 / 64 | 104 / 120, 93 / 119 | 53 / 93, 42 / 73 |
| Own thread, nice -4 | 49 / 74, 40 / 44 | 57 / 60, 47 / 72 | 144 / 269, 114 / 170 | 76 / 93, 58 / 176 |
| Own thread, nice 0 | 30 / 129 | 61 / 69 | 172 / 192 | 84 / 129 |

In the same runs' 10 s on Main before the monitor opened, stamp to written was 65 to 225 ms at the
99th percentile and due to stamp 49 to 104. At -4 the monitor showed the whole sweep after 15.4 and
22.4 s of opening, against 8.4 and 7.7 at -10, and kept up at 8× as well; at 0 after 36.7 s in one
run, and not within the probe's 60 s in the other, which ended it there. Capture's two threads forced
to nice -12, above the main thread, did no better than in the runs at -10 interleaved with them: at
8× stamp to written 37 and 29 ms at the 99th percentile against 11 and 11. There `CaptureWrites`
timed a write call at 10 to 30 ms on average and up to 185 ms in every run, the minute before the
monitor opened included, so on that emulator the storage, not the processor, sets how late a line is
written.

On the one thread the monitor's two reads as it opens no longer ran side by side, as they had on
`Dispatchers.IO`. The reader suspends only once it has read to the file's end, so once the shorter
read had been shown and was waiting to look at the file again, the whole one held the thread until it
had read all it keeps, and until then the traces showed nothing newer than the file held as the
monitor opened. Found by a review of the code, and shown on the JVM by `LiveWavesTest`, reading on a
thread of its own: with 4,000 s of ECG kept and a second written once the shorter read had been
shown, the whole read took 327 and 265 ms in two runs, and nothing was shown before it ended. The
whole read now yields the thread after each line it takes in; in the same test it took 266 ms, and
483 ms with the rest of a build running beside it, and the second written was shown before it ended
in both. Not measured on an emulator: by the tables above the traces showed nothing new for about
5 s on one core and under 1 s on four, which is inferred from the times to the first waveforms and to
the whole sweep, not seen.

## Rejected

**Reading on `Dispatchers.IO`**, the shared pool, as the first version of this change did. On four
cores it freed the main thread as well, but on one core its threads ran below the main thread and
RenderThread while the monitor kept that core busy, and the readings were as late as before.

**A higher priority than the main thread's.** The reading would then take the core from the frames
whenever a burst of lines comes, as when the monitor opens; at the main thread's priority it shares
the core as the reading did before, and the main thread no longer queues its frames behind it.

**`THREAD_PRIORITY_DISPLAY`, -4**, the "standard priority of system display threads, involved in
updating the user interface", where Android's reference says of -10, `THREAD_PRIORITY_VIDEO`, that
"applications should not normally change to this priority"
(developer.android.com/reference/android/os/Process, read 2026-12-10). Measured, -4 delayed capture no
less than -10 and opened the monitor two to three times slower; the reading thread takes -10 only by
matching the main thread, which the operating system raises there while the app is in front.

**The default priority, 0**, that of capture's own threads: no kinder to capture than -10, and the
monitor took 37 s or more to open.

**Snapshots that share the model's arrays rather than copy them.** The model only ever appends, so a
snapshot could hold a view of the arrays as they stood, and copy nothing. But a `TraceSnapshot` hands
out whole arrays, which every trace, scale and readout indexes from its start, so each of them would
change, and a view kept by the screen would hold on to arrays the model has moved past. Off the main
thread and at most once a frame, the copying no longer holds up the screen; it still allocates, at
the rates above.

**Pacing the copies by the display's own frames**, from `Choreographer`, rather than by a sixtieth of
a second. The player is plain Kotlin, played on a test's clock without a screen, and a screen that
draws faster than 60 Hz draws a moment twice, which costs a redraw but no copy. The sweep's cursor
runs a second behind the newest sample (`Sweep.DISPLAY_LATENCY_NS`), so a moment shown a frame late
draws the same.

**A second reading thread for the whole read as the monitor opens**, at the same priority, so that
the shorter read keeps following the file. On one core the two reads would then share it from the
start, and the shorter would fill the traces later; and while both read, the reading would take two
shares of the core to the main thread's one, where every measurement above, capture's among them,
was of one. Yielding the one thread after each line keeps the shorter read first and the reading's
share as it was. Not measured.

## Open

**Whether capture's own threads should run above the screen's.** The thread that stamps frames as
they arrive and the one that writes them run at nice 0, below the main thread and RenderThread at -10
while the app is in front, and below this reading thread; with only Main on screen, on one core, a
frame was stamped up to about 100 ms late and written up to about 225 ms after its stamp at the 99th
percentile. Raising both to -12 made no difference on the emulator, whose storage held each write
for 10 to 30 ms on average, so whether a phone's would is for a measurement on the test phone. It is
a change to capture, and capture's to decide.

## Consequences

- The main thread composes and draws the monitor and sets what it is given. Drawing itself is
  unchanged, and still allocates two `Path`s a trace a frame and walks every heart-rate and RR value
  of a row's history (`docs/backlog.md`, "Measure the monitor's work and take it off the main
  thread").
- The capture service's own reader of the running segment still takes its lines in on the main
  thread; that is the service's, in the entry that proves a recording holds up on a constrained
  emulator.
- Each `MonitorViewModel`, the running recording's and the viewer's, keeps a thread, idle while its
  monitor is not on screen, and closes it with itself.
- As the monitor opens, the whole of what is kept is read a line at a time, yielding the thread after
  each, so the shorter read goes on following the file meanwhile and the traces with it (Evidence).
  The shorter read yields to nothing, so it is still read first, and there is still one reading
  thread at the main thread's priority.
- `RecordingPlayerTest` checks that a past whose lines come every 1.25 ms at 8× is shown at most once
  a frame and never more than a frame behind the playhead; without the limit it was shown 801 times
  in a second.
