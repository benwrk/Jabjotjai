# The H10's ECG loses whole frames while connected, and the SDK spreads the next frame over the hole

Whether the small jumps in the ECG's sensor timestamps that
`the-h10s-ecg-and-rr-against-polars-specification.md` counts as samples lost without a record lose
samples, or only step the clock. Read on 2026-12-09 from every recording kept outside the
repository: 202 segments from 2026-11-27 to 2026-12-08, 199 of them with ECG, one H10 with firmware
5.0.0, SDK 9.0.0, schemas 1.0 to 2.1. Times are Bangkok's, UTC+7. The scripts, their logs and the
SDK's disassembled classes are kept with the recordings (`analysis/ecg-jumps/`), not in the
repository.

## What was found

- **Every jump is samples lost, a whole number of frames at a time.** 47 ECG frames, in three
  segments, each stamped by the SDK across its own time and that of 1 to 9 frames before it that never
  reached the SDK's parser: 115 frames lost, 8,395 samples, 64.6 s. Across all 11 spans they fall in,
  the heart-rate stream's own RR intervals match the samples' stamps and not their count. None is the
  sensor's clock stepping.
- **The hole lies wholly before the stretched frame.** Its 73 samples are contiguous at the sensor's
  rate and end at the frame's own timestamp; the SDK's stamps spread them evenly back to the frame
  before, so sample j of a frame after k lost frames is stamped (72 − j) × k periods early: the first
  by k × 0.554 s, the last not at all. The steps of 2 to 10 periods between its samples are that
  spreading, not 1 to 9 samples lost between each pair.
- **This corrects the earlier note's count.** Its 4,453 samples are the 37 stretched frames whose
  samples are 2 to 4 periods apart (1 to 3 frames lost, 61 frames). The other 10, 5 to 10 periods apart
  (4 to 9 frames lost, 54 frames, 3,942 samples, all in `e9b0`), a break-finder at four periods counts
  as 73 breaks each, one per sample, though no record marks them either.
- **The accelerometer lost frames in the same seconds**, stamped the same way: 95 stretched frames in
  the same three segments, 1,055 frames lost, 37,980 samples, about 189 s. No other segment has any,
  in either stream.
- **No frame's stamps step by part of a frame while connected.** Of 572,108 ECG frames stamped from
  the frame before them, 572,061 span 0.95 to 1.05 of a frame's time and the 47 span 2 to 10 frames'
  time to within 0.001 of a whole number; none falls between, and none spans less. Of 1,792,131
  accelerometer frames stamped so, 1,792,036 span 0.95 to 1.05 of a frame's time and the 95 span 2 to
  154 frames' time, to within 0.1 of a whole number.

| Segment | When | ECG frames stretched | ECG frames lost | ECG samples | Accelerometer frames lost | Accelerometer samples |
| --- | --- | --- | --- | --- | --- | --- |
| `20261128T121407Z-ea1f` | 28 Nov 19:36:45 | 1 | 1 | 73 | 11 | 396 |
| `20261129T191645Z-e9b0` | 30 Nov 09:27:02 to 09:35:20 | 40 | 106 | 7,738 | 926 | 33,336 |
| `20261201T084344Z-5946` | 1 Dec 15:51:13 to 15:51:15 | 6 | 8 | 584 | 118 | 4,248 |

Frames lost per stretched ECG frame: 1 in 21 of them, 2 in 8, 3 in 8, 4 in 5, 5 in 2, and 7, 8 and 9
once each. The raw files themselves, read line by line around `5946`'s six and `e9b0`'s frames of 9,
7 and 8 lost, hold the same: 73 stamps a frame, evenly 2, 3, 8, 9 or 10 periods apart, the step from
the frame before equal to the steps within.

## How the SDK stamps a frame

The documentation read does not say. `documentation/TimeSystemExplained.md` (polar-ble-sdk, master,
read 2026-12-09) says only that for streams such as ECG and the accelerometer "the timestamp is added
to the data stream", and nothing of which sample a frame's timestamp belongs to, how the others are
worked out, or of frames lost. A search of the SDK's issues on 2026-12-09 found none about an H10
losing frames; issue #387, "Multiple EcgData at one timestamp", was its reporter's two devices' streams
mixed. So this is from SDK 9.0.0's bytecode (`javap -c` on `polar-ble-sdk-9.0.0.aar`'s classes, run
2026-12-09), which matches the Kotlin at the repository's `9.0.0` tag
(`sources/Android/android-communications/library/src/main/java/com/polar/androidcommunications/api/ble/model/gatt/client/pmd/model/PmdTimeStampUtils.kt`,
read 2026-12-09 through a summary of the page):

