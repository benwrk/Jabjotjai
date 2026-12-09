---
number: 0111
title: 'A starting segment keeps the one remembered before it until its first minute, and recovery deletes a file with no first line'
status: Accepted
component: app
area: capture
date: 2026-12-09
---

# 0111 — A starting segment keeps the one remembered before it until its first minute, and recovery deletes a file with no first line

Amends: `0058`

Corrected: a segment remembered again so cannot be looked at as any other where a resume of it was what
was killed. The capture service the operating system re-created and the watchdog then said nothing,
where its stop had been said, as though it had resumed, or said that earlier stop again as though new.
It is marked when the resume starts, and said as a resume whose file cannot be made is: "It could not
be resumed" (`docs/spec.md` 0.13 item 79). Found by a review, and seen in a test on an API 37 emulator
on 2026-12-09.

## Context

Decision `0058` remembers a new segment before its file is made, so that a kill between the file's
header and remembering it cannot leave two segments continuing one, and has a resume that cannot make
its file remember again the segment remembered before it. A process killed between the two, after the
new segment is remembered and before its file holds its first line, was left to recovery, which read
it wrongly:

- **With no file yet**, it forgot the new segment as one never made, and with it the recording before
  it: nothing was offered, and the watchdog, finding nothing, said nothing.
- **With the file made and still empty**, it took the new segment for a stopped one, wrote an ending
  note beside it and offered it; resumed, the recording would have gone on from a segment holding
  nothing.

Read from the code when resuming was reworked on 2026-12-05, and reproduced in a test on an API 37
emulator. The stretch runs from remembering the segment, on the main thread, through arming the
watchdog, whose call into Android's system process waited a minute while that process hung on an
emulator on 2026-12-05 (`docs/backlog.md`, "Split CaptureService and narrow Capture"), to the capture
thread writing the header. A force-stop or the operating system can end the process anywhere in it.

## Decision

- **The segment remembered before a new one is kept beside it** until the new one's first minute,
  when the capture loop notes that it is still capturing, or its end if that comes sooner. It is
  written in the same commit as the new segment, under keys of its own. By the first minute the header
  has long been synced: the raw file is synced within about two seconds of a write (`RawWriter`).
- **Recovery takes a remembered segment whose file is missing or holds no complete first line for one
  never made**, as `0058` takes a start that failed. Such a file holds nothing recorded and is deleted,
  as a start that cannot write its header deletes its file (`SegmentCapture.startIn`); the segment kept
  beside it is remembered again, and looked at as any other. With none kept, nothing is remembered, as
  before.
- **The capture service no longer remembers the earlier segment again itself** when the new one's file
  cannot be made. Recovery does it in the look that follows to say how the start ended, so a start that
  failed and a process killed while starting go the one way.

## Rejected

**Dropping the earlier segment once the header is written.** A power cut in the second before the
first sync could leave the file empty and the earlier recording forgotten. Keeping it to the first
minute costs nothing more, since the capture loop writes there each minute anyway.

**Keeping only the segment the new one continues.** A failed New recording already leaves the
recording offered before it on offer (`0058`); a kill does the same. And the header that names the
segment continued is the line that is missing.

**Leaving the empty file and offering the earlier recording all the same.** The file could only be
listed as a recording that cannot be read, a row with nothing behind it, as `0058` found when it had a
start that cannot write its header delete its file.

## Consequences

- `docs/spec.md` 0.13 item 79 says so.
- `ResumableRecordingTest` checks both cases on an API 37 emulator, remembering the new segment as the
  capture service does (`RunningCaptureStore.starting`) and looking as recovery does after a kill.
- A reader deletes a file in the raw directory, the second place after `SegmentCapture.startIn`, and
  only one with no complete first line: nothing that was ever a line of a recording.
