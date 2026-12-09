# The recording's notification channel on Android 13 to 17 emulators

What Android did with the running recording's notification, and with the app's other notices posted
while it showed, for each of four ways of posting it on Android 16 and 17, and for the way decision
`0105` chose on Android 13, 14 and 15 (below). The evidence for decision `0105` and the backlog's
"Decide between decisions 0066 and 0105 on the notification's channel".

Seen on 2026-12-09, on two emulators started for it from AOSP's "default" x86_64 images, fresh, never
the test phone:

- **API 36**: build `BE2A.250530.026.D1`, Android 16, `SDK_INT_FULL` 36.0, the image CI's emulator
  job runs.
- **API 37**: build `CE2A.260420.051.A3`, Android 17.

On both, "Notifications on lock screen" was set to hide silent ones
(`settings put secure lock_screen_show_silent_notifications 0`), and "Hide silent notifications in
status bar" was on: the API 37 image had it on from the start, and `dumpsys notification` said
`hideSilentStatusBar=true` before anything was changed; on the API 36 image it was off
(`hideSilentStatusBar=false`) until turned on in Settings > Notifications. A swipe lock screen was
turned on (`locksettings set-disabled false`) before the runs that show the lock screen.

## How

A probe, an instrumentation in the app's own process with the fake sensor, ran a recording for about 6
minutes. While it ran, about 45 s apart, it posted the notice that nothing is received; the notice of
missing streams, heard, and 6 s later the same reworded for fewer streams, posted to alert only once;
the notice that a recording may have stopped; and, by holding every stream, the capture service's own
notice that nothing is received. After the recording was stopped it posted the notice that a recording
may have stopped once more, alone. At each step it saved `dumpsys notification --noredact` and a
screenshot. Logcat and the event log were kept throughout: each `notification_alert` line gives the
notification's key, then buzz, beep, blink, the cooldown state ("politeness") and the mute reason.
SystemUI's own log buffer (`dumpsys activity service com.android.systemui/.SystemUIService buffers`)
gave its decisions on peeking.

The four ways:

| Way | Channel | Colorized |
| --- | --- | --- |
| A, as released | `capture`, `IMPORTANCE_LOW` | no |
| B | `recording`, `IMPORTANCE_DEFAULT`, no sound (`setSound(null, null)`), no vibration | no |
| C | as B | on API 36.0 only |
| D | as A | on API 36.0 only |

In every way the notification is posted with `setOnlyAlertOnce(true)` and ongoing, as a foreground
service's, and without AndroidX's `setSilent`. C and D are the same as B and A on API 37, where the app
asks for a Live Update instead. The mute reasons are AOSP's `NotificationAttentionHelper` constants
(android16-release, read 2026-12-09): 0 not muted, 32 `NOT_AUDIBLE`, 64 `SILENT_UPDATE`, 1024
`GROUP_ALERT`, 2048 `FLAG_SILENT`.

## What was seen

| | A, API 36 | A, API 37 | B, API 36 | B, API 37 | C, API 36 | D, API 36 |
| --- | --- | --- | --- | --- | --- | --- |
| The notification beeps, buzzes or blinks | never | never | never | never | never | never |
| Its icon, silent icons hidden | gone | chip "HR 74" | heart | chip "HR 73" | heart | heart |
| On the lock screen, silent ones hidden | no | no | not seen | yes | yes | no |
| Promoted (`PROMOTED_ONGOING`) | no | yes | no | yes | no | no |
| The notices heard (beep 1, mute 0) | yes | yes | **no** | yes | yes | yes |
| The notices grouped with it | no | no | yes | yes | no | no |

- **The notification itself never alerted.** On the channel of default importance, each of its posts,
  about one a second, logged `notification_alert` with buzz, beep and blink 0 and mute reason 32 (314
  posts in B on API 36, 319 on API 37); on the low channel, 0, 0 and 0 with mute reason 0. SystemUI
  logged "PEEK suppressed: importance < HIGH" for each of its updates that its log buffer still held,
  about the last hundred, on both images.
- **On the low channel the icon went** on API 36 with silent icons hidden, and on both images the
  notification was left off the lock screen with silent notifications hidden there, though on API 37
  it was promoted and its chip showed in the status bar.
