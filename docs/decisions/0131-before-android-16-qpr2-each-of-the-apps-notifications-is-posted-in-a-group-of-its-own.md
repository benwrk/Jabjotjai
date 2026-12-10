---
number: 0131
title: "Before Android 16 QPR2 each of the app's notifications is posted in a group of its own"
status: Accepted
component: app
area: capture
date: 2026-12-10
---

# 0131 — Before Android 16 QPR2 each of the app's notifications is posted in a group of its own

Amends: `0105`, `0123`
Resolves: `0105`

## Context

Two faults, one cause: the operating system groups the app's notifications under a summary of its own.

- **The heart left the status bar on Android 14 and 15 while a notice showed** (decision `0105`,
  Evidence and Consequences): the system grouped the notice with the recording's notification under a
  summary it posted, `ranker_group`, and the status bar showed that summary's icon, the ECG trace the
  notices carry (`ic_stat_capture`), in place of the heart.
- **On Android 16's first release a notice posted while another showed was not heard** (decision
  `0123`, Evidence; the backlog's "Keep a notice heard on Android 16 while another of the app's notices
  shows", which this closes): the system grouped the two as the later was posted and marked it `SILENT`.

## Decision

- **Before Android 16 QPR2 (API 36.1), every notification of the app is posted in a group of its own,
  with no summary**: the recording's as `notification-1`, each notice as `notification-<id>`
  (`inAGroupOfItsOwn`, `NotificationGroups.kt`). The system leaves a notification in a group of the app's
  out of the groups it makes as one is posted, and SystemUI shows a group without a summary as its
  notifications, each with its own icon.
- **From API 36.1 nothing changes**: the notifications are in no group, as before. There the system
  marks silent only what it takes out of the app's own groups, and the recording's notification is a
  Live Update whose chip keeps the heart.
- **On Android 16 before QPR2 the recording's notification is still colorized** (decision `0105`): by
  the source read, in a group of its own without a summary it would otherwise be grouped again by the
  system 3 s later, with the notices, under a summary whose icon the status bar would show. Colorized, it
  stayed in its own group throughout on API 36.

## Evidence

### Why, in AOSP's source

Read on 2026-12-10 from android.googlesource.com, `platform/frameworks/base`, the branches named
(`docs/observations/the-heart-in-the-status-bar-and-a-second-notice-on-android-13-to-17-emulators.md`).
The first three answer decision `0105`'s open question, why the status bar showed the group's summary in
place of the heart on API 34 and 35:

- **Before Android 16 the system groups only what the app has not grouped**: `GroupHelper
  .onNotificationPosted` groups a notification only if it has neither a group nor a sort key
  (`!sbn.isAppGroup()`, `StatusBarNotification.isAppGroup`), once `config_autoGroupAtCount`, 2, of the
  app's such notifications show (android13-release to android15-release).
