---
number: 0123
title: "The app's notices pop up, on a new channel of high importance with a sound of the app's own"
status: Accepted
component: app
area: capture
date: 2026-12-09
---

# 0123 — The app's notices pop up, on a new channel of high importance with a sound of the app's own

Amends: `0044`
Amended by: `0131`

## Context

Since decision `0044`, every notice of the app but the running recording's own notification goes on
the channel `stopped`, named "Recording stopped", at `IMPORTANCE_DEFAULT` with the device's default
notification sound: that a recording stopped, could not be resumed or was resumed (`0044`, `0045`),
that it receives nothing (`0052`), that its sensor reports no skin contact (`0072`), and that some of
its streams send nothing (`0078`). Android describes that importance as "shows everywhere, makes
noise, but does not visually intrude", and `IMPORTANCE_HIGH` as "shows everywhere, makes noise and
peeks" (`NotificationManager`, SDK 37 source, read 2026-12-09). On the test phone the notices sounded
with Samsung's default notification sound and did not pop up (decision `0105`, Evidence).

Wanted: the notices pop up as heads-up notifications, with a sound of the app's own by default, so
that they are told apart from other apps'. The recording's own notification stays silent (`0105`).

Neither can be had on `stopped`. Of a channel that exists, `createNotificationChannel` changes only
the name, the description, the group, and the importance only to a lower one: "All other fields are
ignored for channels that already exist". `NotificationChannel.setImportance` and `setSound` are "Only
modifiable before the channel is submitted to" it (`NotificationManager.createNotificationChannel`,
`NotificationChannel`, SDK 37 source, read 2026-12-09). The user can change both in the system's
settings; the app cannot.

## Decision

Proposed until the chime has been picked and the notices heard and seen on the test phone.

- **A new channel, `notices`, at `IMPORTANCE_HIGH`, with the app's own sound**, for every notice that
  went on `stopped`. Its name stays "Recording stopped", and its vibration is left unset, as on
  `stopped`. The sound is `res/raw/notice.ogg`, a short chime synthesized for the app, so that no
  licence applies, set with a notification's audio attributes (`USAGE_NOTIFICATION`,
  `CONTENT_TYPE_SONIFICATION`). It is only the channel's default: the user can pick another sound, or
  lower the importance so that the notices no longer pop up, in the system's settings, as for any
  channel.
- **The sound is named by its resource's name**, `android.resource://com.benwrk.jabjotjai/raw/notice`,
  which `ContentResolver` resolves by name, not by its id: a channel keeps its sound across the app's
  updates and is restored from a backup, and "it is not recommended to use a SCHEME_ANDROID_RESOURCE
  uri, as resource ids can change on app upgrade" (`NotificationChannel.setSound`,
  `ContentResolver.openAssetFileDescriptor`, SDK 37 source, read 2026-12-09). Another chime is put in by
  replacing the file under the same name, which changes it on every install whose channel still has
  the app's sound.
- **The channel is created whenever a segment starts and before each notice**, so that the settings
  show it before the first notice comes.
- **`stopped` is deleted at the same times, once none of the app's notifications shows on it**, and
  its id is never used again. Deleting a channel cancels what shows on it
  (`NotificationManagerService.deleteNotificationChannel`, AOSP android13-release and
  android16-release, read 2026-12-09), which would take a notice that a recording stopped, and its
  Resume, with it.
- **Nothing gets past Do Not Disturb.** The channel does not ask to bypass it, which only an app with
  Do Not Disturb policy access may do (`NotificationChannel.setBypassDnd`, SDK 37 source), and the app
  has none.

## At night

- **Asleep, the phone locked and its screen off**: the notice sounds, at the notification volume and
  as the ringer mode allows, as it did, with the app's chime in place of the device's. It does not pop
  up and does not turn the screen on: SystemUI peeks only while the screen is on and not dreaming
  ("device not in use", `PeekDeviceNotInUseSuppressor`, android16-release and android17-release;
  `NotificationInterruptStateProviderImpl.shouldHeadsUpWhenAwake`, android13-release), and the notices
  have no full-screen intent. Woken, the phone shows it on the lock screen, as it did. Where the device
  lights its screen for new notifications (ambient display), that is unchanged: it needs only default
  importance (`PulseLowImportanceSuppressor`, android16-release; `shouldHeadsUpWhenDozing`,
  android13-release).
