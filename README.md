# Jabjotjai

<p align="center">
  <img src="docs/screenshots/monitor-landscape.gif" alt="The live monitor in landscape: two cascaded ECG rows, 15-minute heart-rate and RR rows broken where the recording resumed, and the accelerometer's Z axis, with the sensor's status in the bar above" width="900">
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
because uninstalling deletes them.

<table align="center">
  <tr>
    <td><img src="docs/screenshots/rewinding.gif" alt="Pausing, then dragging the timeline back to before a recording resumed while the monitor follows, and playing on from there" width="400"></td>
    <td><img src="docs/screenshots/monitor-fast-slow.png" alt="The same ECG at 25 mm/s and at 6.25 mm/s, above heart-rate and RR trends" width="400"></td>
    <td rowspan="4"><img src="docs/screenshots/monitor-portrait.png" alt="The monitor in portrait: fast and slow ECG above heart-rate and RR trends" width="170"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/chart-readout.png" alt="A finger held on the chart reads every row under it: the ECG in µV and motion in mG to the millisecond, heart rate and RR to the second" width="400"></td>
    <td><img src="docs/screenshots/viewing.png" alt="Viewing a finished recording from 03:38, paused nine minutes in, its rows as they were" width="400"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/monitor-lock.png" alt="The locked monitor after a touch: dimmed, with a track down from the lock to a ring and the hint to slide it there" width="400"></td>
    <td><img src="docs/screenshots/cascaded-ecg.png" alt="Five ECG rows cascaded into one long sweep" width="400"></td>
  </tr>
  <tr>
    <td colspan="2" align="center"><img src="docs/screenshots/chart-rows.png" alt="The display settings: each row of the chart with its signal and speed, or cascaded or joined to the row above" width="400"></td>
  </tr>
</table>

<table align="center">
  <tr>
    <td><img src="docs/screenshots/main.png" alt="Main: the running recording at the top, then the night's earlier recordings with how long each ran, how it ended and its interruptions" width="260"></td>
    <td><img src="docs/screenshots/recording-page.png" alt="A recording's page: when it started and ended, its sensor, its interruption and how it ended, with View and Delete" width="260"></td>
    <td><img src="docs/screenshots/strap-picker.png" alt="Picking the sensor from a scan of nearby sensors" width="260"></td>
  </tr>
</table>

## About this app

**Watch it live, like a bedside monitor**

- **ECG, motion and heart rate on one screen**: the ECG sweep, the accelerometer's X, Y and Z
  traces, the heart rate beside a heart that flashes at every beat the sensor reports, and the last
  RR interval.
- **Read it the way a monitor is read**: sweep speed from 6.25 to 50 mm/s and ECG gain from ×0.25
  to ×4 of 10 mm/mV, or automatic scaling, with a 1 mV calibration pulse that follows both. The
  gain is one per signal, so every ECG row is drawn to the same scale and rows compare directly.
- **Lay out the chart as you need it**: up to six rows, each showing ECG, the accelerometer, a
  single axis, heart rate or RR intervals. A row can be a graph of its own, with its own speed,
  or join the row above into one taller graph, or cascade on from it into one long sweep, the way
  a bedside monitor folds a long ECG strip across its screen.
- **Heart-rate and RR trends**: rows that plot the values the sensor reported across 1 to 60
  minutes, sweeping like the waveforms or scrolling with the newest value at the edge. They reach
  back through a recording that resumed, with the time in between shown as a break.
- **Stray values do not flatten the trends**: the heart-rate and RR rows scale to the middle 98%
  of their values, leave out or dim values the sensor sent without skin contact, and keep RR
  intervals beyond a limit you choose off the scale. A value left off the scale is marked at its
  edge, and the recording keeps every value.
- **Read every row under your finger**: hold a finger on the chart to see, in each row, the value
  there and its time: the ECG in µV, motion in mG, heart rate and RR intervals.
- **Lock it against stray touches**, for exercise: locked, the monitor takes no touch until the
  lock is slid down, and it can dim the screen.
- **An optional beep at each beat**, with its own volume, in the foreground or in the background
  too.
- **Nothing is hidden by the display**: a peak that runs off the edge of its row is drawn on the
  edge and marked as clipped.
- **Landscape or portrait**, filling the screen either way, and under the camera too if you
  choose, with the labels kept clear of it.
- **Back to the defaults in one tap**: every display setting can be restored, after asking.

**Rewind the recording while it is still running**

- **A timeline like a video player's**: pause, drag to any moment, jump 15 seconds back or
  forward, replay at 0.5× to 8×, and return to live with one tap. It spans the whole recording,
  including the time before it resumed, with the gap between kept as a gap.
- **The past is shown exactly as it was received**, read back from the recording itself.

**Your recordings, kept and listed**

- **Every recording in one list**, newest first: one row from Start to Stop however often it was
  interrupted, with how long it ran, the time not recorded and how it ended. Start connects to
  the sensor you used last, without a scan.
- **View any recording** in the monitor, with your rows and the same playback controls, even while
  another is recording.
- **Delete into a bin** that keeps a recording for 30 days, with Undo and Restore. A recording in
  which nothing was recorded goes there by itself.

**Keeps recording when you are not looking**

- **Runs in the background** until you stop it, with a notification showing heart rate, RR
  interval, connection, gaps, the sensor's battery and skin contact. It is shown on the lock
  screen, and the app asks for it to be shown as a Live Update where the device supports one.
- **Swiping the app away does not stop a recording.** After an app update the recording resumes
  by itself. If the app is stopped any other way, it offers to resume the recording the next time
  it is opened, and the time in between is kept as a gap.
