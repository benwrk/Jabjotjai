---
number: 0086
title: "Over an interruption the monitor says Interrupted, in grey, and its readout says interruption"
status: Accepted
component: app
area: ui
date: 2026-12-08
---

# 0086 — Over an interruption the monitor says Interrupted, in grey, and its readout says interruption

Resolves: `0062`, `0076`

## Context

An interruption is the time between two segments of a recording, when the app was stopped (`AGENTS.md`,
"Words"). Playing a finished recording, or the running one's past, through one, the waveform rows go
blank as it passes (decision `0053`) and the timeline draws it as a dim grey stretch of its line
(decision `0077`). But the top bar's connection, which is the playhead's (decision `0062`), went on
showing the earlier segment's last state, Connected or Disconnected, and the readout under a held finger
gave a waveform row only the time there, and a heart-rate or RR row "gap".

Setting the connection to unknown would show "Waiting for the sensor" in amber, which is wrong for a
recording that is over, so an interruption needed a state of its own. Decision `0062` left that open.

## Decision

- **While the moment shown is in an interruption, the top bar's connection is "Interrupted"**: its tip
  and a screen reader say so, and its icon, the Bluetooth icon struck through that Disconnected shows, is
  grey rather than red. This is in the running recording's past and in the viewer; at live the moment
  shown is never in one.
- **The grey is the monitor's faint grey** (`MonitorColors.Faint`), the darkest in which text on its black
  can be read, not the timeline's own dim grey. That one, the line's grey at 30% over black, stands about
  1.5 to 1 against the black, under the 3 to 1 an icon needs (`docs/rules/ui.md`, `docs/spec.md` 0.13
  item 26, `ContrastTest`).
- **The readout under a held finger says "interruption" with the time** where a row has no sample near
  the finger inside an interruption: the waveform rows, which gave only the time, and the heart-rate and
  RR rows, which said "gap", so that one finger over one stretch reads the same word on every row.
- **An interruption runs from the earlier segment's last line to the start of the one that continues
  it**, as the timeline and Main count it (`docs/spec.md` 0.13 item 59). Between two segments of which the
  later does not continue the earlier, as either side of one that could not be read, is a part that could
  not be read, not an interruption, and is shown as before.

## Rejected

**No connection icon at all over an interruption.** The bar's parts would shift as the playhead passes
one, and a missing icon says nothing a user can ask about.

**The last state, greyed out.** It would still name a connection, Connected or Disconnected, that did not
hold then.

**Amber**, or another colour of its own: amber is for warnings and faults (decision `0043`), and an
interruption is not always one, as decisions `0063` and `0077` keep the timeline's gaps out of amber.

**"Not recording"** for the state: the app's word for the time between two segments is interruption, as
the recording's page and Main say "interrupted".

**The timeline's own dim grey for the icon**, as first asked for: the icon could barely be seen, and
would fail the contrast every symbol on the monitor meets.

## Consequences

- `docs/spec.md` 0.8 item 9 and 0.13 item 46 change, and the backlog's "Decide how the monitor shows an
  interruption between segments in the past" is done.
- The interruptions are worked out from the segments read for the timeline (`interruptionsBetween`, in
  `TimelineGaps.kt`), on the clock the playhead and the readouts are on.
