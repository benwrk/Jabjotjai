# The beat beep in the background on Android 17

What two of Google's Android 17 emulator images did with the beat beep played in the background on
2026-12-09, after a start from the app, an update, a restart and a swipe from Recents, and what
Android's documentation and source say of the rule, read the same day. The reference for the
backlog's "Keep the beat beep heard in the background as Android tightens it".

In short: the API 37.0 image silences the beep of a recording resumed in the background, as the
documentation says, and after a restart it stays silenced even once the app has been opened. The
API 37.2 image, like Android's released source, exempts an app holding `BLUETOOTH_CONNECT`, which
this app always does while recording, and never silenced it; that is what the test phone's log lines
of 2026-12-08 look like too.

## How it was looked at

- **The images.** API 37.0, the "Default Android System Image"
  (`system-images;android-37.0;default;x86_64`, revision 6), build `CE2A.260420.051.A3`
  (`sdk_phone64_x86_64-userdebug 17 CE2A.260420.051.A3 16571990 test-keys`); the API 37.0 Google APIs
  image, revision 8, carries the same build (its `build.prop`, read from Google's repository). And API
  37.2, "16 KB Page Size Google APIs" (`system-images;android-37.2;google_apis_ps16k;x86_64`, revision
  7), build `CP41.260831.015` (`sdk_gphone16k_x86_64-userdebug 17 CP41.260831.015 16516427
  dev-keys`). Each on an emulator of its own, cold-booted.
- **The app.** The debug build of commit `1bf900f`, which targets API 37 (for the last two tries on API
  37.0, with the change of decision `0110` as first written and as reworked, on `6c7feaf`), with
  `BLUETOOTH_SCAN`,
  `BLUETOOTH_CONNECT` and `POST_NOTIFICATIONS` granted by `pm grant`, the beep on and set to go on in
  the background. A recording was seeded: the reference file
  `raw-reference/2.1/20261130T160236Z-f075.jsonl` without its `end` line, and the app's remembered
  recording pointing at it, which Main offered to resume. With no sensor there, each resumed
  recording waited for it, its capture service in the foreground, and the beep's track played the
  silence between beeps (`BeatBeeper`). Android decides for a track as it is created and started, not
  by what it plays (`AfPlaybackCommon` in `frameworks/av/services/audioflinger/Tracks.cpp`,
  android17-release, read 2026-12-09, with a note to tie it to "sonifying playback" later), so the
  track's muted state answers the question; nothing was heard.
- **Not the instrumented tests' fake sensor.** A service started in a process under instrumentation
  is given the while-in-use capabilities "if the caller of the instrumentation has
  START_ACTIVITIES_FROM_BACKGROUND permission" (`ActiveServices.shouldAllowFgsWhileInUsePermissionLocked`),
  and the shell that starts the tests holds it (`packages/Shell/AndroidManifest.xml`), both
  android17-release, read 2026-12-09. A start from the background cannot be made there. Not tried on a
  device: this is the source's answer.
- **Read with** `dumpsys audio` (each player's `mutedState`, and its "Hardening enforcement" log),
  `dumpsys activity services` (why the service has the while-in-use capabilities,
  `getFgsAllowWiu_forCapabilities`) and `dumpsys activity processes` (`curCapability`, where `A` is
  audio control: `ActivityManager.printCapabilitiesSummary`, android17-release), and logcat: the audio
  server's decision for each track as it is made (`AF::AfPlaybackCommon`), the audio service's
  `AudioHardening` lines, and the app's own.

## API 37.0, CE2A.260420.051.A3: silenced after a start in the background

Every beep track the app opened was given the full level:
`AF::AfPlaybackCommon: AfPlaybackCommon: creating track with enforcement level 2 reason NONE
shouldHarden 1` (level 2 is `FULL`, `AfPlaybackCommon::EnforcementLevel`).

| How the recording's service started | Before the app was opened | App opened | App left again |
| --- | --- | --- | --- |
| From the app, Main's Resume | | `mutedState:none` | `none`, after Home and with the screen off |
| An update, the first after the app had played on screen | `opControlAudio` | `none` | `none` |
| A restart (`adb reboot`, twice; and the emulator shut down and cold-booted) | `opControlAudio` | `opControlAudio` | `opControlAudio` |
| An update after a restart, nothing played on screen since | `opControlAudio` | `opControlAudio` | |
| An update after a track had played on screen since the restart | `opControlAudio` | `none` | |

- **From the app**, 08:09: the service's while-in-use reason `PROC_STATE_TOP`, the process
  `curCapability=---NFUATI` after Home, `mutedState:none` on screen, 15 s after Home and 20 s after the
  screen went off.
- **An update**, `adb install -r` at 08:10:51 with the launcher in front:
  `ActivityManager: Background started FGS: Allowed [callingPackage: com.benwrk.jabjotjai; callingUid:
  10156; uidState: RCVR; …]`, then `getFgsAllowWiu_forCapabilities=DENIED`,
  `curCapability=---NFU-TI`, `mutedState:opControlAudio`, and
  `AS.AudioService: AudioHardening background playback muted for com.benwrk.jabjotjai (10156), level:
  full, reason: 0, usage: USAGE_MEDIA`. Still so a minute later. Opened at 08:12:25:
  `AF::AfPlaybackCommon: processMuteEvent(58): processed mute state for port ID 18 from 0x80 to 0` a
  second later, and `mutedState:none` on screen and 20 s after Home, the service's reason now
  `PROC_STATE_TOP`, as decision `0056` saw on 2026-12-05.
- **A restart**, `adb reboot` at 08:13:11: `CaptureBoot: resuming 20261209T011056Z-e077, stopped by a
  restart` at 08:14:17, the same
  `muted … level: full, reason: 0` line, `mutedState:opControlAudio`. Opened at 08:14:34: the service's
  reason `PROC_STATE_TOP` and `curCapability=LCMNFUATI`, yet `mutedState:opControlAudio` on screen, 20
  s after Home, and on opening the app a second time, with no `processMuteEvent` line. The same after
  a second restart at 08:17:53 and after the emulator was shut down and started again at 08:21.
- **Opening the track again** brought it back: Mute beep and then Unmute beep in the recording's
  notification, with the app on screen at 08:17:06, closed the track and opened a new one,
  `mutedState:none`, and still so 20 s after Home.
- **An update after a restart**, 08:20, nothing played on screen since: silenced, and still silenced
  with the app opened. Once a track had played on screen (Mute and Unmute again, 08:23), the next
  update's silenced track was unmuted on opening the app (`processMuteEvent … from 0x80 to 0` at
  08:24:27.716).
- **Swiped away from Recents**, 08:26:27, the recording started from the app: the task left
  `dumpsys activity recents`, the process (pid 2532) and the foreground service went on with reason
  `PROC_STATE_TOP`, and `mutedState:none` 20 s later.

What made opening the app work after an update and not after a restart is explained by the source,
read 2026-12-09 (android17-release), though not confirmed step by step on the device:

- The audio server checks the app op as it creates a track and starts the op only if it is allowed
  then; otherwise it waits to be told the op changed (`AppOpsSession`, constructor and
  `beginDeliveryRequest`, `frameworks/av/media/libaudiopermission/include/media/AppOpsSession.h`;
  `addChangeCallback` watches with `WATCH_FOREGROUND_CHANGES`, `AppOpsSession.cpp`).
- When the app's state changes, `AppOpsService.onUidStateChanged` tells such a watcher of an op left at
  its default mode only for a package holding a record of that op (`if (op == null) { continue; }`),
  and a record is made by starting the op (`startOperationUnchecked`, `edit` true), not by checking it
  (`checkOperationUnchecked`, `edit` false).
- So a track created while the op is denied, by an app that has not started the op since the device
  started, is never told when it becomes allowed. `dumpsys appops` after the restart listed
  `CONTROL_AUDIO_PARTIAL` with its accesses and nothing for `CONTROL_AUDIO`.

With the change decision `0110` first proposed, the track closed and another opened when the app comes
on screen if it was opened off screen, on the same image: a recording resumed from Main, then `adb
reboot` at 09:02:00. Before the app was opened, `opControlAudio` and the same `muted … level: full,
reason: 0` line. Opened at 09:03:25: `BeatBeep: opening the beep's track again, now that the app is on
screen` at 09:03:25.676, a new track at 09:03:25.738, and `mutedState:none` on screen, 20 s after Home
and 15 s after the screen went off. Opening the app again did not open it again. The recording resumed
from Main beforehand did not either.

With `0110` as reworked, the beep moved onto a new track already playing, at a moment between beeps,
the same image cold-booted, a recording resumed from Main and `adb reboot` at 14:22:16. Before the app
was opened, piid 63 `mutedState:opControlAudio`. Opened at 14:23:06:

- `BeatBeeper: opening the beep's track again` at 14:23:06.795, the new track made at .800 on its own
  thread, `dumpsys audio` giving `new player piid:71` at .807 and `player piid:71 event:started` at .824,
  then `player piid:63 event:stopped` at .829, and `BeatBeeper: the beep moved onto its track opened
  again` at .850;
- `dumpsys media.audio_flinger`: `AT::remove` of the old track at 14:23:07.005 with `FrmRdy` 0 and 0
  underruns, and the new one active with `FrmRdy 2880`, as the old one held, and 0 underruns, still 0 at
  14:24:15;
- piid 71 `mutedState:none` on screen, 20 s after Home and 15 s after the screen went off; opening the
  app again did not move it again, and the resume from Main had not.

No beep was heard or timed there, with no sensor; `BeepWriterTest` checks the timing on the JVM.

## API 37.2, CP41.260831.015: never silenced

Every beep track was given the partial level, as an app holding Bluetooth:
`AF::AfPlaybackCommon: AfPlaybackCommon: creating track with enforcement level 1 reason
PRIVILEGED_APP shouldHarden 1`.

- **From the app**, 08:45: `mutedState:none`, on screen and after Home with the screen off.
- **A restart**, 08:46:43; the boot broadcast reached the app at 08:48:02: `CaptureBoot: resuming
  20261209T014548Z-0533, stopped by a restart`, `getFgsAllowWiu_forCapabilities=DENIED`,
  `curCapability=---NFU-TI`, and still `mutedState:none`, the audio service logging
  `AudioSvc: AudioHardening background playback would be muted for com.benwrk.jabjotjai (10230), level:
  full, reason: 2, usage: USAGE_MEDIA`.
- **An update**, 08:48:40: `AudioHardening background playback muted for com.benwrk.jabjotjai (10230),
  level: partial, reason: 2, usage: USAGE_MEDIA` at 08:48:42.159, 0.3 s before the updated app's
  process started (08:48:42.468), so most likely the old process's track as that process was ended;
  then `would be muted
  … level: full, reason: 2` at 08:48:45.688 for the new one, `mutedState:none` before and after the
  app was opened.

The test phone's lines on 2026-12-08 were these: "muted … level: partial" at the update and "would be
muted … level: full" after it and after the restart, with the beep heard
(`the-0.13-build-on-the-test-phone.md`). Their reason was not noted; 2 would say it is this
exemption.

## What the documentation says

developer.android.com/about/versions/17/changes/bg-audio, read 2026-12-09, "Last updated 2026-12-04
UTC":

- "All apps running on Android 17 that have these background audio interactions must have a visible
  activity or must be running a foreground service that is not of type SHORT_SERVICE. This applies
  whether or not the app targets API level 37."
- "If an app targets Android 17 (API level 37), there is an additional restriction. If the app is
  running in the background, the app must be running a foreground service that has while-in-use (WIU)
  capabilities."
- "If the message contains level: full, your app is running a foreground service, but the service
  does not have while-in-use capability. If the message contains level: partial, your app is not
  running a foreground service at all."
- "if your app starts a foreground service in response to BOOT_COMPLETE and attempts to interact with
  audio, it will be suppressed."

It names no foreground service type but `SHORT_SERVICE`, and says nothing of Bluetooth.

## What the source says

AOSP, read 2026-12-09, at `android-17.0.0_r1` (branch android17-release, build `CP2A.260605.016`) and
`android-17.0.0_r2` (android17-qpr2-release, `CP4A.261205.010`):

- **An app holding `BLUETOOTH_CONNECT` is held to the partial level only.** `getHardeningDecision`
  (`frameworks/av/services/audioflinger/Tracks.cpp`) returns `{EnforcementLevel::PARTIAL,
  PRIVILEGED_APP}` when `pp.checkPermission(PermissionEnum::BLUETOOTH_CONNECT, uid)`, ahead of the
  full level any other app targeting 37 gets. In r1 this is under the flag `hardening_strict`, enabled
  in the `cp2a` release configuration (`build/release/aconfig/cp2a/com.android.media.audio/`); in r2
  there is no flag. The decision is made once, as the track is created.
- **"would be muted" is a silencing bypassed**: `bypassed` is true when the app's level does not
  enforce what it misses (`AfPlaybackCommon::maybeLogPlaybackHardening`), and the line names the reason
  (`AudioService` `playbackHardeningEvent`), numbered `NONE` 0, `SYSTEM_USAGE` 1, `PRIVILEGED_APP` 2
  (`IAudioManagerNative.aidl`).
- **The full level follows a capability that any type of foreground service gives**, with while-in-use
  capabilities: "Any FGS grants audio control if the flag is enabled"
  (`CapabilityController.getForegroundServiceCapability`, r2), and in both r1 and r2, beside it,
  "TODO(b/335373208) - revisit restriction of FOREGROUND_AUDIO_CONTROL when it can be limited to
  specific FGS types" (`OomAdjusterImpl`). The partial level follows the app's process state alone:
  `CONTROL_AUDIO_PARTIAL` is allowed at the state of a foreground service or better
  (`AppOpsUidStateTrackerImpl.evalModeInternal`, `UID_STATE_MAX_LAST_NON_RESTRICTED`), with no type
  named there; the documentation excepts `SHORT_SERVICE`. The capture service's type,
  `connectedDevice`, is enough for both today.

## Not done

- **Swiping away on the API 37.2 image**: the launcher logged `TaskViewDismissTouchController:
  onDragEnd: committing task drag end for dismissal`, but the task stayed in `dumpsys activity
  recents`, twice. The same for the old task left after an update on the API 37.0 image. Mechanism
  unconfirmed; the emulators drew with SwiftShader and were slow.
- **Hearing it**: the beep's track played silence throughout, with no sensor.
- **The test phone's reason number**, which needs the phone, recording the night.