- **On the channel of default importance (B), on API 36, every notice posted while the notification
  showed was silenced.** Each was put in the group `0|com.benwrk.jabjotjai|g:Aggregate_AlertingSection`
  with the notification, under a summary the system posted (on the notice's channel, ongoing, group
  alert behaviour 2, logged with mute reason 1024), gained the flag `SILENT`, which the app never sets,
  and logged beep 0 with mute reason 2048. The one exception was the capture service's own notice that
  nothing is received, posted twice within a second: the first post was silenced, the second, an update
  of a notice already grouped, beeped. Posted after the recording had stopped, the notice beeped and was
  not grouped. On API 37 the notices were grouped the same way but not marked `SILENT`, and beeped.
- **Colorized (C and D), the notification was never grouped** on API 36 and the notices beeped. It was
  drawn filled with a slate blue, its text and actions light, at the top of the shade above the
  "Silent" header; the only other notifications were the system's silent ones.
- **The notice reworded for fewer streams** logged mute reason 64 (`SILENT_UPDATE`) in every way, as it
  is posted to alert only once.
- **Cooldown was the same in every way.** A notice about 45 s after the one before logged politeness 1,
  the softened state, on both images, with the low channel too. So the notification's own posts did not
  drive it.
- **Moving to the new channel**: installed over A, B's first recording left `capture` marked
  `mDeleted=true` in `dumpsys notification`, and the new channel `recording` at importance 3.
- **Two of the app's notices at once are silenced the same way on API 36, whatever the recording's
  channel.** In a later run, with the recording stopped, the notice that nothing is received, posted
  6 s after the notice that a recording may have stopped and while it still showed, was grouped with
  it under the system's summary; both gained `SILENT`, and the later one logged beep 0 with mute
  reason 2048. Both notices are on the channel `stopped`, so the recording's channel plays no part.
  Not tried on API 37.
- **The posting app is given the flag back**: on API 36, `NotificationManager.getActiveNotifications`
  returned the silenced notice with `flags=AUTO_CANCEL|SILENT`, which is what the instrumented test
  `aNoticePostedWhileTheNotificationShowsIsNotMadeSilent` reads. With the colorizing taken out it
  failed so; with it, it passed on both images.

The lock screen in B on API 36 was not seen, as the first runs had no lock screen; C differs from B
there only in being colorized, which the lock screen's filter does not look at (below).

## What explains it, from AOSP's source

Read on 2026-12-09 from android.googlesource.com, `platform/frameworks/base`, the branches named:

- **Android 16 groups an app's ungrouped notifications by section** once two show
  (`services/core/.../notification/GroupHelper.java`, `maybeGroupWithSections`;
  `config_autoGroupAtCount` 2 in `core/res/res/values/config.xml`; android16-release). The sections
  are "AlertingSection", importance `>= IMPORTANCE_DEFAULT`, and "SilentSection", below it, so on the
  low channel the notification and a notice are never in the same one.
- **Android 16's first release marks every notification it so groups silent**:
  `NotificationManagerService.addAutogroupKeyLocked`, under `notificationForceGrouping()`, sets
  `r.getNotification().flags |= Notification.FLAG_SILENT` (android16-release), and does so before the
  notification is considered for alerting. `NotificationAttentionHelper` then returns
  `MUTE_REASON_FLAG_SILENT` for it. Commit `831d5dc7dd2249035b0fd55f3dfc75d886072c35`, "Set FLAG_SILENT
  only for autogrouping updates", limits the flag to notifications the app grouped itself; it is in
  android16-qpr1-release and android17-release, not android16-release. The flags it depends on,
  `notification_force_grouping`, `notification_silent_flag` and `check_autogroup_before_post`, were
  enabled on the API 36 image (`aflags list`, as root).
- **A colorized foreground service's notification is never grouped so**: `GroupHelper` leaves out
  `notification.isForegroundService() && notification.isColorized() && record.getImportance() >
  IMPORTANCE_MIN` (android16-release). `Notification.isColorized()` holds with the default color: "If
  the color is COLOR_DEFAULT this will be true, even though the actual appearance of the notification
  may not be 'colorized'" (SDK 37 source). SystemUI puts such a notification in its foreground-service
  section, after heads-up notifications and before the alerting ones, which is not a silent section
  (`ColorizedFgsCoordinator`, `NotifCoordinators.setSilentSections`, android16-release and
  android17-release), so its status-bar icon is kept with silent icons hidden.
