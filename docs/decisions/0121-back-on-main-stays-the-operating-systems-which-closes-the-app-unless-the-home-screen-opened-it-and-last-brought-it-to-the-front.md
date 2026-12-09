---
number: 0121
title: "Back on Main stays the operating system's, which closes the app unless the home screen opened it and last brought it to the front"
status: Accepted
component: app
area: ui
date: 2026-12-09
---

# 0121 — Back on Main stays the operating system's, which closes the app unless the home screen opened it and last brought it to the front

## Context

On an API 37 emulator on 2026-12-09, Back on Main finished `MainActivity` (`wm_finish_activity …
app-request` in the event log), its process living on, so the app's next opening built the screen
afresh. Android's page on Android 12's changes describes the opposite: "In Android 12, the system now
moves the activity and its task to the background instead of finishing the activity", for "launcher
activities that are the root of their tasks—that is, to activities that declare an Intent filter
with both `ACTION_MAIN` and `CATEGORY_LAUNCHER`"
(developer.android.com/about/versions/12/behavior-changes-all, read 2026-12-09). `MainActivity` is one,
the only activity of its task.

The app takes no Back on Main. `PageHost`'s handler is enabled only with a page under Main, and Main's
own only while recordings are selected (`docs/spec.md` 0.13 item 29), so the operating system decides,
and AndroidX's fallback, which would call the platform's `Activity.onBackPressed` in any case, is not
reached (`ComponentActivity` and `OnBackPressedDispatcher`, activity 1.13.0 sources, read 2026-12-09).

The page says nothing of how the activity was opened; the operating system's source does, which is why
it was read (AOSP frameworks/base, the branches named, read 2026-12-09):

- **Back on a task's root activity asks the system server, which moves the task to the back only if
  `ActivityClientController.shouldMoveTaskToBack` holds, and otherwise asks the app to finish the
  activity.** In android14-release to android17-release that needs the root activity's intent to be the
  launcher's, `ACTION_MAIN` with `CATEGORY_LAUNCHER` alone and no data or type
  (`ActivityRecord.isMainIntent`), and its launch source to be the home screen's process
  (`isLaunchSourceType(LAUNCH_SOURCE_TYPE_HOME)`). android12-release and android13-release also moved
  back any activity that is a launcher entry, however it was launched (`isLauncherActivity`). The
  narrowing came with Android 14; the change that made it was not found.
- **The launch source is the latest launch's, not the first.** An intent delivered to a task already
  open sets it ("update latest launch source to top activity before creating starting window",
  `ActivityStarter`), Recents bringing a task to the front sets it from its caller
  (`ActivityTaskSupervisor.startActivityFromRecents`), and a notification's pending intent is launched
  as from SystemUI ("Pending intent launched from systemui also depends on caller app",
  `ActivityStarter`), not from the home screen.
- **android17-release adds a device setting**, `config_alwaysMoveTaskToBackOnBackPressed`, false in
  AOSP, that moves root activities to the back "regardless of the startup source or whether the intent
  was ACTION_MAIN", meant for Wear OS (`core/res/res/values/config.xml`). A device maker can set it.

On API 37 and 36 emulators the app did as that source says (Evidence): opened from the launcher's
icon, Back moved it to the back; opened from the shell, even with the launcher's intent, or reached
from the shell since, Back finished it. How the app was opened for the first observation's launcher
case was not recorded; a test's launch or `am start` would have finished it.

## Decision

- **Back on Main stays the operating system's.** The app registers nothing for it, so the operating
  system decides, and its gesture first draws the app away to show the home screen (decision `0055`).
- On Android 14 and later that means: **opened from the home screen**, by its icon, **and last brought
  to the front from there**, by the icon or Recents, **the app goes to the back** and comes back as it
  was left. **Otherwise**, as when a notice opened it or was the last to bring it back, **Back closes
  the screen**, the process and any recording living on, and the next opening builds it afresh. That
  is the operating system's default for any app.

## Rejected

