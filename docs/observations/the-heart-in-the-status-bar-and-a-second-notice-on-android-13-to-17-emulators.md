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

Later the same day, looking for Android 16 QPR1, of which Google publishes no image (below), two more
were run the same way, one at a time: Google's "Google APIs" x86_64 images of API 36
(`BE2A.250530.026.F3`, the newest API 36.0 image Google publishes) and API 36.1 (`BE4B.251210.005`,
Android 16 QPR2), each reading back its `ro.build.id` and `ro.build.version.sdk_full`, 36.0 and 36.1. On
the API 36.1 image "Hide silent notifications in status bar" was already on.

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

On the later two images the probe and the tests ran with 0.13.0 as built, with the change taken out as
decision `0131` says to undo it (`inAGroupOfItsOwn` removed from `CaptureService.notification` and
`StoppedNotification.post`), and, on API 36.1 only, with the groups on there too (the helper's version
check removed), which is what Android 16 QPR1, reporting API 36.0, gets from the app. None of these
builds was committed.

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

### Android 16 QPR1: no image of it is published

Every API 36.0 system image in Google's SDK repository carries the first release's branch code and was
built before the date in QPR1's build ID:

- **The repository's lists** (`dl.google.com/android/repository/sys-img/<tag>/sys-img2-4.xml` for
  `android`, `google_apis` and `google_apis_playstore`, read 2026-12-10) hold, for API 36.0, the AOSP
  `default` r02 (`BE2A.250530.026.D1`, run above), Google APIs r07 (`BE2A.250530.026.F3`),
  `android-36-ext19` r01 (`BE2A.250530.026.E1`) and `android-36-ext18` r01 (`BE2A.250530.021.A1`), the
  Play Store images of the same three (r07 `D1`, `E1`, `A1`) and the 16 KB page-size r07s (`F3`), each
  read from the `build.prop` in its zip. All have security patch 2025-07-05 and were built between
  2025-06-26 and 2025-08-06. The only later API 36 image is the API 36.1 r04, `BE4B.251210.005`, built
  2025-12-11.
- **QPR1's build is `BP3A.250905.014`**: the `BUILD_ID` that AOSP's `build/make/core/build_id.mk` sets on
  android16-qpr1-release and at the tag `android-16.0.0_r3`, where android16-release sets
  `BP2A.250605.031.A2` and android16-qpr2-release `BP4A.251205.006` (android.googlesource.com, read
  2026-12-10). source.android.com's build numbers page lists the same tags, maps API 36 to 25Q2 and API
  36.1 to "Android16 QPR2", 25Q4, and defines a build ID as `PVBB.YYMMDD.bbb[.Cn]`, where `BB` "is an
  alphanumeric code that allows Google to identify the exact code branch the build was made from" and
  `YYMMDD` "identifies the date when the release is branched from or synced with the development branch"
  (source.android.com/docs/setup/reference/build-numbers, read 2026-12-10). QPR1's betas were `BP31.*`
  builds and had emulator images then (developer.android.com/about/versions/16/release-notes-qpr, read
  2026-12-10); none is listed now.
- So the API 36.0 images' `BB` is `2A`, the first release's, where QPR1's is `3A` and its betas' `31`, and
  the QPR2 image's `4B` goes with QPR2's `4A`. Google lists no emulator builds, so that an emulator
  build's `BB` names the same branch as AOSP's is by analogy. The image `BE2A.250530.026.F3` also
  behaved as a build without QPR1's commit `831d5dc` (below).

### The newest API 36.0 image

On `BE2A.250530.026.F3` everything was as on `BE2A.250530.026.D1`, with the change and with it taken out;
`aflags` showed the same five flags enabled.

| | With the change | The change taken out |
| --- | --- | --- |
| A notice posted with the screen off beside another | beep 1, mute reason 0, a 96 kb/s stream; grouped 3.0 s after its alert | grouped as it was posted; beep 0, mute reason 2048, no stream |
| An update of a notice beside another, unlocked | beep 1, popped up 2.98 s, ended as the system grouped it again | beep 1, popped up 5.70 s |
| A new notice beside another, unlocked, 7 s after it | popped up 2.97 s; beep 0, mute reason 32768 | beep 0, mute reason 2048, no pop-up |
| The heart in the status bar while a notice showed | yes, beside the notices' icon | not looked at |
| The recording's notification | in `notification-1` throughout, never grouped, never alerting | in no group, never grouped, never alerting |

- **The image is not QPR1**: with the change taken out, a notice posted beside another was grouped as it
  was posted and marked silent (mute reason 2048, `MUTE_REASON_FLAG_SILENT`), as the first release's
  `addAutogroupKeyLocked` does and QPR1's, after commit `831d5dc`, does not for a notification in no group
  of the app's; on the API 36.1 image such a notice was grouped as it was posted and heard.
- A notice alone popped up for 5.7 s unlocked with both builds. One on the lock screen with the screen on
  was logged as popped up until the screen went off 21 s later, with both builds, where on `D1` it went
  after 5.9 s; mechanism unconfirmed.