- **The lock screen goes by importance, not section**: with silent notifications hidden there,
  `KeyguardNotificationVisibilityProvider` shows only what `HighPriorityProvider.isExplicitlyHighPriority`
  accepts, importance `>= IMPORTANCE_DEFAULT` (android16-release and android17-release). So a promoted or
  colorized notification on the low channel is hidden there.
- **The notification never feeds cooldown**: the cooldown state is updated only at the end of
  `shouldMuteNotificationLocked`, after the returns for "not audible" and for an update that alerts
  only once, and the time of the last alert only when something buzzed or beeped
  (`NotificationAttentionHelper`, android16-release and android17-release).

Not known: whether the API 36 image's flags are those of every Android 16 build, which Android 16
devices run the first release's code and which QPR1's (both report API 36.0), what device makers'
builds do.

## On Android 13, 14 and 15

Seen on 2026-12-09 on three more emulators started for it, from Google's "Google APIs" x86_64
images, fresh, never the test phone, with decision `0105` built, which on these versions is way B, as
it colorizes only on API 36.0:

- **API 33**: build `TE1A.240213.009`, Android 13.
- **API 34**: build `UE1A.230829.050`, Android 14.
- **API 35**: build `AE3A.240806.043`, Android 15.

On each, "Hide silent notifications in status bar" was off from the start and was turned on in
Settings > Notifications (`hideSilentStatusBar=true` after), silent notifications were hidden from
the lock screen (`lock_screen_show_silent_notifications 0`), and a swipe lock screen was turned on. A
probe, an instrumentation in the app's own process with the fake sensor, ran a recording for about 2
minutes and, while it ran, posted the notice that nothing is received with the device unlocked, the
notice of no skin contact on the lock screen with the screen on, and the notice that a recording may
have stopped with the screen off; then, with the recording stopped, the notice that a recording may
have stopped alone. It saved a screenshot and `dumpsys notification --noredact` at each step; SystemUI's
log buffer `NotifInterruptLog` gave its decisions on heads-up notifications. Before Android 16,
`notification_alert` has no mute reason, and is logged only when something buzzed, beeped or blinked,
or on Android 15 when cooldown applies (`NotificationManagerService.buzzBeepBlinkLocked`,
android13-release and android14-release; `NotificationAttentionHelper`, android15-release; read
2026-12-09).

| | API 33 | API 34 | API 35 |
| --- | --- | --- | --- |
| The notification beeps, buzzes or blinks | never | never | never |
| Its icon, silent icons hidden | heart | heart, until a notice came | heart, until a notice came |
| On the lock screen, silent ones hidden | yes | yes | yes |
| The notices heard (beep 1) | yes | yes | yes |
| The notices grouped with it | yes | yes | yes |

- **The notification never alerted.** No `notification_alert` was logged for it on any of the three,
  over about a hundred posts each, and SystemUI logged "No heads up: unimportant notification" (API 33
  and 34) or "PEEK suppressed: importance < HIGH" (API 35) for its updates.
- **The notices were heard**: each logged buzz 0, beep 1 and blink 0, unlocked, on the lock screen
  and with the screen off, and none gained the flag `SILENT`.
- **The system grouped each notice with the notification**, under a summary of its own,
  `ranker_group`, as soon as a notice showed beside it; the notices were heard all the same. The
  summary took the small icon of one of the two: on API 33 the heart, the summary posted on
  `recording`; on API 34 and 35 the app's plain icon, the summary posted on `stopped`. On API 34 and
  35 the status bar then showed that plain icon in place of the heart, so the heart is not in the
  status bar while a notice shows. Why, read in AOSP's source on 2026-12-10: the status bar shows one
  icon a group, its summary's, and the summary took the icon the notifications shared when the system
  last looked at them, or the notice's, the app's plain icon being the notices' ECG trace,
  `ic_stat_capture`; on API 33 the heart as it was when the group was made, which seen again on
  2026-12-10 stayed at 74 for 2 minutes while the notification said 73
  (`docs/observations/the-heart-in-the-status-bar-and-a-second-notice-on-android-13-to-17-emulators.md`).
- **On the lock screen** the notification showed with silent notifications hidden there, in one group
  with the notice while one showed.
- **A first run on API 34**, 5 minutes after the emulator started, with SystemUI answering slowly
  ("System UI isn't responding" once before it), showed no icon of the app in the status bar until
  the notice came; a second run, 8 minutes later, showed the heart. Mechanism unconfirmed.