- **`BlePMDClient.processPmdData`** builds each frame with the timestamp of the last frame of its
  stream the SDK parsed (`previousTimeStampMap`, 0 if none), then stores this frame's timestamp
  there, then parses and emits it. If building the frame throws, it logs the error and returns
  before storing. `reset()`, which ends the streams with `BleDisconnected`, empties the map, and a
  "Stop command from device" removes the stream's entry.
- **`PmdTimeStampUtils.getTimeStamps(previous, frame, n, rate)`**: with a previous timestamp,
  `delta = (frame − previous) / n`, and sample k, for k < n − 1, is stamped `rint(previous + delta ×
  (k + 1))`; without one, `delta = 1e9 / rate` and the samples are worked back from the frame's
  timestamp. The last sample is always the frame's own timestamp. All in `double`, which fits the
  earlier note's stamps on multiples of 128 ns.

So a frame's own timestamp is its last sample's, and a frame that never reaches the parser leaves the
previous timestamp two or more frames back, so the next frame's samples are spread over both. Nothing
on that path counts frames. A frame's first stamp can step with no sample lost only if the sensor's
own frame timestamp steps, or if a frame is parsed and then not written, which leaves the previous
timestamp at a frame that is not in the file.

The file says which previous timestamp the SDK used: the frame's first stamp less one step. In every
ECG and accelerometer frame but each segment's first and the first after each of the 15 dropouts, it
was the last stamp of the line before, to within 2 µs: no frame reached the SDK's parser and was
then lost on the way to the file. The 15 after dropouts were stamped from the nominal rate, as after
`reset()`.

## The tests

Stretched frames with fewer than 7 clean beats between them were taken together, never across a
dropout: 11 spans covering all 47. R peaks were found in the ECG with the training analysis's
detector, copied unchanged (`the-h10s-ecg-and-rr-against-polars-specification.md`, "RR intervals").

**1. RR across each span.** R_a is the last R peak before the span and R_b the first after it, both
in frames stamped from the frame before. Between them: `t_ns` is the samples' own stamps; count is the
samples counted, at the rate the normal frames around them give (130.037 to 130.051 Hz); RR is the sum
of the heart-rate stream's `rr_1024` between the same two beats, found by matching 11 to 16 beats each
side against the beats chained from `rr_1024` (the best match missing by a median of 1.7 ms or less,
the next best by 2.9 ms or more). Lost samples give `t_ns` = RR and count = RR − lost; stamps stepping
with nothing lost give count = RR and `t_ns` = RR + jump.

| Segment | Span from | Frames | Lost | RR, s | `t_ns`, s | Count, s | `t_ns` − RR, ms | Count − RR, ms | Count + lost − RR, ms | Beats in the ECG / in RR |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `ea1f` | 19:36:45 | 1 | 1 | 1.662 | 1.662 | 1.101 | +0.2 | −561.1 | +0.2 | 1 / 1 |
| `e9b0` | 09:27:01 | 6 | 14 | 20.432 | 20.431 | 12.572 | −0.7 | −7,860.1 | −0.8 | 15 / 25 |
| `e9b0` | 09:27:17 | 1 | 5 | 4.174 | 4.175 | 1.368 | +0.8 | −2,806.0 | +0.9 | 1 / 4 |
| `e9b0` | 09:29:22 | 4 | 8 | 11.457 | 11.455 | 6.964 | −2.4 | −4,493.3 | −2.3 | 6 / 14 |
| `e9b0` | 09:29:53 | 11 | 23 | 32.075 | 32.076 | 19.165 | +0.9 | −12,910.6 | +1.1 | 22 / 41 |
| `e9b0` | 09:30:12 | 1 | 3 | 2.959 | 2.959 | 1.275 | −0.1 | −1,684.2 | −0.1 | 1 / 3 |
| `e9b0` | 09:30:29 | 2 | 2 | 3.970 | 3.970 | 2.847 | −0.1 | −1,122.8 | −0.1 | 3 / 5 |
| `e9b0` | 09:32:58 | 4 | 6 | 11.772 | 11.772 | 8.404 | −0.1 | −3,368.4 | −0.1 | 9 / 14 |
| `e9b0` | 09:35:04 | 9 | 38 | 31.073 | 31.072 | 9.740 | −1.3 | −21,333.6 | −1.2 | 12 / 41 |
| `e9b0` | 09:35:20 | 2 | 7 | 6.477 | 6.475 | 2.545 | −1.8 | −3,931.4 | −1.7 | 3 / 8 |
| `5946` | 15:51:13 | 6 | 8 | 13.592 | 13.592 | 9.102 | +0.4 | −4,490.0 | +0.6 | 15 / 23 |

