---
number: 0039
title: 'The app comes back as it was left, and the monitor opens only when asked for'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0039 — The app comes back as it was left, and the monitor opens only when asked for

## Context

`docs/spec.md` 0.8 item 5 had the app open on the running recording's monitor, and Back go to
Main. It was built as: open the monitor when a segment starts, and when the activity starts without
the screen's saved state. Whether Android had kept that state decided what the owner saw, which no
one can tell from outside: opened again after Home, the app stayed on Main; after being swiped from
Recents or updated, it showed the monitor. Back from the monitor also returned to whatever page lay
under it, so a recording started from the picker could be backed into the picker while it ran.

Since 0.10, Main shows the running recording live on a card: its ECG, heart rate and readings, and
in the not-recording state the card to start one sits where that card goes. The reason to open on
the monitor, to show that a recording is running, is met there.

## Decision

- The running recording's monitor shows only when asked for: a tap on its card on Main, or the
  notification's Stop, which asks there before stopping.
- Starting a recording does not open it: the start's place on Main becomes the running recording's
  card. New recording on Main is the one way to start one; the picker only chooses its sensor
  (`docs/spec.md` 0.11 item 3).
- Opening the app, from the launcher, Recents, the notification or another app, shows the screen
  it was left on, the monitor included, or Main when the operating system had let that go.
- Back from the monitor goes to Main, never to the page it was opened over; a finished recording
  being viewed goes on, as 0.8 item 11 says.

## Rejected

**Opening on the monitor whenever the app is opened while a recording runs**, as 0.8 item 5 said.
Built and seen working on the test phone on 2026-12-01, it took the owner off the page they were on,
the bin or a recording's page, at every return, and Back then led to Main rather than back there.

**Opening the monitor when a recording starts.** Main's card already shows the recording live from
its first frame, in the place the start button was.
