# The heart in the status bar and a second notice on Android 13 to 17 emulators

Why the status bar lost the recording's heart on Android 14 and 15 while a notice showed, why on
Android 16's first release a notice posted while another showed was not heard, and what each way of
grouping the app's notifications did about both. The evidence for decision `0131`.

Seen on 2026-12-10 on emulators started for it, fresh, never the test phone, run without audio, one
at a time: Google's "Google APIs" x86_64 images of API 33 (`TE1A.240213.009`), API 34
(`UE1A.230829.050`) and API 35 (`AE3A.240806.043`), and AOSP's "default" x86_64 images of API 36
(`BE2A.250530.026.D1`, Android 16's first release) and API 37 (`CE2A.260420.051.A3`). On each, "Hide
silent notifications in status bar" was turned on, silent notifications were hidden from the lock
screen (`lock_screen_show_silent_notifications 0`), and a swipe lock screen was turned on.

## How

A probe, an instrumentation in the app's own process with the fake sensor, ran a recording for about 2
minutes and, while it ran, posted the notice that nothing is received with the device unlocked, the
notice of no skin contact in its place on the lock screen with the screen on, the notice that a
recording may have stopped with the screen off, beside the notice of no skin contact, and 32 s later,
unlocked, the notice of missing streams in the place of no skin contact, an update of a notice beside
another. With the recording stopped it posted the notice that a recording may have stopped alone,
unlocked, and, in the committed build with the change and with it taken out, 7 s later and beside it,
the notice that nothing is received; then the first alone with Do Not Disturb on. At each step it saved a screenshot, `dumpsys
notification --noredact` and the content descriptions of the notification icons SystemUI showed at the
top of the screen ("Jabjotjai notification: <title>", read through the accessibility windows, which
needs no `uiautomator`; on API 36 and 37 the descriptions were empty and the screenshots were read
instead). The event log gave `notification_alert` (key, buzz, beep, blink, and from API 35 the
cooldown state and the mute reason) and `sysui_heads_up_status`, which SystemUI logs as 1 when a pop-up
shows and 0 when it goes; the media server's log, the nominal bit rate of each sound opened, 96 kb/s
for the app's chime. Image flags were read with `aflags list`, as root.

Ways tried, by a build that took the way from the instrumentation's arguments (never committed):

| Way | The recording's notification | The notices |
| --- | --- | --- |
| As released | in no group | in no group |
| Groups of their own (the change) | group `notification-1`, no summary | group `notification-<id>`, no summary |
| The heart on the notices | in no group | in no group, small icon the recording's heart as last posted |
| One group of the app's | group `recording` | group `recording`, with a summary of the app's on the channel `recording`, carrying the heart, posted with each update of the notification |
| A group of the notices' own | in no group | group `notices`, with a summary of the app's, posted after each notice and taken back once none shows |

The change was then built as it is committed, before Android 16 QPR2 only, and run on all five images
with the notification tests, and with the change taken out (the helper returning the builder as it was)
to see the new tests fail.

## What was seen

### Before Android 16: the heart

| | API 33 | API 34 | API 35 |
| --- | --- | --- | --- |
| As released: icons in the status bar while a notice showed | the summary's alone, a heart frozen at 74 for 2 minutes while the notification said 73 | the summary's alone, the notices' ECG trace | the summary's alone, the ECG trace |
| As released: the system's summary | `ranker_group`, on `recording`, icon a bitmap, the heart as it was | `ranker_group`, on `notices`, icon `ic_stat_capture` | `ranker_group`, on `notices`, icon `ic_stat_capture`, visibility public |
| Groups of their own: icons while a notice showed | the heart, changing (74, 73, 74, 76), and each notice's | the heart, changing (74, 73), and each notice's | the heart, changing (74, 73, 74, 76), and each notice's |
| Groups of their own: a summary of the system's | none | none | none |

- **As released, the heart came back once the notices went**: the system's summary stayed while the
  recording's notification was its only child, and SystemUI shows a group of one child as that child.
- **The heart on the notices** (API 34): one icon in the status bar while a notice showed, the
  summary's, a heart frozen at 73 while the notification said 76 and then 74; the notices' own icons
  not shown.
- **One group of the app's** (API 34): one icon while a notice showed, the app's summary's, a heart that
  changed as the summary was posted again each second; the notices' icons not shown.
- **A group of the notices' own** (API 34): the heart and the summary's icon.
- In every way, on all three images, the notices were heard (beep 1, a 96 kb/s stream opened each time), popped up unlocked
  and on the lock screen with the screen on for about 6 s, did not pop up with the screen off, and
  were held back with Do Not Disturb on (no `notification_alert`); the recording's notification logged
  no `notification_alert` at all; and on the lock screen, silent notifications hidden, the recording's
  notification showed beside the notices.
- **API 35's image enables `autogroup_summary_icon_update`** (and not `check_autogroup_before_post`).

### Android 16's first release: a second notice

`aflags` on the API 36 image: `check_autogroup_before_post`, `notification_force_grouping`,
`notification_silent_flag`, `autogroup_summary_icon_update` and `notification_force_group_singletons`
enabled.

| | As released (the new notice: the change taken out) | Groups of their own | A group of the notices' own |
| --- | --- | --- | --- |
| A notice posted with the screen off beside another | beep 0, mute reason 2048, `SILENT` | **beep 1**, mute reason 0 | beep 1 |
| The two notices 3 s later | grouped under the system's summary, both `SILENT` | grouped under the system's summary (logged with mute reason 1024), both `SILENT` | in the app's group, never `SILENT` |
| An update of a notice beside another, unlocked | beep 1, popped up 5.7 s | beep 1, popped up **3.0 s** | beep 1, popped up 5.7 s |
| A new notice beside another, unlocked, 7 s after it | beep 0, mute reason 2048, no pop-up | popped up 3.0 s; beep 0, mute reason 32768 | not tried |
| The heart in the status bar | yes | yes, changing | yes |
| The recording's notification | colorized, in no group, never alerting (mute reason 32) | colorized, in `notification-1` throughout, never grouped, never alerting | as released |

- **The pop-up of a notice posted beside another ended when the system grouped it**, 3 s after the
  post: `notification_autogrouped` for it, the system's summary posted, and `sysui_heads_up_status` 0
  within 0.3 s. An update of a notice the system had grouped was first taken out of the group
  (`notification_unautogrouped`), as it came again in the app's group, then grouped again 3 s later.
- **Cooldown**: the new notice 7 s after the first logged mute reason 32768, `MUTE_REASON_COOLDOWN`, as
  decision `0123` saw notices seconds apart do; it is not the grouping's, which logs 2048.
- **A group of the notices' own**: the trial took the summary back only once the app had cancelled every
  notice, and read the notices as gone too soon, so the summary was left showing alone once they were
  taken back.
- Lock screen, Do Not Disturb (mute reason 512, no pop-up), the screen off (no pop-up) and the alone
  notices (heard, about 6 s pop-ups) the same in every way.

### Android 17

With the change built, nothing differs on API 37, where the app posts in no group: the recording's
notification was promoted (`PROMOTED_ONGOING`), its chip "HR 7x" with the heart showed throughout, and
the notices were grouped with it under the system's summary, never `SILENT`, heard, popped up for 5.7 s
unlocked and on the lock screen; with the screen off heard without a pop-up; the new notice beside
another 7 s after the first popped up, with mute reason 32768 (cooldown); held back with Do Not Disturb.

### The tests

| | API 33 | API 34 | API 35 | API 36 | API 37 |
| --- | --- | --- | --- | --- | --- |
| With the change | 8 passed | 8 passed | 8 passed | 9 passed, three runs | 9 passed, the grouping one skipped |
| The change taken out | the grouping one failed: a `ranker_group` summary | the same | the grouping one failed: a `ranker_group` summary | the second-notice one failed: `flags=AUTO_CANCEL|SILENT` | not run |

The second-notice test first read the flags as soon as the notice was listed, and passed with the
change taken out: `getAppActiveNotifications` lists an app's enqueued notifications too, before the
system has decided anything about them (`NotificationManagerService`, android16-release, read
2026-12-10). It now reads them a second later.

## What explains it, from AOSP's source

Read on 2026-12-10 from android.googlesource.com, `platform/frameworks/base`, the branches named.

- **Before Android 16 the system groups only notifications in no group of the app's**:
  `GroupHelper.onNotificationPosted` calls `maybeGroup` only for `!sbn.isAppGroup()`, true when the
  notification has neither a group nor a sort key (`StatusBarNotification.isAppGroup`), once
  `mAutoGroupAtCount` (`config_autoGroupAtCount`, 2) such notifications of the app show
  (android13-release, android14-release, android15-release).
- **Which icon the summary takes**: android14-release gives it the small icon of the notification whose
  post made the group (`addAutoGroupSummary(..., sbn.getKey(), ...)`, `createAutoGroupSummary`:
  `setSmallIcon(adjustedSbn.getNotification().getSmallIcon())`), the notice's. android15-release, with
  `autogroup_summary_icon_update`, gives it the icon every grouped notification shares, else the app's
  monochrome launcher icon, else a generic one (`getAutobundledSummaryAttributes`,
  `getMonochromeAppIcon`), from the attributes it stored when it last looked at each notification. It
  looks only when a notification is new or its group or flags change
  (`NotificationManagerService.PostNotificationRunnable`: `oldSbn == null ||
  !Objects.equals(oldSbn.getGroup(), n.getGroup()) || oldSbn.getNotification().flags !=
  n.getNotification().flags`, android14-release and android15-release), and the recording's
  notification is first posted before any heart rate, with `ic_stat_capture`, the notices' icon. So
  every child "shares" `ic_stat_capture`, and the summary takes it. android13-release gives it the icon
  of the first notification grouped (`notificationsToGroup.get(0)` of a `LinkedHashSet`), the recording's,
  as it is at that moment, and changes only the summary's flags afterwards
  (`updateAutobundledSummaryFlags`).
- **The status bar shows one icon a group**: `NotificationIconAreaController.updateIconsForLayout`
  takes `mNotificationEntries.get(i).getRepresentativeEntry()`, "Filter out ambient notifications and
  notification children", and `GroupEntry.getRepresentativeEntry()` returns the summary
  (android14-release); android15-release's `NotificationIconsInteractor` takes
  `ActiveNotificationsInteractor.topLevelRepresentativeNotifications`, a group's summary.
- **A group without a summary is shown as its notifications**, and a group of a summary and one child
  as the child: `ShadeListBuilder.pruneIncompleteGroups`, "If the group doesn't provide a summary,
  ignore it and add any children it may have directly to top-level", and `MIN_CHILDREN_FOR_GROUP` 2
  (android13-release to android15-release). A summary with no children is shown alone: "For any other
  summary with no children, promote the summary".
- **Android 16's first release marks silent what it groups**: `addAutogroupKeyLocked` sets
  `FLAG_SILENT` under `notificationForceGrouping()`, before the alert is decided for a notification
  grouped as it is posted (android16-release). A notification in a group of the app's is not grouped as
  it is posted: `onNotificationPosted` sends it to `maybeUngroupOnAppGrouped`, which takes it out of a
  group the system had put it in; `onNotificationPostedWithDelay`, 3 s later
  (`DELAY_FORCE_REGROUP_TIME`, 3000), groups it with the others of its section if its group has no
  summary ("scenario 1: group w/o summary"). A colorized foreground service's notification is in no
  section (`isNotificationGroupable`), so it is never grouped. Commit `831d5dc`, in
  android16-qpr1-release and android17-release, sets the flag only for a notification in a group of the
  app's (decision `0105`, read 2026-12-09; the commit's diff read again 2026-12-10).
- **Android 16 also groups an app's own groups** that hold one or two notifications once it has 6 such
  (`groupSparseGroups`, `AUTOGROUP_SPARSE_GROUPS_AT_COUNT` 6, `MIN_CHILD_COUNT_TO_AVOID_FORCE_GROUPING`
  3), and takes a summary left without children as one more notification to group
  (`isGroupSummaryWithoutChildren`), android16-release.

Not known: what device makers' builds of Android 13 to 16 do with groups, such as One UI 5 to 8; what
Android 16 QPR1, which reports API 36.0, does, read only in its source.