- **With Do Not Disturb on**: held back, as it was. The notices are neither calls, messages,
  conversations nor alarms, so AOSP's default policy intercepts them, with no sound and no vibration,
  and its default `visualEffects` 157 suppresses peeking and ambient display as well ("everything when
  screen off ...; fullscreen; lights; peek; ambient", `core/res/res/xml/default_zen_mode_config.xml`,
  android13-release, android15-release and android16-release, read 2026-12-09). They still show in the
  shade and the status bar. A user who wants them through Do Not Disturb adds the app to its
  exceptions; the app does not ask to be.
- **The phone in use, its screen on, locked or not**: the notice pops up at the top of the screen as
  well as sounding.

## Evidence

Seen on 2026-12-09 and 2026-12-10 on emulators started for it, fresh, never the test phone, run
without audio:
Google's "Google APIs" x86_64 images of API 33 (`TE1A.240213.009`), API 34 (`UE1A.230829.050`) and
API 35 (`AE3A.240806.043`), and AOSP's "default" x86_64 images of API 36 (`BE2A.250530.026.D1`,
Android 16's first release) and API 37 (`CE2A.260420.051.A3`). A probe, an instrumentation in the
app's own process with the fake sensor, ran a recording and posted the notice that nothing is
received with the device unlocked, the notice of no skin contact on the lock screen with the screen
on, and the notice that a recording may have stopped with the screen off; then, the recording
stopped, that notice alone with the device unlocked, and again with Do Not Disturb on (`cmd
notification set_dnd priority`, which sets the default policy's priority mode). The event log gave
`notification_alert`, and `sysui_heads_up_status`, which SystemUI logs as 1 when a heads-up
notification shows and 0 when it goes; the media server's log gave the nominal bit rate of each sound
it opened, 96 kb/s for the app's chime and 70 kb/s for the default notification sound of the API 33
to 35 images and of API 37's, which the build before this decision played there.

| | API 33 | API 34 | API 35 | API 36 | API 37 |
| --- | --- | --- | --- | --- | --- |
| Heard, unlocked and on the lock screen (beep 1) | yes | yes | yes | yes | yes, past the first minutes after boot |
| Heard with the screen off, beside another notice | yes | yes | yes | **no**: mute reason 2048 | yes |
| A 96 kb/s stream opened for each heard | yes | yes | yes | yes | yes |
| Popped up, unlocked | yes | yes | yes | yes | yes, past the first minutes after boot |
| Popped up on the lock screen, screen on | yes | yes | yes | yes | yes |
| Popped up with the screen off | no | no | no | no | no |
| With Do Not Disturb on | held back | held back | held back | held back | held back |
| The recording's notification alerted | never | never | never | never | never |

- **A notice popped up for about 6 s** unlocked (`sysui_heads_up_status` 1, then 0). On the lock
  screen it showed among the notifications, and SystemUI logged it shown until the screen went off on
  API 33 to 36, for about 6 s on API 37. With the screen off none showed: "PEEK suppressed: device not
  in use", as `PeekDeviceNotInUseSuppressor` reads. The build before this decision, on API 37, played
  the default sound for each notice and showed none of them as a pop-up.
- **With Do Not Disturb on**: no sound and no pop-up. Before Android 16 no `notification_alert` was
  logged at all; on API 36 and 37 it logged beep 0 with mute reason 512, `MUTE_REASON_DND`
  (`NotificationAttentionHelper`, android16-release, read 2026-12-09), and SystemUI "PEEK suppressed:
  suppressed by DND". `dumpsys notification` showed the notice intercepted, with suppressed visual
  effects 157, the default policy's (156 on API 37, without the deprecated screen-off bit).
- **Just after the emulator started, API 37 held a notice back**: the first notice, about 2 minutes
  after boot, logged beep 0 with mute reason 32768, `MUTE_REASON_COOLDOWN`, and SystemUI "PEEK
  suppressed: avalanche". For a while after the device starts, airplane mode changes, the user switches
  or a work profile becomes available, Android 17 mutes every notification it does not exempt, and
  SystemUI holds back their pop-ups; the exemptions go by kind (call-style, the categories reminder
  and event, conversations, a full-screen intent, colorized, and what the system exempts), not by
  importance
  (`NotificationAttentionHelper.StrategyAvalanche`, `isAvalancheExempted`, android17-release;
  `AvalancheProvider`, android16-release; read 2026-12-09 and 2026-12-10). Run again 6 minutes later,
  every notice was heard and popped up. This bears on the
  notice that a recording resumed after the device restarted, which comes just after boot; it would be
  held back on the channel `stopped` too.
- **On API 36, the notice posted with the screen off was not heard**: it came while the notice of no
  skin contact still showed, the system grouped the two and marked the later `SILENT` (mute reason
  2048), as on the channel `stopped` (`docs/backlog.md`, "Keep a notice heard on Android 16 while
  another of the app's notices shows"). The recording's notification, colorized there, was not grouped
  with them.
- **The channels**: `notices` at importance 4 with the sound
  `android.resource://com.benwrk.jabjotjai/raw/notice`, and `stopped` marked deleted, on every image.
- **Tests**: `NoticeChannelTest`, which reads the channel's importance, sound and audio attributes,
  reads the sound back through `ContentResolver` as the app's file, and checks that `stopped` stays
  while a notice shows on it and goes after, passed on all five images, with `ResumedNoticeTest` and the
  three tests of `RecordingWithFakeSensorTest` that read the notices' channel. Run on API 33 against the
  channel `stopped` as it was, both failed: "importance expected:<4> but was:<3>", and the retired
  channel still there once nothing showed on it.
- **Cooldown**: in the tests on API 36, which post notices seconds apart, a notice a few seconds after
  another logged beep 0 with mute reason 32768, `MUTE_REASON_COOLDOWN` (same source). The probe's
  notices, 20 s and more apart, were heard, the second softened (politeness 1).

## Rejected

**Raising `stopped` or changing its sound.** Android ignores both for a channel that exists (above).

**A sound on each notification** (`Notification.Builder.setSound`): deprecated, "use
NotificationChannel#setSound(Uri, AudioAttributes) instead" (SDK 37 source); a channel's sound is what
plays.

**The sound by its resource id** (`android.resource://com.benwrk.jabjotjai/<id>`): the id can change
between builds, while the channel keeps the URI it was created with.

**A sound from a library or a sound kit.** A licence to check and credit, for a second of audio.

**Getting past Do Not Disturb, or a full-screen intent.** Both are for what must wake someone. A
full-screen intent is "Only for use with extremely high-priority notifications demanding the user's
immediate attention, such as an incoming phone call or alarm clock", needs the permission
`USE_FULL_SCREEN_INTENT` (`Notification.Builder.setFullScreenIntent`, SDK 37 source), and would
light the screen at night. A notice that a strap slipped is not an alarm, and Do Not Disturb is the
user's to set.

**Leaving `stopped` in place beside `notices`.** Two channels of the same name in the settings, one of
them never used again.

## Consequences

- **Whatever the user set on `stopped` is lost**: having turned it off, a sound, an importance, an
  exception in Do Not Disturb. The new channel starts on, at high importance with the app's sound. Main's
  warning that notices are off reads the new channel (decision `0046`), so a user who had turned
  `stopped` off is no longer warned, and is notified again.
- What a user sets on `notices` stays: the app cannot raise its importance or change its sound once it
  exists, so a later change to either needs a new channel again.
- On Android 16's first release a notice posted while another of the app's notices shows is still
  grouped with it and made silent (`docs/backlog.md`, "Keep a notice heard on Android 16 while another
  of the app's notices shows"); a channel of high importance is in the same section.
- `scripts/interruptions.sh`, which CI's emulator job runs, looks for the notice on `notices`.

## Open

- **Which chime.** Three were made and the first put in; one is to be picked by ear.
- **On the test phone**: how One UI 9 shows the pop-up and plays the app's sound, and whether the
  pop-up comes while One UI groups the notice with the recording's notification. Not yet seen.
- **The notice just after a restart.** On Android 17 the notice that a recording resumed after the
  device restarted comes inside the hold after boot (Evidence), on either channel. Whether it matters,
  and whether anything should be done, was not looked into.
- **The channel's name**, "Recording stopped", says less than the channel holds since `0052`. Kept here;
  renaming it is a choice of its own.

## To undo it

Post the notices on a channel under a new id, never `stopped` or `notices` again, at the importance
and sound wanted, and delete `notices` as `stopped` is deleted now. `StoppedNotification.CHANNEL_ID` is
what Main's warning and `scripts/interruptions.sh` read.
