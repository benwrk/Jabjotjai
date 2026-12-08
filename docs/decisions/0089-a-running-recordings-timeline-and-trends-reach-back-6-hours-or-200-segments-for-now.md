---
number: 0089
title: "A running recording's timeline and trends reach back 6 hours or 200 segments, for now"
status: Accepted
component: app
area: ui
date: 2026-12-08
---

# 0089 — A running recording's timeline and trends reach back 6 hours or 200 segments, for now

Corrected: the measurement this entry said was being made has been made. Opening a 494 MB night took
about 14 s on an emulator limited to a budget phone's resources, from which a budget phone is estimated
to take 72 to 99 s. Whether that is too slow, and so whether the replacement below is built, waits with
the rest of the work for cheap phones until the owner has discussed it.

## Context

A recording resumed after the app was stopped goes on in a new segment whose header names the one it
continues (decision `0013`). `docs/spec.md` 0.6 has the running recording's heart-rate and RR rows reach
back through those earlier segments (item 1), and its timeline run from the start of its first segment
(item 4). To have them, the capture service reads the earlier segments again whenever a recording
resumes, before its timeline is whole.

The code follows the chain back only as far as the first segment that started more than 6 hours before
the running one (`TREND_HISTORY_NS`), or for 200 segments (`MAX_EARLIER_SEGMENTS`, in
`earlierSegments`). So a night resumed in its first hour and again after six loses its start, on the
timeline and in the heart-rate and RR rows, until it has stopped; viewed once finished, a recording is
read whole (`readRecordingTrends`). The bound is
there because reading is not free: on the test phone (Galaxy S25) reading went at 60 to 70 MB a second
(2026-11-27, in `EarlierTrends.kt`), so six hours, about 220 MB, takes 3 to 4 s. Nothing has measured a
budget phone.

Placing an earlier segment on the running one's clock guesses whether the device restarted between them:
their wall and monotonic clocks differing by more than 60 s is taken for a restart (`clockShiftNs`). A
device's clock set by more than that without a restart would therefore misplace an earlier segment. A
count of start-ups in the header would replace the guess, but `Settings.Global.BOOT_COUNT` also counted a
restart of only Android's system process on an API 37 emulator, and the app keeps that count beside the
segment it remembers, not in the header (`StartUp`, decision `0058`).

## Decision

- **For now, how far back a running recording reaches stays as built**: to the first earlier segment
  that started more than 6 hours before the running one, or 200 segments back, whichever comes first,
  for its timeline and its heart-rate and RR rows alike. A finished recording is read whole.
- **The restart guess stays at 60 s**: two segments whose clocks differ by more than that are taken to
  have a restart between them.
- **The replacement planned is to read the earlier segments as they are needed**: newest first in the
  background, and at once when the timeline is scrubbed into one not yet read, for the running
  recording's monitor and the viewer alike, so that neither waits for the whole before showing the part
  in view, and the running recording's reaches back to its start. It is to be built if a measurement
  on a constrained emulator says reading the earlier segments is too slow for a budget phone.

## Rejected

**Reading the whole recording at every resume**, with no bound. A night resumed late reads every earlier
segment again before its timeline is whole, about 3 to 4 s for every 6 hours on the test phone, more on a
slower phone, at every resume.

**Keeping each segment's heart-rate and RR values beside it now**, as kept derived output (decision
`0087`), so that a resume reads those rather than the raw files. It is a derived file to write, version
and keep in step with its segment before anything shows it is needed, and reading as needed would make
it unnecessary.

## Consequences

- The backlog's "Decide how far back a resumed recording's timeline reaches" is done, and `docs/spec.md`
  0.6 says the bound. The replacement is the backlog's "Read a running recording's earlier segments as
  they are needed, if a budget phone reads them too slowly".
- `EarlierTrendsTest` pins the 6 hours for a running recording and their absence for a finished one, and
  now the 60 s of the restart guess too.