- **The status bar shows one icon a group, its summary's**: `NotificationIconAreaController
  .updateIconsForLayout` takes each top-level entry's `getRepresentativeEntry()`, which for a group is its
  summary ("Filter out ambient notifications and notification children", android14-release); Android 15
  the same through `ActiveNotificationsInteractor.topLevelRepresentativeNotifications`
  (android15-release).
- **The summary's icon is not the live heart**: Android 14 gives it the small icon of the notification
  whose post made the group (`createAutoGroupSummary`, `triggeringKey`), a notice's. Android 15 gives it
  the icon all the grouped notifications share, or the app's monochrome launcher icon if they differ
  (`GroupHelper.getAutobundledSummaryAttributes`, flag `autogroup_summary_icon_update`), from the icons
  they had when the system last looked at them, which it does only when a notification is new or its
  group or flags change (`NotificationManagerService.PostNotificationRunnable`). The recording's
  notification was first posted with `ic_stat_capture`, before any heart rate, as the notices are, so
  the summary took it. Android 13 gives it the icon of the first notification of the group, the
  recording's, as it was when the group was made (`notificationsToGroup.get(0)`), and never updates it.
- **A group the app names but posts no summary for is shown as its notifications**:
  `ShadeListBuilder.pruneIncompleteGroups`, "If the group doesn't provide a summary, ignore it and add
  any children it may have directly to top-level" (android13-release to android15-release).
- **Android 16's first release marks silent what it groups as it is posted**
  (`NotificationManagerService.addAutogroupKeyLocked`, android16-release), before deciding the alert; a
  notification in a group of the app's without a summary it groups only 3 s later
  (`GroupHelper.onNotificationPostedWithDelay`, "scenario 1: group w/o summary";
  `DELAY_FORCE_REGROUP_TIME`, 3000), when it has sounded. Commit `831d5dc`, in android16-qpr1-release and
  android17-release, sets the flag only on what it takes out of an app's own group.

### What was seen

Emulators started for it, fresh, never the test phone, run without audio, with silent notifications
hidden from the status bar and the lock screen: Google's "Google APIs" x86_64 images of API 33
(`TE1A.240213.009`), API 34 (`UE1A.230829.050`) and API 35 (`AE3A.240806.043`), and AOSP's "default"
x86_64 images of API 36 (`BE2A.250530.026.D1`) and API 37 (`CE2A.260420.051.A3`); later, Google APIs
images of API 36 (`BE2A.250530.026.F3`, the newest API 36.0 image) and API 36.1 (`BE4B.251210.005`,
Android 16 QPR2), there with 0.13.0, which has this decision, and with it taken out. A probe in the app's
process ran a recording with the fake sensor and posted the notices around it as decision `0123`'s did,
plus an update of a notice beside another, and a second notice beside the first, unlocked, after the
recording stopped; it read which notification icons SystemUI showed in the status bar by their
descriptions, and the event log gave `notification_alert` and `sysui_heads_up_status`.

With the change built, against the app as released where it differs:

| | API 33 | API 34 | API 35 | API 36 | API 36.1 | API 37 |
| --- | --- | --- | --- | --- | --- | --- |
| The heart in the status bar while a notice showed | yes, changing; was a heart frozen at 74 for 2 minutes while the notification said 73 | yes, beside the notices' icons; was the notices' ECG trace alone | yes; was the ECG trace alone | yes, as before | the Live Update's chip, as before | the Live Update's chip, as before |
| A notice posted with the screen off beside another, heard | yes | yes | yes | **yes**; was beep 0, mute reason 2048 | yes | yes |
| Heard unlocked and on the lock screen, a 96 kb/s stream each | yes | yes | yes | yes | yes | yes |
| Popped up unlocked and on the lock screen with the screen on | yes | yes | yes | yes, but for 3 s when beside another notice; as released, a new one beside another did not pop up at all | yes, 5.7 s, beside another notice too | yes |
| Popped up with the screen off | no | no | no | no | no | no |
| With Do Not Disturb on | held back | held back | held back | held back | held back | held back |
| The recording's notification alerted | never | never | never | never | never | never |
| On the lock screen, silent notifications hidden | yes | yes | yes | yes | yes | yes |
| Promoted | | | | | yes | yes |
| Grouped by the system | never | never | never | the notices with each other, 3 s after each is posted | the notices with the notification as each is posted, never `SILENT` | the notices with the notification, as before |

- **On API 36 the pop-up of a notice posted beside another ended when the system grouped it**, 3 s
  after the post (`notification_autogrouped`, then `sysui_heads_up_status` 0 within 0.3 s), where a
  notice alone popped up for 5.7 s. An update of a notice beside another, heard as released too, popped
  up for 3.0 s, where it had for 5.7 s: the system takes a notification out of its group as it comes
  again in the app's group, and groups it again 3 s later.
- **A notice 7 s after another** logged mute reason 32768, `MUTE_REASON_COOLDOWN`, on API 36 and 37, and
  popped up: Android's cooldown, as decision `0123` saw, not the grouping.
- **The newest API 36.0 image, `BE2A.250530.026.F3`, behaved as `BE2A.250530.026.D1`** in every row, with
  the change and with it taken out; taken out, a notice posted beside another was grouped as it was
  posted and not heard (beep 0, mute reason 2048).
- **No image of Android 16 QPR1 is published**: every API 36.0 image in Google's SDK repository is a
  `BE2A.250530` build with the security patch of 2025-07-05, built by 2025-08-06, where QPR1 is
  `BP3A.250905.014` (`BUILD_ID` on AOSP's android16-qpr1-release and at tag `android-16.0.0_r3`; the
  first release `BP2A.250605.031.A2`, QPR2 `BP4A.251205.006`), read 2026-12-10
  (`docs/observations/the-heart-in-the-status-bar-and-a-second-notice-on-android-13-to-17-emulators.md`).
  `F3` behaved as a build without QPR1's commit `831d5dc`.
- **The API 36.1 image with the groups put on there too stands in for QPR1**, which decides the same way
  by AOSP's source where it matters (`addAutogroupKeyLocked`, the post path, `GroupHelper`; SystemUI not
  compared; the same observation). A notice posted with the screen off beside another notice was heard
  with the groups and without them (beep 1, mute reason 0). With them it was grouped 3.0 s after it
  sounded and marked `SILENT`, and an update of a notice beside another popped up for 2.95 s and a new
  notice beside another for 2.98 s, each pop-up ending as the system grouped it, where in no group each
  popped up for 5.70 s.
- **The tests**: `RecordingWithFakeSensorTest.aNoticePostedWhileTheNotificationShowsIsNotGroupedWithIt`
  passed on API 33 to 36 and failed on API 33 to 35 with the change taken out, a `ranker_group` summary
  showing; `NoticeChannelTest.aNoticePostedWhileAnotherShowsIsNotMadeSilent` passed on all five images,
  three times on API 36, and failed on API 36 with the change taken out, the notice `SILENT`. The tests
  decisions `0105` and `0123` rest on passed on all five. On `F3` both passed, and with the change taken
  out the second-notice one failed, as on API 36. On API 36.1 the second-notice one passed with the
  change, without it and with the groups put on there too, and the grouping one was skipped; with the
  groups there, `RecordingWithFakeSensorTest.aNoticePostedWhileTheNotificationShowsIsNotMadeSilent`
  failed, the recording's notification, not colorized on API 36.1, grouped with the notice.

## Rejected

**Giving the notices the heart as their small icon.** On API 34 the status bar then showed one icon for
the group, the summary's: a heart frozen at the heart rate of the moment the group was made, 73 while
the notification said 76 and then 74, and no icon for the notices. A heart that does not change is
worse than none.

**The app's own group and summary for all its notifications, the summary carrying the heart.** On API
34 the heart stayed and changed, but only through posting the summary again every second beside the
notification, and the notices' icons left the status bar while one showed, as the group showed one
icon. The summary would also have to go exactly when its last child did: from Android 16 the system
takes a summary left without children as one more notification of the app's to group
(`isGroupSummaryWithoutChildren`, android16-release).

**The notices in a group of the app's with a summary of the app's, the recording's notification in
none.** It kept the heart on API 34 and every notice heard on API 36, never grouped again by the system.
But the summary has to go when the last notice goes, and a notice also goes when it is tapped or swiped
away, which the app would have to follow with more code: a summary left behind shows alone, as a
notification with nothing to say, before Android 16 (`pruneIncompleteGroups`: "For any other summary
with no children, promote the summary"), and one more to group from Android 16; on API 36 the trial's
summary was left showing once the notices were taken back. The groups of their own need nothing taken
back.

**Taking back the notice that shows before posting another.** What the earlier said is lost, such as
that a recording resumed.

**Leaving it to QPR1.** It reports API 36.0 as the first release does, and which devices run either is
not known.

## Consequences

- The status bar shows the heart beside the notices' icons on Android 13 to 15, where it showed the
  notices' icon alone, and on Android 13 the heart's number goes on changing.
- On Android 16's first release a notice posted beside another is heard, and pops up when the screen is
  on, where it did neither, but only for the 3 s until the system groups the two under a summary of its
  own and marks both `SILENT`, as `getActiveNotifications` shows, after they have sounded. An update of
  a notice beside another, heard before this decision too, also pops up for 3 s where it did for about
  6 s. A notice alone pops up for about 6 s, as before.
- On Android 16 QPR1, which reports API 36.0 too, the groups gain nothing and cost one thing, by the
  API 36.1 image standing in for it (Open): a notice posted or updated beside another is heard either
  way, and pops up for 3 s where in no group it would for about 6 s. The cost is kept rather than
  telling QPR1 apart from the first release by the branch its build ID names (`BP3A` against `BP2A`,
  Evidence): no published image could test such a check, and taking a first-release build for QPR1
  would make a second notice silent again, worse than the shorter pop-up. One UI keeps Google's form
  there (`ro.build.id` `CP2A.260605.016` on the test phone, One UI 9, Android 17, read 2026-12-10);
  other makers' builds were not looked at.
- The notices no longer share one entry in the shade and on the lock screen with the recording's
  notification on Android 13 to 15: each is a notification of its own, as they were before Android
  grouped them.
- Decision `0105`'s consequence, that on Android 14 and 15 the status bar shows the app's plain icon in
  place of the heart while a notice shows, and decision `0123`'s, that on Android 16's first release a
  notice posted while another shows is made silent, no longer hold.

## Open

- **Android 16 QPR1**, which reports API 36.0, was not run: Google publishes no image of it (Evidence).
  On the API 36.1 image standing in for it, a notice posted beside another notice was heard with the
  groups and without them, and with them its pop-up ended at 3 s, as the system grouped it, where in no
  group it lasted 5.7 s. Not seen on a QPR1 build itself.
- **Device makers' builds of Android 13 to 16**, such as One UI 5 to 8, may group notifications their own
  way, as One UI 9 does (decision `0105`, Evidence). Not seen.

## To undo it

Take out `inAGroupOfItsOwn` from `CaptureService.notification` and `StoppedNotification.post`. The heart
then leaves the status bar on Android 14 and 15 while a notice shows, and on Android 16's first release a
notice posted beside another is silent again.
