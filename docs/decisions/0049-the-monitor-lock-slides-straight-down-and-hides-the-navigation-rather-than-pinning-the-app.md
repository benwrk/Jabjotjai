---
number: 0049
title: 'The monitor lock slides straight down, and hides the navigation rather than pinning the app'
status: Accepted
component: app
area: ui
date: 2026-11-28
---

# 0049 — The monitor lock slides straight down, and hides the navigation rather than pinning the app

The owner chose this on 2026-11-28, when the lock was built (`docs/spec.md` 0.8 item 10); it was
written down on 2026-12-01 from the trials and the code's comments, where it had been kept.

## Context

The monitor can be locked against stray touches, for exercise or any recording in which the device
is handled: locked, it takes no touch, Stop and the back gesture included. It needs a way out a
bump cannot take, and a way to keep a slide in from the screen's edges from leaving the app.

On the test phone (One UI 9), on 2026-11-28:

- A slide from the top bar's corner towards the middle opened the app as a pop-up window instead,
  a device maker's corner gesture that excluding the spot from the back gesture did not stop.
  Slides straight down did not, in either orientation.
- A slide starting in the top edge's gesture area, which in portrait covers the lock's top
  quarter, was taken to show the status bar.
- App pinning worked: the operating system asked "App is pinned", and unlocking unpinned it.

## Decision

- **The lock slides straight down**, from the closed lock in the top bar's place into a ring below
  it; letting go short puts it back. A finger may take the lock by a grip reaching below it, so
  the slide need not start in the top edge's gesture area. A screen reader is offered Unlock
  directly, since the slide guards against bumps, which its deliberate actions are not.
- **The operating system's navigation is hidden while locked**, as a game or a full-screen video
  hides it: a slide in from the bottom edge first brings it back for a moment, so leaving takes two
  slides and no question.

## Rejected

**A slide from the corner towards the middle.** One UI turns it into its pop-up window gesture.

**App pinning.** It worked, the operating system asking "App is pinned" and unlocking unpinning it,
but the owner preferred hiding the navigation, so that leaving takes two slides and no question, as
in a game.

## Evidence

The lock as built, tried on the test phone over adb on 2026-11-28, in both orientations: locked,
taps on Stop and the cog, Back, slides in from either side edge and a single slide up from the
bottom edge all did nothing; two slides up in quick succession went home and the monitor was still
locked on return; a touch darkened the monitor and showed the track, the ring and the hint for
three seconds; a slide let go short sprang back; a slide down from the lock, or from just below it,
into the ring unlocked; and with dimming chosen the display went to a tenth of full brightness
(`dumpsys display`, `Display Brightness=0.1`) and back on unlocking.

## Open

On stock Android the first lock brings up the operating system's one-time "Viewing full screen"
notice, "To exit, swipe down from the top of your screen", over the top of the monitor, since the
navigation is hidden; until it is dismissed with "Got it", a slide from the lock lands on the notice
(an API 37 emulator, 2026-11-30; its window is `ImmersiveModeConfirmation` in `dumpsys window`).
One UI 9 did not show it on the test phone. Whether to explain it, or keep the lock clear of it, is
open (`docs/backlog.md`, "Decide what the monitor lock does about stock Android's "Viewing full
screen" notice").
