---
number: 0114
title: "Played back, a segment's waveforms start afresh at its start, as at live"
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0114 — Played back, a segment's waveforms start afresh at its start, as at live

Amends: `0107`

Amended by: `0118`

## Context

Decision `0107` works a waveform's automatic gain out from the samples received by the moment shown
alone, so that a moment is drawn at the same step at live, played back and jumped or dragged to
(`docs/spec.md` 0.13 item 77).

At live the monitor reads the waveforms from the running segment's file alone, so a resumed segment
starts with none before it. The past reads every segment of a recording into one `MonitorModel`, on
from one segment into the next across the interruption between them, and a segment's header did not
clear the waveforms. Only a sensor clock that goes back did, and the sensor's clock runs on across a
short interruption unless the sensor shut down (`docs/raw-format.md`, "Three clocks"). So for up to
16 s after a resume that followed an interruption shorter than that, the gain played back was judged
from the earlier segment's last samples as well. A review found it, with a test that
`RecordingPlayerTest` now keeps: one segment loud, its R and S waves ±1.75 mV, from 100 to 160 s, and
the segment resumed from it at 165 s quiet, ±0.4 mV, in a row 25 mm tall. At 168 s live drew
10 mm/mV, and the same moment dragged to drew 5.

Played back, those last seconds were also drawn left of the interruption once the next segment had
started, beside samples that live never showed with them.

## Decision

**A segment's header starts its waveforms afresh**: their samples, their recorded gaps and the arrival
delays that time their sweep, in `MonitorModel`, wherever its lines are read. At live this changes
nothing, the header being the file's first line. Played back, the earlier segment's last seconds show
while the moment shown lies in the interruption and go once the next segment starts, which then
starts with nothing before it, as at live, and its gain is judged from its own samples.

## Rejected

**Narrowing `0107`'s claim** to the moments more than 16 s after a resume that followed a short
interruption, keeping the earlier segment's last seconds drawn beside the next. The step at such a
moment would then depend on whether it was watched live or played back, which `0107` set out to end.

**Judging the gain from the running segment's samples alone, while still drawing the earlier
segment's last seconds.** Those would be drawn at a gain worked out without them, and clipped where
they were louder, as in the case above, and each snapshot would have to carry where its segment's
samples start, for the ECG and for each of the accelerometer's axes.

## Consequences

- Played back, the moment a resumed segment starts clears the earlier segment's waveforms from the
  screen, as they are not there at live.
- A resumed segment's sweep is timed from its own frames' arrival from its start, as at live, rather
  than by the least delay seen in the earlier segment's last 30 s.
- `docs/spec.md` 0.13 item 77 says so.
