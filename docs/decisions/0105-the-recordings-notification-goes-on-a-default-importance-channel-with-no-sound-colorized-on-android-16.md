---
number: 0105
title: "The recording's notification goes on a channel of default importance with no sound, colorized on Android 16 before QPR2"
status: Accepted
component: app
area: capture
date: 2026-12-09
---

# 0105 — The recording's notification goes on a channel of default importance with no sound, colorized on Android 16 before QPR2

Supersedes: `0066`
Amended by: `0131`
Resolved by: `0131`

## Context

Decision `0066`, proposed, keeps the running recording's notification on its channel `capture` at
`IMPORTANCE_LOW`, so that it never makes a sound, and accepts that a device that hides silent
notifications' icons may hide its icon, the heart with the heart rate in it (`docs/spec.md` 0.1 item 4).
What is wanted instead: on a device without Live Updates, the notification stays near the top of the
shade with its status-bar icon showing; it never makes a sound, vibrates or pops up; and every other
notice of the app is still heard as it is now.

A first try, a new channel at `IMPORTANCE_DEFAULT` with each post silenced by AndroidX's
`NotificationCompat.Builder.setSilent(true)`, was not committed: on an Android 16 emulator the app's
notice that nothing is received, posted while the notification showed, was made silent (the backlog's
"Decide between decisions 0066 and 0105 on the notification's channel").

## Decision

Taken by an agent while the owner was away, so proposed, not accepted.

- **A new channel, `recording`, at `IMPORTANCE_DEFAULT`, with no sound (`setSound(null, null)`) and no
  vibration.** The notification is posted on it, still with `setOnlyAlertOnce(true)` and without
  `setSilent`. Being of default importance, it is not a silent notification, so neither its status-bar
  icon nor its place on the lock screen goes when the user hides silent ones; with nothing to play,
  Android plays nothing.
- **On Android 16 before QPR2 (API 36.0) the notification asks to be colorized**, with the default
  color. That keeps Android 16 from grouping the app's notices with it, which its first release does by
  marking each notice silent. From 36.1, where the app asks for a Live Update, it is not colorized,
  which a Live Update must not be.
- **The old channel, `capture`, is deleted** whenever a segment starts, and its id is never used again.

## Evidence

Seen on 2026-12-09 on emulators of AOSP's API 36 (`BE2A.250530.026.D1`) and API 37
(`CE2A.260420.051.A3`) images, with silent notifications hidden from the status bar and the lock screen,
comparing this with `0066`'s channel and the steps between
(`docs/observations/the-recordings-notification-channel-on-android-13-to-17-emulators.md`):

- **The notification never alerted**: every post logged `notification_alert` with buzz, beep and blink
  0 and mute reason 32, "not audible", and SystemUI "PEEK suppressed: importance < HIGH".
- **Its icon showed** with silent icons hidden, as a heart on API 36 and as the Live Update's chip on API
  37, where it stayed promoted; and it showed on the lock screen with silent notifications hidden there.
  On `0066`'s channel the icon went on API 36, and on both images the notification was left off the lock
  screen, though promoted on API 37.
- **The notices were heard**, beep 1 and mute reason 0, on both images. Without the colorizing, on API
  36 each notice posted while the notification showed was grouped with it, gained the flag `SILENT` and
  logged beep 0 with mute reason 2048, `MUTE_REASON_FLAG_SILENT`. On API 37 the notices are still
  grouped with the notification, under a summary the system posts, but heard.

Seen on the test phone on 2026-12-09, by the owner and in its log: a Samsung SM-S931B on Android 17
(API 37.0), One UI 9 (`ro.build.version.oneui` 90000), build `CP2A.260605.016`, running commit
`6741192`, master `37997ed` with this decision built:

- **The notification never alerted.** On `recording` at importance 3, with the flags
  `ONGOING_EVENT|ONLY_ALERT_ONCE|NO_CLEAR|FOREGROUND_SERVICE|PROMOTED_ONGOING`, it showed in the status
  bar with no pop-up, sound or vibration. Updated each second, it logged no `notification_alert` at all.
- **Its heart showed** in the status bar and in the lock screen's row of icons.
- **The notices were heard.** The notice that nothing is received (channel `stopped`, id 3) came at
  19:01:10 and logged `notification_alert` with buzz 0 and beep 1; the owner heard Samsung's default
  notification sound, and it did not pop up. One UI grouped it with the notification under
  `g:Aggregate_NormalNotificationSection`, and it still sounded. On the lock screen it showed as a full
  card. It went by itself at 19:03:01, 2 s after the sensor connected. The notice of no skin contact
  came at 19:04:44, beep 1, and was heard, with no pop-up.
- **Not explained**: when the notice was updated as the sensor connected, `notification_alert` logged
  6 and 6 where buzz and beep go, and for One UI's summary of the group 7 and 7. Mechanism unconfirmed.

