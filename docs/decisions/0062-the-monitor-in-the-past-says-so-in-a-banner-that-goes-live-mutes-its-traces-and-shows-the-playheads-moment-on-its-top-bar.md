---
number: 0062
title: "The monitor in the past says so in a banner that goes live, mutes its traces, and shows the playhead's moment on its top bar"
status: Proposed
component: app
area: ui
date: 2026-12-05
---

# 0062 — The monitor in the past says so in a banner that goes live, mutes its traces, and shows the playhead's moment on its top bar

## Context

After a day of using 0.7.0 the owner found it confusing, while scrubbed back, which part of the
running recording's monitor showed the past and which showed now (2026-11-28, `docs/backlog.md`, "Make
it plain what on the monitor is live and what is past"). The waveforms, the heart-rate and RR rows,
the heart rate, the heart's flash, skin contact, the sensor's battery, the gap count and the last RR
showed the playhead's moment (`docs/spec.md` 0.2 item 3). Beside them, in the same style, the top
bar's clock and the device's battery showed now, and so did the connection, which the top bar took
from the capture service's reading for the running recording since 0.8. The only sign of the past
was LIVE on the playback bar turning grey.

The backlog proposed two things: being in the past as one unmistakable state, with a banner across
the top of the waveforms that goes live when tapped and the traces in a second colour; and a top bar
that is all the playhead's moment, its clock labelled as such, with only what is about now, the
device's battery and Stop, together apart from it. Its options to weigh once those have been used
stay open (below).

The owner has asked that a backlog question be settled without them where best practice, a clear
winner or a strongly suggested option settles it, and noted down for them to review. This is such a
settlement.

## Decision

Taken by an agent while the owner was away, so proposed, not accepted. Built and tested on the JVM
and an emulator; not yet tried on the test phone.

- **While the running recording's monitor shows the past, a banner across the top of the chart says
  so**: "REPLAY", the playhead's time of day as the device writes it, and how far behind live it is,
  written as every duration is ("24m10s behind"), with "Go to live" at its end. A tap anywhere on it
  goes live. It is at least 48 dp tall, as every target on the monitor is (`docs/rules/ui.md`), and
  takes that height from the chart only while it shows, so at live the chart is as tall as it was.
  It is drawn in the steel blue of the viewer's bar (`MonitorColors.Viewing`), which on the monitor
  already means "this is not live", in place of amber or red, which mean a warning and an alarm
  (decision `0043`): being in the past is neither. The viewer has no banner: its own bar already says
  that what it shows is past (`docs/spec.md` 0.8 item 11), and it has no live to go to.
- **In the past, each trace takes its own colour muted**: half way from it to the monitor's
  secondary grey, so the ECG's green `#00F060` becomes `#4DC57D`. That is on the waveforms, the
  heart-rate and RR rows, their labels, the calibration pulse and the reading under a finger, on the
  running recording's monitor; the viewer keeps the full colours, having no live to be taken for.
  Each signal keeps its own hue, so the three accelerometer axes on one row are still told apart and
  a signal's colour still goes only on its data (`docs/rules/ui.md`), while the trace reads as not
  now. Every muted colour meets WCAG's contrast minimum for text on the monitor's black
  (`ContrastTest`).
- **The top bar is all the playhead's moment.** Its clock shows the moment shown: the device's own
  clock at live, and in the past, as always in the viewer, the recording's date and time at the
  playhead, with Material's history icon in place of the clock and the tip "Date and time shown".
  The connection is the playhead's for the running recording too, as it already was for a finished
  one. The device's battery leaves its target shared with the clock (decision `0054`) for one of its
  own, and sits at the bar's end with the beep's warning, Stop and the lock, which are also about
  now, a wider gap setting them apart from the rest.

The history icon is Material Icons' `history`, as Android Studio ships it
(`plugins/android/lib/android.jar`, `images/material/icons/materialicons/history/baseline_history_24.xml`,
Android Studio build 262.10968.63.2622.17032966, read 2026-12-05), credited in the third-party notices
as every icon is.

## Rejected

**One second colour for every trace in the past.** The ECG and the three accelerometer axes would be
drawn alike, and the axes on one row could not be told apart.

**The traces dimmed in the past.** Dimming already means a value sent without skin contact on the
heart-rate and RR rows (`docs/spec.md` 0.7 item 5), and the two would be read for each other.

**Amber, red or light blue for the banner or the traces.** Amber and red mean a warning and an
alarm, and light blue was taken out of the app because nobody would know what it meant and it read
like a link (decision `0043`).

**The connection kept as it is now, moved beside Stop.** The proposal names only the device's battery
and Stop as about now. At the playhead the connection matches the traces under it, so a dropout in the
past shows as one. The cost is that while the past is shown, nothing on the monitor shows a
disconnection happening now: the monitor hides the system status bar (`docs/spec.md` 0.3 item 8), so
only the recording's notification, pulled down from the top of the screen, still gives the connection
as it is now (`docs/spec.md` 0.2 item 3). It is the choice to revisit if a disconnection now goes
unnoticed while the past is shown.

**A line between the top bar's two groups.** On a phone the bar takes up to four rows, and the two
groups do not keep to one row, so a line would have no one place to stand; a wider gap goes wherever
the parts do.

**A banner on the viewer, or its traces muted.** Its bar already says it shows the past, and with no
live there is nothing for them to be taken for.

## Open

- The backlog's options to weigh once this has been used: the live heart rate shown small beside a
  replayed one; the waveforms scrolling with a playhead line at the right while in the past, which
  overrides each row's own choice; and the timeline shading the stretch from the knob to live.
- Whether the top bar's heart rate and other numbers take the muted colours in the past too. The
  backlog asked it of the traces only, so they keep their colours.
- Whether the banner's height is worth what it takes from the chart: about a twelfth of the chart's
  height held upright and a fifth held sideways, on the Medium Phone emulator at API 37 (screenshots
  of 2026-12-05). The chart's rows shrink and grow by it on leaving live and coming back, as during a
  drag of the timeline that starts at live.
- How an interruption between segments shows in the past, its wording, icon and colour, stays with
  `docs/backlog.md`, "Decide how the monitor shows an interruption between segments in the past".

## Undoing it

Each part comes away on its own: the banner is `ReplayBanner`, shown from `MonitorScreen`; the muted
colours are `MonitorColors.past`, which the chart asks for while the running recording shows the past;
and the top bar's parts and plans are `TopBarPart` and `TOP_BAR_PLANS` in `MonitorTopBar.kt`, with the
clock's moment given by `MonitorTopBar`'s `shownWallMs`.
