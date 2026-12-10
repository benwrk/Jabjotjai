---
number: 0022
title: 'Name things by what the user records, and move the raw format to 2.0 to match'
status: Accepted
component: app
area: storage
date: 2026-11-28
---

# 0022 — Name things by what the user records, and move the raw format to 2.0 to match

Amends: `0020`
Amended by: `0133`

## Context

By 0.8 the code, the docs and the screens used several words for each thing. The raw format's
`session` named one file, while `AGENTS.md`'s "session type" meant everything from Start to Stop;
"capture" meant a file in some places (`docs/spec.md` 0.3: "a resumed capture is a new file") and
the whole resumed run in others (0.6); "strap" and "sensor" each named the Polar H10 about 200
times; and "phone" named a device that may be a tablet. Main, the new list of recordings, needed
one word for what the user sees, and files were to stay out of sight unless asked for.

Polar's own words, read on 2026-11-28 through a fetching agent:

- The H10 is a sensor, and the strap a separate part: "Polar H10 heart rate sensor", whose box
  holds "Polar H10" and "Polar Pro Strap" (polar.com/en/sensors/h10-heart-rate-sensor); "Keep the
  sensor attached to the strap during data transfer" (github.com/polarofficial/polar-ble-sdk,
  README).
- Polar's "recording" is data kept in the sensor: "The SDK offline recording makes it possible to
  record data into Polar device internal memory" (polar-ble-sdk,
  documentation/SdkOfflineRecordingExplained.md); the H10's is its "internal recording"
  (documentation/products/PolarH10.md), and its memory holds "One session, up to 30 hours"
  (polar.com H10 page).
- Polar names no gap; it says "Connection drops on H10" (README) and "the BLE connection is lost"
  (SdkOfflineRecordingExplained.md).
- The SDK names no word for the phone: "terminated by the phone application"
  (documentation/KnownIssues.md). The SDK's `deviceId` is the sensor's.

The app had not been published when this was decided, so the raw format could change its field
names; the files already on the test phone, all 1.x, stay readable through the 1.x decoder
(decision `0006`).

## Decision

**The words:**

| Word | Means |
| --- | --- |
| recording | What the user starts and stops, with every segment it was resumed into. The only unit the user sees. |
| segment | An uninterrupted stretch of capturing, from Start or a resume until it stops or the app is stopped. One raw file today. |
| chunk | Not yet used: a fixed-length piece of a segment, one file each, should segments be cut into files of a set length. A boundary between chunks is never a gap. |
| capturing | The act of recording, as in `CaptureService`; not a unit. |
| sensor | The Polar H10. |
| strap | Only the band the sensor attaches to. |
| device | The phone or tablet the app runs on. |
| operating system | What the device runs, for what it does: "the operating system may stop an overnight recording". "Android" stays only as the platform's name: its versions, documentation and API. |
| gap | Any time not recorded. |
| dropout | The connection lost, or a stream failed, while the app went on capturing; stored as `gap` records. |
| interruption | The app stopped and later resumed: the time between two segments. |
| bin | Where deleted recordings go for 30 days (decision `0020`); lowercase in running text. |
| line, record, frame, sample | One line of a raw file; what a line holds; one ECG, accelerometer or heart-rate record as the sensor delivered it; one value in a frame. |

Polar's own recordings, kept in the sensor, are always called "the sensor's internal recording".

**Raw format 2.0** renames the fields that said otherwise: the header's `session` becomes `segment`
and `phone` becomes `device`; the `device_info` event, which carries the sensor's Bluetooth Device
Information, becomes `sensor_info`; and the ending note's `session` becomes `segment`. Nothing
else changes. Files written in 1.x keep their schema, and the 1.x decoder renames their fields as
it reads them.

**On screen**, the user sees recordings, never files: interruptions and the time they lost, not
how many files a recording has; and the files only on a recording's page, behind a section that
stays closed until opened.

**The bin** replaces the trash of decision `0020`: deleted recordings go to `files/bin/`, each
beside a `deleted.json` that says when.

## Rejected

**"Session" for the recording.** The 1.x files keep using it for one file, and Polar uses it for
what the H10's memory holds, so it would mean three things.

**"Session" or "recording" for a file, under another word for the whole.** "A session made of
recordings" reads backwards: "Recording since 18:28" names the whole.

**"Segment" for one file.** Cutting segments into files of a set length would make one night some
500 segments, and "segment" would stop meaning a stretch without a gap.

**"Strap" for the H10**, though the screens used it: Polar's strap is a separate part.

**"Phone"**: the device may be a tablet. **"System"** for the device: its operating system and its
hardware would share one word ("the system stopped the app", "the system's battery"). **"Device"
for the sensor**, as Polar's SDK has it: "device" was then free for the phone or tablet, and the
SDK's word is translated where the app takes the sensor's id.

**"Trash"**: the app's text is in British English.

**"Gap" alone**, with no word for its causes: an interruption and a dropout are found, counted and
fixed differently.

**Keeping the 1.x field names in 2.0.** The code and the newest format section would have kept
using "session" for a segment and "phone" for the device.

## Consequences

- `AGENTS.md` lists the words, and `docs/raw-format.md` gains a 2.0 section; the 1.x sections keep
  their wording.
- Every reader goes through the decoder for the file's major, so a 1.x file reads with the new
  names; a quick filter that matches the text of a line must match both spellings, or not depend
  on the renamed fields.
- Decisions written before this keep their words; read "capture" in them as recording or segment,
  as the context says.