In all 11, `t_ns` matches RR within 2.4 ms and the count falls short by the frames lost, within
2.3 ms: samples lost, in every one. The ECG holds 88 beats across the spans where RR has 179, 91
fewer, as beats falling in the holes would make it. RR itself lost no interval across any span, or its
sum would fall short by whole beats, though its records arrived up to 8 s apart there.

**2. The waveform at each hole.** The step from the last sample before a stretched frame to its
first is a median 7.1 times the median step between samples within 5 s of it, and over 5 times in 29
of the 47; at 1,863 normal frame boundaries in the same stretches, a median 1.0 times, and over 5
times in 12%. A QRS inside a stretched frame has the shape of the clean beats around it, sample for
sample: correlation 0.79 to 0.999, median 0.976, against 0.35 to 0.79 for those beats squeezed to half
their width, as samples taken at every other period would show, and higher unsqueezed in 31 of 31.

**3. Beats inside the stretched frames.** The 31 R peaks inside them, timed by the SDK's stamps, miss
the beat the heart-rate stream puts there by 29 to 397 ms, median 180; timed as contiguous samples
ending at the frame's own timestamp, by 0.005 to 3.3 ms, median 0.55.

**4. The accelerometer.** If the sensor's clock had stepped, both streams' stamps would step by the
same time. Across the 11 spans the accelerometer's frames lost add 1.8 to 31.5 s and the ECG's 0.56 to
21.3 s, different in every span: 1.97 against 0.56 s in `ea1f`, 21.2 against 4.5 s in `5946`, and in
one span of `e9b0` 1.79 against 3.37 s. Each stream lost its own whole frames, the accelerometer far
more of them.

## When it happened

- **`ea1f`**, 28 November at 19:36:45, 13 minutes after a dropout; **`5946`**, 1 December from
  15:51:13 to 15:51:15, with no dropout or connection event within 15 s; **`e9b0`**, 30 November from
  09:27:02 to 09:35:20, among five dropouts of 24 to 51 s with their records, across three of which the
  sensor's clock went back. No stretched ECG frame has a dropout record or a connection event within
  15 s of it.
- **`a207`**, 12 December from 20:13:07 to 20:14:22 (seen on 2026-12-12, schema 4.0): 10 ECG holes
  (11.3 s) and 14 accelerometer holes (35.4 s), with no `disconnected` or `stream_error` record, which
  the app's dropout rule, restated outside the app, counts as 3 dropouts of 41.2 s in all. It fell
  between a strength session and a run, when the wearer is remembered to have walked to a locker room.
  Distance or walls between the sensor and the phone would fit; mechanism unconfirmed. The two other
  0.13.0 runs read lost no frame.
- **Frames came late before each hole.** Measured against the least delay between a frame's last
  sample and its receipt in the minute before, frames arrived up to 9.1 s late in `ea1f`, 29.0 s in
  `e9b0` before 09:27 and 24.6 s in `5946` before the first hole, and the frame after each hole 3.7 to
  23.5 s late (14 holes; `e9b0`'s after 09:28 not measured, its clock having gone back). In `5946`
  each frame after a hole came 0.001 to 0.3 s after the one before it, where frames are taken 0.56 s
  apart, and 20 s after the last hole frames came 0.03 s late. The heart-rate records were held back
  too, up to 6.1 s apart in `ea1f` and 7.7 s in `5946`.
- **Where the frames were dropped is not known**: in the sensor, on the radio link, in the operating
  system's Bluetooth stack, or as frames the SDK failed to parse. Mechanism unconfirmed. The app gives
  the SDK no logger (`setApiLogger` appears nowhere in it), so a frame the SDK failed to parse would
  leave no trace. To tell next time: Android's developer option "Enable Bluetooth Host Controller
  Interface (HCI) snoop log", which "Captures all Bluetooth HCI packets in a file stored at
  `/sdcard/btsnoop_hci.log`" (developer.android.com/studio/debug/dev-options, read 2026-12-09), shows
  whether the lost frames' notifications reached the phone; the SDK's own log, given a logger, whether
  it failed to parse one.

## For a reader of the raw files

A frame's lost predecessors are found from the file alone: a frame whose own timestamp is r frames'
time after the frame before it, r well over 1, follows round(r − 1) lost frames. The hole runs from the
previous frame's last sample to this frame's first sample placed back from its own timestamp at the
local rate, and that frame's other stamps are the SDK's spreading, its first early by nearly the
hole's length.
Nothing in the files marks it: the format leaves "a jump in sensor timestamps while the stream stayed
connected" to analysis of the raw file (`docs/raw-format.md`, schema 1.0, `gap`). Decision `0126` has
the app's readers find each hole so and count each run of them as a dropout; until then decision
`0064` left "samples lost while a stream stayed connected" out of the dropout count, and the monitor
marked gaps only from `dropout` records.
