---
number: 0077
title: 'A gap on the timeline is a dim grey stretch of its line, not a break'
status: Accepted
component: app
area: ui
date: 2026-12-08
---

# 0077 — A gap on the timeline is a dim grey stretch of its line, not a break

Amends: `0063`
Resolves: `0063`

## Context

Decision `0063` drew every gap on the monitor's timeline as a break in its line, at least 3 dp wide, in
no colour of its own, and made scrubbing finer as the finger moves up from the line. It left open
whether fine scrubbing is fine enough for a night held upright, whether the speed's tip hides what is
looked for, and whether stretches with nothing in them that are not gaps break the line too.

Using the 0.13 build on the test phone, the owner found a break at the start or the end of the line
read as the line simply ending, and found the finer scrubbing and its tip fine.

## Decision

- **A gap is drawn as a dim grey stretch of the line**, so the line always runs from the recording's
  start to its end or now. Where the gaps are, and the 3 dp they are at least, stay as `0063` has
  them: between segments, across a part that could not be read, and across every dropout.
- **No colour of its own**: amber stays for warnings and technical faults (decision `0043`), as `0063`
  had it.
- **What decision `0078` counts as not recorded is drawn the same way**: the wait for a stream's first
  frame once it has lasted a minute, from the segment's start, and a stream that never delivers while
  another does. A silence that ends by itself is not, nor a wait under a minute.
- **Scrubbing stays as built**: 1, ½, ¼ and ⅛ of the finger's movement in bands of 50 dp up from the
  line, and the speed named in a tip above the finger.

What follows from it, chosen in building it:

- **The stretch is the dim grey of the line ahead of the knob, and a third of the line's thickness**,
  1 dp against 3. Behind the knob, where the line is bright, it shows by its grey; ahead of it, where
  the line is already that grey, by its thinness. A screen reader still hears "in a gap" there.
- **The timeline draws the dropouts the count counts**, from the one place they are worked out
  (`DropoutTracker`, decision `0078`), where it had followed the gap records by its own copy of the
  rules.

## Rejected

**Breaks in the line**, as `0063` had them: a break at an end reads as the line ending there.

**A colour of its own for gaps.** Amber is for warnings and faults, and an interruption is not always
one (`0063`).

**The stretch at the line's full thickness**, in the grey of the line ahead of the knob: in the past,
ahead of the knob, it would not show at all. A grey darker still, at full thickness, is close enough
to the monitor's black to read as a break again.

**Steeper scrubbing speeds, or zooming**, as `0063` rejected them.

## Consequences

- `docs/spec.md` 0.13 items 47 and 48 change, and the backlog's "Make scrubbing finer as the finger
  moves up from the timeline" and "Decide on decision 0063's proposals for the timeline" are done.
- `linePieces` in `PlaybackBar.kt` tells the gaps from the rest of the line, and `TIMELINE_MIN_GAP`,
  which was `TIMELINE_MIN_BREAK`, is the narrowest a gap is drawn.
