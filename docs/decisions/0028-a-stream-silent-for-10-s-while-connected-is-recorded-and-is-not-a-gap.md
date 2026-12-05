---
number: 0028
title: 'A stream silent for 10 s while connected is recorded as it happens, and is not a gap'
status: Accepted
component: app
area: capture
date: 2026-11-30
---

# 0028 — A stream silent for 10 s while connected is recorded as it happens, and is not a gap

Amended by: `0057`

## Context

A gap is opened only when the connection drops or a stream reports an error, and only for a
stream that has delivered before (`docs/raw-format.md`, `gap`). A stream that is started but never
delivers, or stops delivering while the sensor stays connected and reports nothing wrong, leaves
nothing in the file: on 2026-11-27 a recording had no heart rate at all for that reason, and only
the empty reading on the monitor showed it (`docs/backlog.md`).

A silence can also end with nothing lost. In segment `20261127T215128Z-68c3`, on 2026-11-28, the
device received nothing from any stream for 5.1 to 5.5 s, then every frame arrived late with its
sensor timestamps running on.

How far apart frames arrive, measured on 2026-11-30 from each frame's receive time in that night
(8 h 32 min) and a treadmill run (`20261128T151143Z-88c6`, 94 min):

| Stream        | Usual spacing | 99.99% within, night / run | Longest, night / run |
| ------------- | ------------- | -------------------------- | -------------------- |
| ECG           | 564 ms        | 1,966 / 729 ms             | 5,111 / 1,142 ms     |
| Accelerometer | 180 ms        | 1,607 / 302 ms             | 5,154 / 902 ms       |
| Heart rate    | 995 ms        | 2,372 / 1,179 ms           | 5,522 / 1,321 ms     |

The longest of each is the same stall of every stream at once, which lost nothing.

## Decision

- **A started stream that has delivered nothing for 10 s while connected** gets an `event` with
  `event: stream_silent`, its `stream`, and `since_mono_ns`, the receive time of its last frame, or
  of its `stream_started` if it has delivered none. It is written when the 10 s run out, not when
  the silence ends, so a silence that never ends, or one cut short by a crash, is still in the file.
- **Its next frame** is preceded by an `event` with `event: stream_heard` and its `stream`.
- **Neither is a gap.** A silence can end with nothing lost, which a gap would wrongly claim, and
  whether samples were lost is read from the sensor timestamps either side, as for any jump in
  them (`docs/raw-format.md`, `gap`).
- **A disconnection or a stream error ends the watch** on the streams it affects: their gaps say
  what happened, and a stream is watched again from its next `stream_started`.
- **One threshold for every stream**, 10 s: twice the longest silence seen that lost nothing, and
  four times the spacing 99.99% of frames arrived within in either recording.
- Schema 2.1, an additive change (`docs/raw-format.md`).

## Rejected

**A threshold from each stream's own frame spacing**, as the backlog first proposed. The silences
to stay clear of are stalls of the whole connection, the same length on every stream, not a
stream's own rhythm: ten times the accelerometer's spacing is 1.8 s, which the night's stall and
the test sensor's own 1.5 s pause every loop would both cross.

**A gap record for a silence.** A gap says the stream delivered nothing because the connection or
the stream failed; a silence may end with every sample arriving late.

**Writing the silence only when it ends, with both ends**, as a gap is. A stream that never comes
back, or a crash during the silence, would then leave nothing.

## Consequences

- `docs/spec.md` 0.9 says a silent stream is recorded; nothing on screen shows it yet.
- 10 s is two recordings' worth of evidence, from one sensor and one device. A longer stall that
  loses nothing would now be written as a silence and its end, which is still true.