### Android 16 QPR2

On `BE4B.251210.005` 0.13.0 posts its notifications in no group, so the change taken out made no
difference, as the probe and the tests showed. With the groups on there too, as QPR1 gets them:

| | 0.13.0 (in no group) | The groups on, as on QPR1 |
| --- | --- | --- |
| A notice posted with the screen off beside another | grouped as it was posted, never `SILENT`; beep 1, mute reason 0, a 96 kb/s stream | beep 1, mute reason 0, a 96 kb/s stream; grouped 3.0 s after its alert, then `SILENT` |
| An update of a notice beside another, unlocked | beep 1, popped up 5.70 s | beep 1, popped up 2.95 s, ended as the system grouped it again |
| A new notice beside another, unlocked, 7 s after it | grouped as it was posted; beep 0, mute reason 32768; popped up 5.70 s | beep 0, mute reason 32768; popped up 2.98 s, ended as the system grouped it |
| A notice while only the recording's notification showed, unlocked and on the lock screen | grouped with it as it was posted; heard, popped up 5.7 s | heard, popped up 2.98 s and 3.36 s, ended as the system grouped the two |
| The recording's notification | promoted (`PROMOTED_ONGOING`), its chip "HR 7x" with the heart at every step; in no group, grouped with the first notice as it was posted, never `SILENT`, never alerting | promoted, in `notification-1`; grouped with the notices 3 s after the first, taken out as each update came in its group and grouped again 3 s later, `SILENT` while grouped; never alerting |

- With 0.13.0 the notices were never `SILENT`; the system's summary was. A notice alone after the
  recording stopped popped up for 5.7 s with every build; screen off, no pop-up; Do Not Disturb, held back
  (mute reason 512); on the lock screen, silent notifications hidden, the recording's notification
  showed beside the notice.
- With the groups on, the recording's notification is grouped by the system as the notices are: on API
  36.1 it is not colorized, so it is one more notification of the app's to group. On QPR1 the app
  colorizes it (decision `0105`), and a colorized foreground service's notification is never grouped
  (`isNotificationGroupable`, android16-qpr1-release), so there only the rows of a notice beside another
  notice apply.
- `aflags` showed `notification_force_grouping`, `notification_silent_flag`,
  `autogroup_summary_icon_update` and `notification_force_group_singletons` enabled;
  `check_autogroup_before_post` was not listed.

### Android 17

With the change built, nothing differs on API 37, where the app posts in no group: the recording's
notification was promoted (`PROMOTED_ONGOING`), its chip "HR 7x" with the heart showed throughout, and
the notices were grouped with it under the system's summary, never `SILENT`, heard, popped up for 5.7 s
unlocked and on the lock screen; with the screen off heard without a pop-up; the new notice beside
another 7 s after the first popped up, with mute reason 32768 (cooldown); held back with Do Not Disturb.

### The tests

| | API 33 | API 34 | API 35 | API 36 | API 36, `F3` | API 36.1 | API 37 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| With the change | 8 passed | 8 passed | 8 passed | 9 passed, three runs | 9 passed, the Live Update one skipped | 9 passed, the grouping one skipped | 9 passed, the grouping one skipped |
| The change taken out | the grouping one failed: a `ranker_group` summary | the same | the grouping one failed: a `ranker_group` summary | the second-notice one failed: `flags=AUTO_CANCEL|SILENT` | the same | 9 passed, the grouping one skipped | not run |
| The groups on API 36.1 too | | | | | | `aNoticePostedWhileTheNotificationShowsIsNotMadeSilent` failed: the notice `SILENT`, grouped with the recording's notification after 3 s; the second-notice one passed | |

The second-notice one passed on API 36.1 with every build: it reads the flags 1 s after the post, before
the system groups again.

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
- **QPR1 and QPR2 decide the same way where it matters here**, so the API 36.1 image with the groups on
  stands in for QPR1 (read 2026-12-10, android16-qpr1-release against android16-qpr2-release):
  `addAutogroupKeyLocked` is the same in both, setting `FLAG_SILENT` only inside `isAppGroup()`; the
  post path in `NotificationManagerService`, from `mGroupHelper.onNotificationPosted` through the
  3 s `onNotificationPostedWithDelay` (`DELAY_FORCE_REGROUP_TIME`, 3000), is the same up to the alert,
  before which QPR2 adds only a check for summaries whose children are all bundled; and `GroupHelper`
  differs only in bundles (notification classification), updating an aggregate summary's attributes and
  taking back an empty one. Both leave a colorized foreground service's notification out
  (`isNotificationGroupable`). SystemUI was not compared: why a pop-up ends as its notification is
  grouped was not read, but it ended so on the first release's two images and on QPR2's.

Not known: what device makers' builds of Android 13 to 16 do with groups, such as One UI 5 to 8; what
Android 16 QPR1 itself does, of which no image is published, but by the QPR2 image standing in for it.
