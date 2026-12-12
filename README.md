# Jabjotjai

<p align="center">
  <img src="docs/screenshots/monitor-landscape.gif" alt="The live monitor in landscape: an ECG trace folded across two rows, 15-minute heart-rate and RR traces broken where the night's recording resumed, and the accelerometer's Z axis, with the sensor's status in the bar above and the device's battery beside Stop" width="900">
</p>

**A Holter-style recorder for a chest-strap ECG sensor.**

Works with a Polar H10 · Android 13+ · No account · No internet access · Early prerelease

It records everything the sensor sends, ECG, beat-to-beat (RR) intervals, heart rate and motion,
continuously, through exercise, sleep and everything in between, and keeps it, as received, on your
device. It works with the Polar H10 heart rate sensor, and has only been tested on a Samsung
Galaxy S25 with Android 17. Jabjotjai is not affiliated with Polar.

## Get the app

You need a Polar H10 sensor on its chest strap. Download `jabjotjai-<version>.apk` from the
[latest release](https://github.com/benwrk/Jabjotjai/releases/latest), the newest on the list
while every release is still a prerelease, and open it on a phone running Android 13 or later. A
newer version installs over an older one and keeps your recordings; never uninstall to update,
because uninstalling deletes them unless you tick Keep app data, which Android 15 and later offer.

<table align="center">
  <tr>
    <td><img src="docs/screenshots/rewinding.gif" alt="Pausing, which brings up the REPLAY banner and mutes the traces, then dragging the timeline back to before a recording resumed while the monitor follows, and playing on from there" width="400"></td>
    <td><img src="docs/screenshots/ecg-two-ways.png" alt="One ECG drawn two ways, each trace at its own speed and gain: at 25 mm/s and ×0.5 above, and at 12.5 mm/s and ×0.25 folded across two rows below" width="400"></td>
    <td rowspan="3"><img src="docs/screenshots/monitor-portrait.png" alt="The monitor in portrait: ECG folded across two rows above an hour of the night's heart rate and RR, broken where the recording resumed, and the playback bar in two rows" width="170"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/chart-readout.png" alt="A finger held on the chart reads every row under it: the ECG in µV and motion in mG to the millisecond, heart rate and RR to the second" width="400"></td>
    <td><img src="docs/screenshots/viewing.png" alt="Viewing a treadmill run, paused an hour in: its ECG, the accelerometer's strides, and its heart rate and RR, the clock at the moment shown, and the beep's speaker and volume on the playback bar" width="400"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/monitor-lock.png" alt="The locked monitor after a touch: dimmed, with a track down from the lock to a ring and the hint to slide it there" width="400"></td>
    <td><img src="docs/screenshots/cascaded-ecg.png" alt="One ECG trace folded across five rows into one long sweep" width="400"></td>
  </tr>
</table>

<table align="center">
  <tr>
    <td><img src="docs/screenshots/main.png" alt="Main titled Jabjotjai with its version: the running recording's card, its start, length, sensor and size over its interruption in amber, then a strip of its ECG, then the sensor's readings and its heart rate; then Past recordings, each on a row with when it started and ended, a raised +1 for one that ran past midnight, how long it ran, to the second, and a menu, a line under it for its sensor and size, and one in amber for what it lost, its interruptions and dropouts" width="260"></td>
    <td><img src="docs/screenshots/fast-scroller.gif" alt="Dragging the thumb at the edge of Main's list, its bubble naming each day it reaches" width="260"></td>
    <td><img src="docs/screenshots/recording-page.png" alt="The treadmill run's page: when it started and ended, how long it ran, to the second, its sensor, its interruptions and dropouts, how it ended and its size, with Open in the monitor and Move to bin as icons on its top bar" width="260"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/traces.png" alt="The cog menu's list of traces, the first opened to its own signal, rows, height, sweep or scroll, speed, gain and baseline" width="260"></td>
    <td><img src="docs/screenshots/resume-offer.png" alt="The offer to resume a recording the app did not end, saying on which day and at what time it stopped and why, above New recording, greyed until the offer is answered, and the stopped recording's row, Stopped unexpectedly (cause unknown) in amber" width="260"></td>
    <td><img src="docs/screenshots/restricted-warning.png" alt="Main's warning, in amber, that recordings stop when you leave the app, since the battery settings restrict it in the background, with Let it run unrestricted, above the running recording's card" width="260"></td>
  </tr>
</table>

## About this app

**Watch it live, like a bedside monitor**

- **ECG, motion and heart rate on one screen**: the ECG sweep, the accelerometer's X, Y and Z
  traces, the heart rate beside a heart that flashes at every beat the sensor reports, and the last
  RR interval.
- **Read it the way a monitor is read**: sweep speed from 6.25 to 50 mm/s and ECG gain from ×0.25
  to ×4 of 10 mm/mV in steps of about √2, or automatic scaling, with a 1 mV calibration pulse that
  follows both. Each trace has its own gain, given on its label, so the same ECG can be drawn large
  and small at once. A fixed gain follows the trace as it drifts, or holds its baseline at zero.
- **Lay out the chart as you need it**: a list of traces, each showing ECG, the accelerometer, a
  single axis, heart rate or RR intervals, with its own speed, gain and height, sweeping with a
  moving cursor or scrolling with the newest moment at the edge. A signal can be shown more than
  once, such as ECG fast and slow, and a trace can fold across up to five rows as one long sweep,
  the way a bedside monitor folds a long ECG strip across its screen. Up to ten rows in all.
- **Heart-rate and RR trends**: traces that plot the values the sensor reported across 1 minute
  to an hour. They reach back through a recording that resumed, with the time in between shown as
  a break.
- **Trend scales that hold steady**: an automatic scale widens at once for a value beyond it, and
  narrows only once the values have settled, so a value wavering at its edge does not move the
  whole scale. Heart rate fits every value sent with skin contact, so a real rise is never drawn
  flat at the edge. RR fits the middle 98% of its intervals, so one stray interval does not
  flatten the rest, and keeps intervals beyond a limit you choose off the scale. Values sent
  without skin contact are left out or dimmed. A value off the scale is marked at its edge, and
  the recording keeps every value. A trend can also be drawn across a fixed range you set.
- **Read every row under your finger**: hold a finger on the chart to see, in each row, the value
  there and its time: the ECG in µV, motion in mG, heart rate and RR intervals.
- **The screen stays on** while the monitor shows, live or viewing a recording, past the device's
  screen timeout, unless you choose to let it time out.
- **Lock it against stray touches**, for exercise: locked, the monitor takes no touch until the
  lock is slid down, keeps the screen upright or sideways as it was, and can dim it.
- **An optional beep at each beat**, with its own volume, in the foreground or in the background
  too, every beep alike on Bluetooth headphones as well. A recording played back beeps at the beats
  it plays, up to 2×, and the notification's Mute beep or Unmute beep sets it without opening the
  app.
- **Nothing is hidden by the display**: a peak that runs off the edge of its row is drawn on the
  edge and marked as clipped.
- **Landscape or portrait**, filling the screen either way, and under the camera too if you
  choose, with the labels kept clear of it.
- **At any text size, and with a screen reader**: nothing on the monitor is cut off, every control
  takes at least 48 by 48 dp, the playback bar takes two rows where it needs them, and a screen
  reader can reach and name every part.
- **Back to the defaults in one tap**: every display setting can be restored, after asking.

**Rewind the recording while it is still running**

- **A timeline like a video player's**: pause, drag to any moment, jump 15 seconds back or
  forward, replay at 0.5× to 8×, and return to live with one tap. It spans the whole recording,
  including the time before it resumed, with every dropout and interruption drawn on it as a thin
  grey stretch. Sliding the finger up while dragging makes it finer.
- **The past is shown exactly as it was received**, read back from the recording itself, and is
  marked as the past: REPLAY across the top of the chart, the traces muted, and the clock and the
  connection as they were at the moment shown.

**Your recordings, kept and listed**

- **The running recording, live on Main**: its card gives when it started, how long it has run, its
  sensor and its size as it grows, and in amber what it has lost; then a strip of its ECG from edge
  to edge; then the sensor's connection, the recording's dropouts, the sensor's battery and skin
  contact, and its heart rate beside the monitor's heart, lit at each beat. A tap opens the monitor.
- **Every recording in one list**, newest first: one row from start to stop however often it was
  interrupted, with when it started and ended and how long it ran, then a line each for its sensor
  and size, how it ended when that was not by Stop, and what it lost, those two in amber: how often
  it was interrupted or dropped out, and the time not recorded. A thumb at the list's edge scrolls
  it fast, naming the day it reaches.
- **One button to start**: New recording names the sensor it connects to, the one you used last or
  chose, without a scan. Beside it, the sensor's mark with a cog chooses another from those in
  range.
- **A tap plays a recording** in the monitor from its start, with your traces, the same playback
  controls and the beep, even while another is recording. Its ⋮ menu holds its details and
  Move to bin.
- **Move to the bin**, which keeps a recording for 30 days, with Undo and Restore. Hold a row to
  select several, on Main or in the bin; only deleting permanently and emptying the bin ask first.
  A recording in which nothing was recorded goes to the bin by itself.

**Keeps recording when you are not looking**

- **Runs in the background** until you stop it, with a notification showing heart rate, RR
  interval, connection, how long the recording has run, its dropouts, the sensor's battery and skin
  contact, with Stop and Mute beep or Unmute beep. It never sounds, keeps its heart in the status
  bar and is shown on the lock screen, and the app asks for it to be shown as a Live Update where
  the device supports one.
- **Holds on to the sensor**: a recording keeps trying to connect for as long as it runs, and when
  ECG, motion or heart rate goes missing while the sensor is connected, it connects the sensor again
  to get the stream back, waiting at most a minute between tries.
- **Says when something is not being recorded**: while a recording waits for the sensor or for
  Bluetooth to be turned on, while the sensor reports no skin contact, and while ECG, motion or
  heart rate is missing, the monitor, Main's card and the notification show it, and after a minute a
  notice pops up to say it. Without skin contact no heart rate is shown, since what the sensor
  reports then is not the heart's.
- **Swiping the app away does not stop a recording.** After an app update the recording usually
  resumes by itself, at the latest when the app is next opened, and after a restart of the device
  once it is unlocked. If the app is stopped any other way, it offers to resume the recording the
  next time it is opened, saying why it stopped, and the time in between is kept as a gap.
- **Tells you when a recording stops** other than by Stop or a force-stop, even with nothing of the
  app running: a notice pops up, with a chime of the app's own, saying why and when, with Resume. It
  comes within minutes where the app runs unrestricted, and otherwise usually within ten, but later
  while the device lies idle, as overnight. Do Not Disturb silences it, and an app the device has
  put in deep sleep says it only once opened. Where the app runs unrestricted, it resumes a
  recording the operating system or an update stopped instead, and says so.
- **Warns before a recording is lost**: Main says while the battery settings would stop a recording
  soon after you leave the app, while notifications are off, and when the device has under 2 GB
  left, with how many hours of recording that holds. During a recording, under 1 GB left is said on
  its card and in its notification.
- **Suggests letting it run unrestricted** while battery optimisation is on, which can end an
  overnight recording: once, when the app is first opened, and again after the operating system
  stops it during a recording. Running unrestricted also lets the app resume, by itself, more of the
  recordings that stop unexpectedly. Not now puts the suggestion away.

**Honest data**

- **Nothing is filtered, cleaned or downsampled.** Every sample is written to the device as
  it arrives, so a crash costs seconds, not the night.
- **Every dropout is found from the file, never stitched over**, so it cannot pass for a real event.
  The file keeps what happened, a lost connection or a stream that failed, and every frame as it
  came, and the app finds each dropout from them, frames the sensor lost while it stayed connected
  included.
- **Timestamps are kept as the sensor delivered them**, alongside the device's own clocks, and each
  file names the device's time zone and the build of the app that wrote it.
- **Plain, documented files**: one JSON object per line, described in
  [`docs/raw-format.md`](docs/raw-format.md).

> **Not a medical device.** Jabjotjai is not intended to diagnose, treat or monitor any medical
> condition, and must not be relied on for any medical decision. It is provided as is, without
> warranty or guarantee of any kind. See [`LICENSE`](LICENSE).

## What's new

- **A recording says what it is missing**: while it waits for the sensor, or for Bluetooth, which
  New recording and Resume now ask to turn on; while the sensor reports no skin contact; and while
  ECG, motion or heart rate is missing, the monitor, Main's card and the notification show it, and
  after a minute a notice pops up to say it. Without skin contact no heart rate or beat is shown,
  since what the sensor reports then is not the heart's.
- **Every dropout is counted**: the monitor, the notification and Main's card give the recording's
  dropouts, and its row and page say what they lost, as "dropped out 2 times, 4h00m not recorded".
  Frames the sensor lost while it stayed connected count too, in the recordings already made as
  well. The timeline draws each dropout and interruption as a thin grey stretch of its line.
- **The app's notices pop up**, with a chime of the app's own, while the recording's notification
  stays silent and keeps its heart in the status bar. The notification now says how long the
  recording has run, and has Mute beep or Unmute beep beside Stop.
- **A recording holds on to the sensor**: it keeps trying to connect for as long as it runs, and
  connects the sensor again to get back a stream that goes missing, where it went on without it.
- **The past says it is the past**: while the running recording's monitor shows it, a REPLAY
  banner crosses the top of the chart and the traces are muted, the clock gives the moment shown,
  and the connection says Interrupted over an interruption. Scrubbing gets finer as the finger
  slides up from the timeline.
- **A finished recording played back beeps**, at the beats it plays, up to 2×, with the beep's
  speaker and volume on its playback bar.
- **The monitor works at any text size and with a screen reader**: every control takes at least 48
  by 48 dp, the playback bar takes two rows on a phone held upright, nothing is cut off, and every
  part is named. The device's battery now stands beside Stop.
- **More recordings resume**: one stopped by a restart of only Android's system process resumes as
  after a restart of the device, and one an error ended, or whose service the operating system
  stopped, is offered.
- **Finer gain**: a waveform's gain goes up in steps of about √2, a fixed gain follows the trace
  unless its baseline is set at zero, and on landing on a moment every automatic scale fits what the
  screen shows.
- **And**: lengths in three units, as 2h15m08s; animated moves between screens, with a back gesture
  that shows the screen it goes back to; uninstalling that offers to keep the recordings, from
  Android 15; the licences in the app; and a new launcher icon, one ECG beat being written.

Each release's notes, generated from its changes, are on the
[Releases](https://github.com/benwrk/Jabjotjai/releases) page.

## Data safety

- **No data collected, no data shared.** The app does not request internet access, and there is
  no account.
- **Recordings stay on your device**, in the app's private storage, and are excluded from
  Android's cloud backup. Your display settings are included in it, so they follow you to a new
  phone.
- **Uninstalling deletes every recording, unless you keep the app's data.** From Android 15,
  uninstalling offers Keep app data, unticked; ticked, the recordings are there again once the app
  is installed again. Android 13 and 14 do not offer it. There is no export yet (see below), so keep
  the app installed and update it in place.

## App info

- **Version**: an early prerelease; see the
  [latest release](https://github.com/benwrk/Jabjotjai/releases/latest).
- **Requires**: Android 13 or later, and a Polar H10 heart rate sensor.
- **Tested on**: Samsung Galaxy S25, Android 17, One UI 9.0.
- **Install**: the APK from [Releases](https://github.com/benwrk/Jabjotjai/releases).
  `jabjotjai-<version>.apk` is the release build, `jabjotjai-<version>-debug.apk` the debug build
  of the same commit, which every release keeps. The debug build lets recordings be copied off the
  phone over USB with `adb shell run-as`, the only way to copy them to a computer until the app can
  export. Anyone with the phone unlocked and USB debugging on can do the same, even over the release
  build, since the debug build installs over it.

Every build is signed with the same key, so a newer version installs over an older one and keeps
your recordings.

**Permissions**

| Permission                                    | Why                                                                           |
|-----------------------------------------------|-------------------------------------------------------------------------------|
| Nearby devices (Bluetooth)                    | Finding and connecting to the sensor. Never used for location.                |
| Notifications                                 | The recording's notification while it runs, and saying when one stops.        |
| Foreground service, wake lock                 | Keeping the recording running with the screen off.                            |
| Run at startup                                | Resuming a recording the device's restart stopped, once it is unlocked.       |
| Ignore battery optimisations                  | Asking, when you choose it on Main, to let recordings run unrestricted.       |
| Companion device presence, background running | Declared by a library the app includes; the app's own code does not use them. |

**Not there yet**

- **No export or sharing.** Recordings are kept in the app's private storage, and the app has no
  way to get them off the device yet.
- **No guided setup beyond the operating system's own battery optimisation.** Main warns while the
  battery settings restrict the app, as far as the operating system reports them, but does not walk
  you through the battery management a device's maker adds on top of it.
- **No beat detection of its own.** The flash and the beep follow the beats the sensor reports.

What the app does, feature by feature, is in [`docs/spec.md`](docs/spec.md).

Jabjotjai is not affiliated with, endorsed by or sponsored by Polar Electro Oy. Polar and Polar
product names are trademarks of Polar Electro Oy.

---

## Building from source

Open the project in Android Studio (the project JDK is its bundled JBR 25), or build with
`./gradlew assembleDebug`.

Every build is signed with one key, named by four properties in `gradle.properties` in your Gradle
user home (`~/.gradle` unless `GRADLE_USER_HOME` is set):

```properties
jabjotjaiSigningStoreFile=/path/to/your.keystore
jabjotjaiSigningStorePassword=...
jabjotjaiSigningKeyAlias=...
jabjotjaiSigningKeyPassword=...
```

The build stops if any is missing, rather than signing with another key. A build signed with your
own key will not install over one from Releases. See decision
[`0010`](docs/decisions/0010-every-build-is-signed-with-one-stable-key.md).

After cloning, run `git config core.hooksPath .githooks` once. The commit-msg hook keeps commit
subjects in the form `type(scope): description`, which the release notes are generated from. The
pre-commit hook runs `./gradlew spotlessCheck` on a commit that holds Kotlin, as CI does, and
`./gradlew spotlessApply` formats what it finds.

## Releases

CI builds, tests and lints every push to master and every pull request. It checks that both APKs of
master and of a tag are signed with the project's key alone; a pull request is signed with a key made
for its run, and fails if either APK carries the project's key (decision
[`0073`](docs/decisions/0073-ci-signs-every-pull-request-with-a-key-made-for-its-run-and-the-stable-key-signs-only-what-is-kept.md)).
To release, set the version in `app/version.txt`, push master, and once its CI run has passed, push
a tag `vMAJOR.MINOR.PATCH` on that commit. CI runs again on the tag, and once its build and its tests
on an emulator have both passed, drafts a GitHub Release with both APKs and notes generated from the
commit subjects since the previous tag.
See [`.github/workflows/ci.yml`](.github/workflows/ci.yml) and decisions
[`0011`](docs/decisions/0011-ci-checks-every-change-and-drafts-a-release-from-version-tags.md),
[`0012`](docs/decisions/0012-release-notes-are-generated-from-commit-subjects.md) and
[`0091`](docs/decisions/0091-a-release-is-drafted-only-once-the-emulator-job-has-driven-its-release-build-through-the-interruptions.md).

## Documentation

| Where                                      | What                                                           |
| ------------------------------------------ | -------------------------------------------------------------- |
| [`AGENTS.md`](AGENTS.md)                   | The principles every change follows, and how work is done here |
| [`docs/rules/`](docs/rules/)               | What to follow when working in one area of the tree            |
| [`docs/memories/`](docs/memories/)         | Durable facts that are not tied to one area                    |
| [`docs/spec.md`](docs/spec.md)             | What the app does now, feature by feature                      |
| [`docs/raw-format.md`](docs/raw-format.md) | The recording file format, every schema                        |
| [`docs/decisions/`](docs/decisions/)       | Each decision, and the options it rejected                     |
| [`docs/backlog.md`](docs/backlog.md)       | Work known to be outstanding                                   |
| [`docs/ideas.md`](docs/ideas.md)           | What the app might do, not yet chosen                          |
| [`docs/wont-fix.md`](docs/wont-fix.md)     | Faults left as they are, and why                               |
| [`docs/observations/`](docs/observations/) | Dated findings about the sensor, devices and data              |

## License

All rights reserved. The source is public so that it can be read, but it is not licensed for
reuse: copying, modifying or redistributing it needs written permission. You may install and run
the APKs published on the Releases page on your own devices, for your own use. The software is
provided as is, without warranty or guarantee, and is not a medical device. The full terms are in
[`LICENSE`](LICENSE).

The app includes third-party software, including Polar's SDK, each under its own licence. They are
listed, with their licence texts, in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md), which is
also attached to every release and shown in the app, under Third-party licences at the end of the
display settings. The list is generated from the build's dependencies by
[`scripts/third-party-notices.sh`](scripts/third-party-notices.sh), and CI fails if it falls out of
date.

---

<p align="center">Made with ♥ in Bangkok by <a href="https://github.com/benwrk">benwrk</a></p>