- **Warns you about battery optimisation**, which can end an overnight recording, while it is
  switched on, and a tap on the warning asks the operating system to let the app run
  unrestricted.

**Honest data**

- **Nothing is filtered, cleaned or downsampled.** Every sample is written to the device as
  it arrives, so a crash costs seconds, not the night.
- **A dropout is recorded as a gap**, never stitched over, so it cannot pass for a real event.
- **Timestamps are kept as the sensor delivered them**, alongside the device's own clocks.
- **Plain, documented files**: one JSON object per line, described in
  [`docs/raw-format.md`](docs/raw-format.md).

> **Not a medical device.** Jabjotjai is not intended to diagnose, treat or monitor any medical
> condition, and must not be relied on for any medical decision. It is provided as is, without
> warranty or guarantee of any kind. See [`LICENSE`](LICENSE).

## What's new

- **Your recordings, listed**: the app opens on a list of them, each one row from Start to Stop,
  with a page of its own.
- **View a past recording** in the monitor, even while another is recording.
- **Delete into a bin** that keeps a recording for 30 days. A recording in which nothing was
  recorded goes there by itself.
- **Lock the monitor** against stray touches.
- **Read every row under your finger**: the ECG and motion too, not only heart rate and RR.
- **Start in one tap**, with the sensor you used last.
- **Your display settings follow you to a new phone**, through Android's backup.
- **The playback bar fits a portrait screen**, clear of the gesture handle.

Each release's notes, generated from its changes, are on the
[Releases](https://github.com/benwrk/Jabjotjai/releases) page.

## Data safety

- **No data collected, no data shared.** The app does not request internet access, and there is
  no account.
- **Recordings stay on your device**, in the app's private storage, and are excluded from
  Android's cloud backup. Your display settings are included in it, so they follow you to a new
  phone.
- **Uninstalling deletes every recording.** There is no export yet (see below), so keep the app
  installed and update it in place.

## App info

|           |                                                                                                                                                                                           |
|-----------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Version   | An early prerelease; see the [latest release](https://github.com/benwrk/Jabjotjai/releases/latest)                                                                                        |
| Requires  | Android 13 or later, and a Polar H10 heart rate sensor                                                                                                                                    |
| Tested on | Samsung Galaxy S25, Android 17, One UI 9.0                                                                                                                                                |
| Install   | The APK from [Releases](https://github.com/benwrk/Jabjotjai/releases): `jabjotjai-<version>.apk` is the release build, `jabjotjai-<version>-debug.apk` the debug build of the same commit |

Every build is signed with the same key, so a newer version installs over an older one and keeps
your recordings.

**Permissions**

| Permission                                    | Why                                                                           |
|-----------------------------------------------|-------------------------------------------------------------------------------|
| Nearby devices (Bluetooth)                    | Finding and connecting to the sensor. Never used for location.                |
| Notifications                                 | The recording's notification, shown while it runs.                            |
| Foreground service, wake lock                 | Keeping the recording running with the screen off.                            |
| Ignore battery optimisations                  | Asking, when you tap the amber battery icon, to let recordings run.           |
| Companion device presence, background running | Declared by a library the app includes; the app's own code does not use them. |

**Not there yet**

- **No export or sharing.** Recordings are kept in the app's private storage, and the app has no
  way to get them off the device yet.
- **No guided setup beyond the operating system's own battery optimisation.** Battery management
  a device's maker adds on top of it is not covered.
- **No beat detection of its own.** The flash and the beep follow the beats the sensor reports.

What each version does is in [`docs/spec.md`](docs/spec.md).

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

After cloning, run `git config core.hooksPath .githooks` once. The hook keeps commit subjects in
the form `type(scope): description`, which the release notes are generated from.

## Releases

CI builds, tests and lints every push to master and every pull request, and checks that both APKs
are signed with the project's key. To release, set `appVersion` in `app/build.gradle.kts`, push
master, and once its CI run has finished, push a tag `vMAJOR.MINOR.PATCH` on that commit. CI then
drafts a GitHub Release with both APKs and notes generated from the commit subjects since the
previous tag. See [`.github/workflows/ci.yml`](.github/workflows/ci.yml) and decisions
[`0011`](docs/decisions/0011-ci-checks-every-change-and-drafts-a-release-from-version-tags.md) and
[`0012`](docs/decisions/0012-release-notes-are-generated-from-commit-subjects.md).

## Documentation

| Where                                      | What                                                           |
| ------------------------------------------ | -------------------------------------------------------------- |
| [`AGENTS.md`](AGENTS.md)                   | The principles every change follows, and how work is done here |
| [`docs/spec.md`](docs/spec.md)             | What the app does, version by version                          |
| [`docs/raw-format.md`](docs/raw-format.md) | The recording file format, every schema                        |
| [`docs/decisions/`](docs/decisions/)       | Each decision, and the options it rejected                     |
| [`docs/backlog.md`](docs/backlog.md)       | Work known to be outstanding                                   |

## License

All rights reserved. The source is public so that it can be read, but it is not licensed for
reuse: copying, modifying or redistributing it needs written permission. You may install and run
the APKs published on the Releases page on your own devices, for your own use. The software is
provided as is, without warranty or guarantee, and is not a medical device. The full terms are in
[`LICENSE`](LICENSE).

The app includes third-party software, including Polar's SDK, each under its own licence. They are
listed, with their licence texts, in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md), which is
also attached to every release. The list is generated from the build's dependencies by
[`scripts/third-party-notices.sh`](scripts/third-party-notices.sh), and CI fails if it falls out of
date.

---

<p align="center">Made with ♥ in Bangkok by <a href="https://github.com/benwrk">benwrk</a></p>
