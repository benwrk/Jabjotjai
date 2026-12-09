---
number: 0118
title: "Whenever the view's content is replaced all at once, every automatic scale fits what the screen shows"
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0118 — Whenever the view's content is replaced all at once, every automatic scale fits what the screen shows

Amends: `0107`, `0114`, `0027`

## Context

Decision `0107` works a waveform's automatic gain out from the samples received by the moment shown
alone, so that a moment is drawn at the same gain at live, played back at any speed and jumped or
dragged to, and `0114` starts a played-back segment's waveforms afresh at its start to keep that
promise across an interruption. The rule judges the last 8 s, setting aside the two most extreme
seconds at each end, and takes a larger step only once it has fitted for 8 s.

A sweep shows more than that: a row's width of time at its speed, folded across the trace's rows, so
at 25 mm/s a row 150 mm wide shows 6 s, and two of them 12 s. So wherever the playhead lands, a tall
stretch at the left of the sweep, more than 16 s back or no more than two seconds long, is drawn at a
step that does not fit it, and clipped. The heart-rate and RR rows fit the values in view, but hold the
scale they had while every value fits and it is less than two steps wider than they need (`0027`), so
after a jump a row can land up to two steps wider than the values it shows need.

The rule is to be one: whenever the view's content is replaced all at once, the automatic gain is
chosen to fit everything the traces show on screen at that instant; otherwise it follows the live
rule from the gain it has.

## Decision

- **Whenever the view's content is replaced all at once, every automatic scale fits what the screen
  shows.** That is when the playhead lands somewhere else, a drag let go, a jump, a tap on the
  timeline, going back to live from the REPLAY banner or LIVE, or a finished recording opened; and
  when the screen starts showing, as the monitor opens or the app comes back to the front, with the
  first content it shows after the one it had. In each, the sweep appears already full of trace. It
  is not when a paused playhead plays on, where the view does not move; nor when a recording resumed
  after an interruption at live starts its next segment, whose trace starts empty and grows; nor when
  playing faster than live catches up with it, where the view moves on by less than a second.
- **A waveform's gain fits everything its row shows**, the strip up to its cursor, nothing set aside
  as an outlier, since the stretch moved to may be the one most out of the ordinary: the largest step
  at which all of it takes at most 80 % of the row, with the band's middle line in the middle of it.
  As the live rule does, it takes no step larger than the standard one while the trace has less than
  8 s behind it. A band that starts, a trace added or its gain made automatic, fits the screen as it
  starts. A fixed gain whose band follows the trace (`0117`) has its band placed the same way.
- **Otherwise the gain follows the live rule from the step it has**: down at once when the last 8 s
  would not fit it, up only once a larger step has fitted for 8 s, the hold counted from the fit, so
  that a fit is not undone a moment later by windows that set aside the stretch it fitted or no
  longer reach it. For those 8 s the band also stays where the fit put it, unless the newest samples
  would leave it. Updated as samples arrive, with nothing replacing the view, this is the step `0107`
  worked out from the samples alone, but for one case: after a gap of more than 8 s the gain carries
  on from the one it had, as across an interruption, where `0107` drew it no larger than the
  standard step until 8 s of trace had come; a step up still waits for them.
- **While the timeline is dragged, the gain stays as it is**; the band follows the trace as at live,
  so an axis carrying gravity stays on its row, and the gain fits once the finger is lifted. Before,
  each moment under the finger was drawn at the step `0107` gave it, so the gain stepped as the finger
  moved.
- **Heart rate and RR let go of their held scale on the same occasions** and fit exactly the values
  in view, then hold from there as `0027` has them.
- **One place says when**: `ViewReplacements` counts the replacements. The player counts the
  playhead's landings with the content landed at (`Shown.replaced`), and says while the timeline is
  dragged (`Shown.scrubbing`); the screen counts its starting at the first content after the one it
  had.
- **A drag reads 9 s at least, down from 17**, what the screen needs: the last 8 s a band follows
  while the finger is down, with a second to spare (`ChartHistory.LEAST_SHOWN_NS`). The 17 s were for
  the gain, worked out at each moment dragged to from the last 8 s as they stood at each of the last
  8 seconds; once the finger is lifted the player reads at least 40 s, from which the gain fits.

This replaces `0107`'s and `0114`'s promise that a moment is drawn at the same gain live and played
back with this one: the past, wherever the playhead lands, fits what is on the screen. Played on, a
moment is still drawn at the same gain at live and at any speed, the rule following the samples;
`0114`'s afresh start of a played-back segment stands, so a resumed segment's trace is judged from its
own samples.

## Rejected

**Fitting with the live rule's outliers set aside.** The two most extreme seconds at each end are
the stretch most likely to be what the playhead was moved to see.

**The live rule stepping up at once after a fit where every window allows it.** Where the screen
shows a stretch the windows set aside, or one more than 16 s back, the fit would last a frame.

**Fitting at every moment of a drag**, or keeping `0107`'s step at each: the gain would step as the
finger moves.

**Holding the band still as well while dragging.** A trace whose level moves, as an accelerometer
axis as the body turns, would leave its row under the finger.

**Telling a replacement from the content itself**, as the newest sample moving on by more than some
seconds at once: a threshold to guess at, where the player and the screen know when they replace it.

**Counting a resumed segment at live, or catching up with live, as a replacement.** The first starts
empty, so there is nothing to fit, and its first frames would be fitted on their own; the second moves
the view on by less than a second.

## Consequences

- After a landing, played on, a moment can be drawn at another gain than live drew it, the one that
  fitted the screen; `AutoScaleTest` keeps live and 8× played on alike, and tests the fit after a
  landing, the hold from it, a drag, and going back to live.
- In the first seconds of the monitor opened at the start of a recording, the trace is drawn no
  larger than the standard step, as before.
- Where the screen shows the ECG's first seconds after a new connection, far above the baseline and
  drawn as any other samples (`0116`), a landing fits them too, however short, where the live rule
  sets aside the two most extreme seconds: the gain drops to fit them, and steps up again once they
  have left the windows and 8 s have passed since the fit.
- Decisions `0107`, `0114` and `0027` gain `Amended by: 0118`. `0107`'s Open, a moment in the running
  recording's past drawn a step lower than at live for the height the REPLAY banner takes, no longer
  departs from anything promised: the past fits its own rows. Whether the banner is worth that height
  stays open with `0062`. The backlog's entry on seeing a gap at one gain says so.
- `docs/spec.md` 0.13 gains item 86; 0.1 item 2, 0.9 item 7 and 0.13 item 77 say what it changes.

## Open

- **A change of a trace's settings**, its speed or its rows, changes what the screen shows without
  replacing the view by this rule's account: the gain follows the live rule from the one it has.
  Whether it should fit the screen too is not decided.
