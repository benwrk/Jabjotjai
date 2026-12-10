---
number: 0076
title: 'The replay banner says only REPLAY and Go to live'
status: Accepted
component: app
area: ui
date: 2026-12-08
---

# 0076 — The replay banner says only REPLAY and Go to live

Amends: `0062`
Resolves: `0062`
Resolved by: `0086`
Amended by: `0133`

## Context

Decision `0062` put a banner across the top of the running recording's chart while it shows the past:
"REPLAY", the playhead's time of day, how far behind live it is ("24m10s behind"), and "Go to live", a
tap anywhere on it going live. The same decision has the top bar's clock give the moment shown, with
the history icon, and the playback bar already gave the playhead's time, counted back from live unless
set to count from the start (`docs/spec.md` 0.2). Using the 0.13 build on the test phone, the owner
saw the moment shown three times over: in the banner, on the top bar's clock and on the playback bar.

`0062` left open the options its backlog entry listed for after it had been used, whether the top
bar's numbers take the muted colours too, and whether the banner is worth its height.

## Decision

- **The banner says "REPLAY" and "Go to live", and nothing else.** The moment shown is the top bar's
  clock's to give, and how far behind live the playback bar's. The banner keeps its place, its height,
  its steel blue and its tap that goes live, and a screen reader hears it as "Replay", a button that
  goes to live.
- **Everything else in `0062` stands as built**: the traces muted in the past, the top bar giving the
  moment shown with the playhead's connection, and the device's battery apart at the bar's end.
- **Its open questions are answered as built.** The top bar's heart rate and other numbers keep their
  colours in the past, and the banner keeps its height. The backlog's other options are not taken: the
  live heart rate shown small beside a replayed one, the waveforms scrolling with a playhead line at
  the right while in the past, and the timeline shaded from the knob to live. On the test phone the
  owner told the past from live without them.

How an interruption between segments shows in the past stays with `docs/backlog.md`, "Decide how the
monitor shows an interruption between segments in the past", as `0062` left it.

## Rejected

**Keeping the moment and how far behind in the banner**, as `0062` had them. The same moment was said
three times on one screen.

**Only the moment, or only how far behind**, in the banner. Each is already on a bar the eye goes to
for it: the moment on the top bar's clock, how far behind beside the timeline it is read off.

## Consequences

- `ReplayBanner` takes only what a tap does; the strings `monitor_replay_at` and the moment and length
  in `spoken_replay` go.
- `docs/spec.md` 0.13 item 46 changes, and the backlog's "Make it plain what on the monitor is live and
  what is past" is done.