Seen on 2026-12-09 on emulators of Google's API 33 (`TE1A.240213.009`), API 34 (`UE1A.230829.050`) and
API 35 (`AE3A.240806.043`) images, with silent notifications hidden from the status bar and the lock
screen, the same way (`docs/observations/the-recordings-notification-channel-on-android-13-to-17-emulators.md`):

- **The notification never alerted**: no `notification_alert` for it on any of the three, and SystemUI
  logged that it would not peek, its importance being below high.
- **Its heart showed** with silent icons hidden, and it showed on the lock screen with silent
  notifications hidden there.
- **The notices were heard**, beep 1, unlocked, on the lock screen and with the screen off, and none was
  marked `SILENT`.
- **But the system grouped each notice with the notification**, under a summary it posted, and on API
  34 and 35 that summary took the app's plain icon, which the status bar then showed in place of the
  heart for as long as a notice showed. On API 33 the summary took the heart. Mechanism unconfirmed.

Why, in AOSP's source (android.googlesource.com, `platform/frameworks/base`, read 2026-12-09): Android
16 groups an app's ungrouped notifications of the same section once two show, and the sections are
alerting, importance `>= IMPORTANCE_DEFAULT`, and silent (`GroupHelper`, `config_autoGroupAtCount` 2).
Its first release sets `FLAG_SILENT` on every notification it groups so
(`NotificationManagerService.addAutogroupKeyLocked`, android16-release); commit `831d5dc`, "Set
FLAG_SILENT only for autogrouping updates", in android16-qpr1-release and android17-release, limits that
to notifications the app grouped itself. A colorized foreground service's notification is never grouped
so (`GroupHelper`, `isColorizedFGS`), and `Notification.isColorized()` holds with the default color,
"even though the actual appearance of the notification may not be 'colorized'" (SDK 37 source). The lock
screen hides silent notifications by importance alone (`KeyguardNotificationVisibilityProvider`,
`HighPriorityProvider`, android16-release and android17-release), so no Live Update or colorizing keeps a
low-importance notification there.

## Rejected

**`0066`, the low-importance channel.** It meets everything but the icon and the lock screen, which are
what is wanted.

**The new channel without colorizing.** It silences the notices on Android 16's first release, as seen.
The fix is in QPR1, but QPR1 reports API 36.0 as the first release does, so the app cannot tell them
apart and colorizes on both.

**The new channel with AndroidX's `setSilent`, or in a group of its own.** The first try: the notices
were silenced the same way. `setSilent` was not the cause, and a group without a summary is grouped
again by the system after 3 s (`NotificationManagerService.DELAY_FORCE_REGROUP_TIME`, android16-release).

**`0066`'s channel, colorized on API 36.0.** Seen on the API 36 image: the icon stays, as a colorized
foreground service's notification is in SystemUI's foreground-service section, which is not a silent
one (`ColorizedFgsCoordinator`, `NotifCoordinators`), and nothing about the channel changes. But the
notification is still left off the lock screen where silent ones are hidden, and from 36.1 its icon
then depends on its being promoted. The smaller change, if the lock screen does not matter.

**Colorizing on every version before 36.1.** Before Android 16 the notices were grouped with the
notification but not silenced (seen on API 33 to 35), and colorizing changes how the notification looks.

**`IMPORTANCE_HIGH`.** It would pop up as a heads-up notification.

## Consequences

- The app's notification settings show "Recording" as a channel that alerts, with its sound set to
  none. Android's reference says a channel of at least default importance "should have a sound"
  (`NotificationChannel.setSound`, SDK 37 source). A user may give it one, which `setOnlyAlertOnce` then
  plays once at each start or resume of a segment, the notification going at each segment's end.
- Whatever the user set on `capture` is lost, including having turned it off: the new channel starts
  on. Android keeps a deleted channel for 30 days and restores it, settings and all, if its id is
  created again (`PreferencesHelper`, android16-release; `NotificationManager.deleteNotificationChannel`,
  SDK 37 source).
- On Android 16 QPR1 and later the notices are grouped with the notification under a system summary
  while it shows, and the summary stays until the notification goes. Tests that look up notices by
  channel leave such summaries out.
- On Android 16 before QPR2 the notification is drawn filled with a color and sits above the alerting
  notifications.
- On Android 14 and 15, while a notice shows, the status bar shows the app's plain icon in place of the
  heart (seen on emulators).

## Open

- **One UI 9 on the test phone**: answered under Evidence. The notification did not pop up, sound or
  vibrate, and the notices grouped with it were heard. What One UI's `notification_alert` values 6 and
  7 mean is still not known.
- **Before Android 16** (API 33 to 35): answered under Evidence, on emulators. The notices were heard
  though grouped with the notification. Why the status bar shows the group's summary in place of the
  heart on API 34 and 35 was not read in SystemUI's source.
- **Which Android 16 devices run the first release's grouping**, and what device makers' builds do.

## To undo it

Post the notification on a channel under a new id at the importance wanted, never `capture` or
`recording` again, delete `recording` as `capture` is deleted now, and drop the colorizing. Change
`CHANNEL_ID`, which Main's warning that notifications are off reads (decision `0046`).
