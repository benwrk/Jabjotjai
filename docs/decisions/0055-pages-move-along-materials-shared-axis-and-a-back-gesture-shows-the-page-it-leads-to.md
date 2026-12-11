---
number: 0055
title: "Pages move along Material's shared axis, and a back gesture shows the page it leads to"
status: Accepted
component: app
area: ui
date: 2026-12-05
---

# 0055 — Pages move along Material's shared axis, and a back gesture shows the page it leads to

Amended by: `0136`

## Context

A page replaced the one before it at once, and a back gesture acted only when it had finished.
The app was to gain a Material transition between screens, forward and back, and Android's
predictive back: sliding in from the edge draws the current screen away to show the one
it goes back to, and letting go early puts it back.

What the sources say, read 2026-12-05:

- Android's design guide has full-screen surfaces scale down under the gesture, and then "the contents
  should swap to the next state using a fade through, informing the user where their action will take
  them": the page left goes from 100% to 90% and fades out by 35% of the way, where the one returned
  to starts fading in, going from 110% to 100%
  (developer.android.com/design/ui/mobile/guides/patterns/predictive-back).
- Material 3's own transitions for Compose, `HorizontalSharedAxisNavigationTransitions`, came in
  1.6.0-alpha01 on 18 November 2026 (developer.android.com/jetpack/androidx/releases/compose-material3).
  The app builds with 1.5.0, the newest stable one. They are for "moving forward and backward through a
  screen hierarchy". Under a back gesture the page shrinks to 85% and moves to the side, and the one
  returned to shows past its edge, with black at 80% over it in a dark theme (the sources of
  1.6.0-alpha02).

## Decision

- **Opening and closing a page follow Material 3's horizontal shared axis**, with the values of its
  1.6.0-alpha02, so the library's own can replace them once it is stable. One value differs: as a page
  closes, Material draws the page returned to underneath (`BackwardTargetContentZIndex = -10f`), and
  here it is on top. The closing one fades out within 140 ms but slides on unseen for longer, and
  drawn over the other it kept the taps meant for that one from reaching it.
- **A back gesture follows Android's full-screen surface.** Past about a tenth of the way, the page
  it leads to is what shows.
- **The pages are a stack, and Back closes the top one** (`PageStack`), so what the gesture previews
  and what letting go does cannot differ. Main keeps its place in its list meanwhile, so it is
  previewed as it was left.
- **Only the page the app is on acts for both.** Two are composed at once while one gives way to the
  other: the other takes no touch, is hidden from a screen reader, and leaves the window and the
  notices alone (`LocalPageShown`).
- **Removing animations on the device removes the moves, not the preview.** Pages change at once, and
  a page still follows the finger, as Android's own preview of the home screen does.

## Rejected

**Material's own look for the gesture.** On the app's black pages, the page returned to would be a
strip at the edge of the screen under a black veil, which hardly shows where Back leads.

**Building with material3 1.6.0-alpha02** for its transitions: an alpha of every control in the app,
for two animations.

**Navigation Compose or Navigation 3.** Either would keep the stack and run the gesture, but as a new
dependency for a handful of pages, with the app's own rules, such as the monitor opening over a viewed
recording and closing when its recording ends, still to be written on top.

**No preview while animations are removed.** Built first. Android's own gesture keeps its preview
there, so the app's pages would have been the exception.

## Evidence

On the API 37 emulator with gesture navigation, 2026-12-05, the app fed by the fake sensor, with a
finger held by `input motionevent`:

- From a viewed recording and from the running recording's monitor, the gesture drew the page away and
  showed Main, the status bar still hidden; let go at the edge, the page came back; let go further in,
  Main stayed and the status bar returned, with nothing on Main moving.
- The locked monitor took the gesture and Back, and nothing moved.
- With the notification's Stop asked for over a viewed recording, the monitor opened over it and Back
  returned to it, the status bar hidden throughout.
- With animations removed in the accessibility settings, which set all three animation scales to 0
  (`settings get global`), pages changed at once, and on Main the operating system still drew the app
  away under the finger to show the home screen.

Not seen on the test phone.
