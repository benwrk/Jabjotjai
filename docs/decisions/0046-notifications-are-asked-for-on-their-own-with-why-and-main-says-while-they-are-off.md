---
number: 0046
title: 'Notifications are asked for on their own, with why, and Main says while they are off'
status: Accepted
component: app
area: ui
date: 2026-12-01
---

# 0046 — Notifications are asked for on their own, with why, and Main says while they are off

## Context

Notifications were asked for together with Bluetooth, and only while Bluetooth was missing: someone
who allowed Nearby devices but refused notifications was never asked again. Without them the
recording is not seen while it runs, since a foreground service's notice then shows only "in the
Task Manager but" not "in the notification drawer"
(developer.android.com/develop/ui/views/notifications/notification-permission, read 2026-12-01),
and a recording that stops is not said: the watchdog's and the capture service's notices (decisions
`0044` and `0045`) are hidden, which reads as nothing having stopped. The same holds when the
permission is given but the channel of either is turned off in the settings. Android's own dialog
carries no reason, and stops showing once the user "taps Deny for a specific permission more than
once" (developer.android.com/training/permissions/requesting, read 2026-12-01).

## Decision

The owner chose both on 2026-12-01.

- **Bluetooth is asked for alone.** Notifications are never asked for in the same request.
- **Before a recording the user starts, with New recording or Resume, the app asks about any
  notifications that are off, each time**: a dialog saying what is lost, with Allow and Not now.
  Allow opens Android's dialog while it still shows, and otherwise the settings page for what is
  off; either way the recording then starts, and Not now starts it too. Dismissing the dialog starts
  nothing. A resume the app makes by itself, and Resume in a notice, do not ask.
- **Main says that notifications are off for as long as they are**, recording or not: a panel
  titled in amber, saying what is lost, with Turn on and no Not now, as a stop not said can lose a
  night.
- **Off means** the permission refused, or the channel of the running recording or of the stopped
  notices turned off; each says only what it hides.
- **The refusals the app sees are counted**, to know when Android's dialog will no longer show,
  rather than relying on `shouldShowRequestPermissionRationale`, whose return value the
  documentation does not set out.

## Rejected

**Android's dialog at once on starting, the reason said by Main afterwards.** One step fewer before
a night's recording, but the first ask comes with no reason.

**A panel with Not now, back after the next unexpected stop**, as the battery suggestion does
(decision `0040`). A stop it hides is never said, so nothing would bring it back.

**One line under Main's start button.** It takes less room, but a warning about losing a night
reads as a footnote.
