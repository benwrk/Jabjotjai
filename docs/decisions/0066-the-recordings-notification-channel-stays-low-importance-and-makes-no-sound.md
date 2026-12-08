---
number: 0066
title: "The recording's notification channel stays at low importance and makes no sound"
status: Proposed
component: app
area: capture
date: 2026-12-05
---

# 0066 — The recording's notification channel stays at low importance and makes no sound

Superseded by: `0105`, once accepted

## Context

The running recording's notification is posted on its own channel, `capture`, at `IMPORTANCE_LOW`.
The notices that a recording stopped, resumed or receives nothing have another, `stopped`, at
`IMPORTANCE_DEFAULT`, so that they are heard.

`docs/spec.md` 0.1 item 4 promises a status-bar icon, a heart with the heart rate in it, while the
heart rate is current. Android documents `IMPORTANCE_LOW` as "Shows in the shade, and potentially in
the status bar (see `shouldHideSilentStatusBarIcons()`), but is not audibly intrusive", and
`IMPORTANCE_DEFAULT` as "shows everywhere, makes noise, but does not visually intrude"
(`NotificationManager`, SDK 37 source, read 2026-12-05). So a user who hides silent notifications'
icons may not get the heart.

What Android's guidance gives such a notification:

- **A foreground service's notification**: "The status bar notification must use a priority of
  `PRIORITY_LOW` or higher. If your app attempts to use a notification that has a lower priority than
  `PRIORITY_LOW`, the system adds a message to the notification drawer"
  (developer.android.com/develop/background-work/services/fgs/launch, read 2026-12-05).
- **The levels**: Medium, `IMPORTANCE_LOW`, "Makes no sound"; High, `IMPORTANCE_DEFAULT`, "Makes a
  sound" (developer.android.com/develop/ui/views/notifications/channels, read 2026-12-05). The design
  guide gives `DEFAULT` to "Information that should be seen at the user's earliest convenience" such
  as traffic alerts, `LOW` to channels that do not meet the other levels' requirements, and warns
  that "When an unimportant notification is disguised as urgent, it can produce unnecessary alarm"
  (developer.android.com/design/ui/mobile/guides/home-screen/notifications, read 2026-12-05).
- **A Live Update**: "The notification channel must NOT have `IMPORTANCE_MIN`"
  (developer.android.com/develop/ui/views/notifications/live-update, read 2026-12-05).
- **A channel once created**: "Once you submit the channel to the `NotificationManager`, you can't
  change the importance level. However, the user can change their preferences for your app's
  channels at any time" (the channels page above). The reference is narrower: "The importance of an
  existing channel will only be changed if the new importance is lower than the current value and the
  user has not altered any settings on this channel" (`NotificationManager.createNotificationChannel`,
  SDK 37 source, read 2026-12-05). Either way, an app cannot raise it.

How the status bar hides silent icons, in AOSP's SystemUI (`android17-release`, read 2026-12-05):
with the setting on, it leaves out a notification in a silent section. A notification below
`IMPORTANCE_DEFAULT` goes in one (`RankingCoordinator`, `HighPriorityProvider`), unless it is
promoted to a Live Update, which goes in the section of rich ongoing notifications, not counted as
silent (`ColorizedFgsCoordinator.isPromotedOngoing`, `NotifCoordinators.setSilentSections`). So in
AOSP the heart goes only from a notification that is not promoted. Read in the source, not seen on a
device; a device maker's SystemUI may differ.

One UI 9 on the test phone has no setting to hide only silent notifications' icons, and the heart
showed in the status bar all day
(`docs/observations/the-recordings-status-bar-icon-on-one-ui-9.md`).

## Decision

Taken by an agent while the owner was away, so proposed, not accepted.

**The channel stays at `IMPORTANCE_LOW`.** The notification is a status the user can glance at for
hours, posted again up to once a second, not something to be told of; what has to be heard goes on
the `stopped` channel. The spec is corrected to say that hiding silent notifications' icons, where a
device offers it, can hide this one too.

## Rejected

**`IMPORTANCE_DEFAULT`.** It makes a sound, which `setOnlyAlertOnce` plays only "if the notification
is not already showing" (`Notification.Builder`, SDK 37 source, read 2026-12-05). The notification
goes when a segment ends (`STOP_FOREGROUND_REMOVE`), so the sound would come at every start and every
resume of a segment: just after the user pressed New recording or Resume, or in the night, for one
that resumed by itself. A device that has the app already
keeps the old importance, so it would need a new channel, which drops whatever the user set on the
old one.

**`IMPORTANCE_DEFAULT` with the channel's sound and vibration turned off.** By AOSP's source it would
keep the icon with silent icons hidden. But the user's settings would show an alerting channel that
never alerts, and it too would need a new channel. Not tried.

**`IMPORTANCE_MIN`.** Below what Android's guide gives a foreground service's notification, for which
the system then adds a message of its own, and it rules out a Live Update.

## To undo it

Create a channel under a new id at the importance wanted, post the notification there, delete the
`capture` channel, and change `CHANNEL_ID`, which Main's warning that notifications are off reads
(decision `0046`). Raising the importance passed for `capture` does nothing on a device that has
already created it.