**Main taking Back itself and moving the task to the back** (`Activity.moveTaskToBack`), so that it
never closes. Any callback the app registers makes the gesture the app's: the operating system then
picks `TYPE_CALLBACK` and draws no home screen under the finger ("if (!callbackInfo.isSystemCallback())
{ backType = BackNavigationInfo.TYPE_CALLBACK; }", `BackNavigationController.startBackNavigation`,
android17-release). Main would lose the preview decision `0055` keeps, and the app would act unlike
other apps opened from a notification, to save building a screen in a running process. On the
API 37 emulator, which draws in software, reopening (`am start -W`, its TotalTime) took 0.25 to 0.35 s
in five of six tries after a move to the back, and 1.05 to 1.6 s in five of six after a finish; the
two others took 1.6 s and 3.2 s.

**Turning the operating system's finish into a move to the back**, by overriding `finish` or
`finishAfterTransition`, which the platform's request to finish posts (`Activity.RequestFinishCallback`,
SDK 37 sources). It would keep the preview, but rests on how the platform asks, which no document
describes, and would catch every other finish with it.

**Opening the app from the notices with the launcher's intent.** The launch would still be SystemUI's,
not the home screen's, so Back would still close it.

## Consequences

- Capture does not depend on the activity, so neither outcome touches a recording.
- Back after the notice's Resume closes the screen, the notice having been the last to bring it, and a
  tap not yet acted on goes with it (`docs/spec.md` 0.13 item 82). On a device that moves the app to the
  back instead, the screen goes on to act on the tap, as after Home.
- `docs/spec.md` 0.13 item 29 says when Back on Main closes the app.
- A test that opens the app with an intent of its own, as `ActivityScenario` does, sees Back finish the
  activity, where a user opening it from the launcher would not.

## Open

- Answered: the test phone's One UI does as AOSP does (Evidence); whether other device makers' builds
  set `config_alwaysMoveTaskToBackOnBackPressed` is not known.

## Evidence

On emulators on 2026-12-09, the AOSP images `sdk_phone64_x86_64`, API 37 (build CE2A.260420.051.A3)
and API 36 (build BE2A.250530.026.D1), with the debug build of the commit before this decision, Back
given as the Back key (`input keyevent KEYCODE_BACK`) unless said, and the outcome read from the event
log, logcat and `dumpsys activity activities`. The rows tried on both came out the same on both:

| Opened by | Root's record | Back |
| --- | --- | --- |
| The launcher's icon | `launchedFromPackage=com.android.launcher3`, the launcher's intent | Moved to the back: `ActivityTaskManager: moveTaskToBack`, `wm_stop_activity` |
| The same, by the back gesture (API 37) | as above | The home screen previewed (`backType=TYPE_RETURN_TO_HOME`), then moved to the back |
| `am start -n`, an intent with no action, as the notices' are | `com.android.shell` | Finished: `wm_finish_activity … app-request`, the process living on |
| The same, by the back gesture (API 37) | as above | The home screen previewed (`TYPE_RETURN_TO_HOME`), then finished |
| `am start` with the launcher's intent | `com.android.shell`, the launcher's intent | Finished |
| `am start -n`, then the launcher's icon, which brought the task back | `com.android.shell` | Finished |
| The launcher's icon, then an intent like the notices' delivered to the open activity | `com.android.launcher3`, the launcher's intent | Finished |
| `am start` with the launcher's intent, then the launcher's icon | `com.android.shell`, the launcher's intent | Moved to the back |
| `am start` with the launcher's intent, then Recents | as above | Moved to the back |

The record's `launchedFromPackage` is the first launch's; the launch source the server compares is the
latest one's, which `dumpsys` does not print. Not tried on the emulators with a real notification,
which the debug build cannot post without a recording.

On the test phone on 2026-12-09, a Samsung SM-S931B on One UI 9 (Android 17, build CP2A.260605.016),
with the debug build of commit `6741192` and a recording running, Back given as the Back key and the
outcome read from the event log:

| Opened by | Back |
| --- | --- |
| The app's icon in the launcher's app list | Moved to the back: `wm_focused_root_task … moveTaskToBackInner`, `wm_stop_activity`, no finish (19:47:08) |
| The same, for the app's Dual Messenger copy (user 95) | Moved to the back (19:46:00) |
| The recording's notification, tapped on its text | Finished: `wm_finish_activity … app-request`, then `wm_destroy_activity` (19:48:20) |

The recording ran on throughout. So One UI 9 does not set `config_alwaysMoveTaskToBackOnBackPressed`
on this phone, or does not act on it.
