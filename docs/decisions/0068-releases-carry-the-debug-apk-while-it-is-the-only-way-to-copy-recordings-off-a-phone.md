---
number: 0068
title: 'Releases carry the debug APK while it is the only way to copy recordings off a phone, and say so'
status: Proposed
component: repo
area: tooling
date: 2026-12-05
---

# 0068 — Releases carry the debug APK while it is the only way to copy recordings off a phone, and say so

Amends: `0011`
Amended by: `0073`

Corrected 2026-12-05: backup is on (`android:allowBackup="true"`, decision `0019`), not off as this
entry said, citing `0008`; `adb backup` still takes no data from the release build, by Android 12's
restriction for apps that target it (developer.android.com/about/versions/12/behavior-changes-12, read
2026-12-05). And the debug build is the only way to copy recordings to a computer, not the only way
they leave a phone: a device-to-device transfer moves them to another (decision `0019`).

## Context

Each release carries `jabjotjai-<version>-debug.apk` beside the release build, and CI keeps the same
debug APK as an artifact of every run on master, and of every pull request given the signing secrets
(`.github/workflows/ci.yml`, decision `0011`). Both builds have the same application id and are signed
with the same key (decision `0010`), so the debug build installs over the release build as an update and
keeps its recordings, as long as its version code is not lower: Android prevents "users from installing
an APK with a lower `versionCode` than the version currently installed on their device"
(developer.android.com/studio/publish/versioning, read 2026-12-05).

The debug build is debuggable, which is what lets its private files be read over USB:

- `adb shell run-as` works only for a debuggable package: "Reject any non-debuggable package"
  (AOSP `system/core/run-as/run-as.cpp`, main, read 2026-12-05). That is how recordings have been copied
  off the test phone so far (`docs/memories/instrumented-tests-run-on-the-emulator.md`).
- It needs the phone unlocked, USB debugging on and the computer accepted: Android "ensures that USB
  debugging and other adb commands cannot be executed unless you're able to unlock the device and
  acknowledge the dialog" (developer.android.com/tools/adb, read 2026-12-05).
- `adb backup` is no way out of the release build, though backup is on (`android:allowBackup="true"`,
  decision `0019`): "For apps that target Android 12 (API level 31) or higher, when a user runs the
  `adb backup` command, app data is excluded from any other system data that is exported from the
  device", unless the app sets `android:debuggable` to `true`
  (developer.android.com/about/versions/12/behavior-changes-12, "ADB backup restriction", read
  2026-12-05). The app targets Android 17.

The app cannot export a recording yet, so the debug build is the only way to copy a recording to a
computer (`README.md`, "Not there yet"). A device-to-device transfer moves recordings only to another
phone, and is not relied on past about six nights of them (decisions `0019` and `0042`). The release
notes said only that it is "the debug build of the same commit".

A review of the app on 2026-12-05 added that dropping the debug APK from releases alone would close
nothing: CI's artifact is the same APK, signed with the same key.

## Decision

Taken by an agent while the owner was away, so proposed, not accepted.

- **The debug APK stays on every release, and in CI's artifacts, while it is the only way to copy
  recordings off a phone.** Both places are kept or dropped together.
- **Each release's notes say why it is there and what it allows**: installed over the release build
  it keeps the recordings, and lets them be copied off over USB with `adb shell run-as`; and anyone who
  has the phone unlocked, with USB debugging on and a computer it accepts, can do the same even where
  only the release build is installed, since the debug APK installs over it. `README.md` says the same
  in short.

## Rejected

**Telling testers to install the release build to keep their recordings from being read.** Anyone who
can use adb on the phone can install the debug APK over the release build first, so the release build
alone keeps no one out.

**Dropping it from releases only.** CI's artifact of every push to master is the same APK and installs
the same way.

**Dropping it from both now.** Recordings could then not be copied to a computer at all until the app
can export them (`docs/backlog.md`, "Shape how recordings are stored and described, reach the user's own cloud, and
stream live").

**Leaving the notes as they were.** A tester picking between two APKs was not told that one of them
opens the recordings to a computer.

## Evidence

On an API 37 emulator, 2026-12-05 (Google's image, a `user` build with `ro.debuggable=0`,
17/CE2A.260420.051.A2), with both APKs of 0.12.0 built from one commit and signed with the stable key:
the release build installed, `adb shell run-as com.benwrk.jabjotjai ls` answered "package not
debuggable", and the app was opened once, which wrote two files under `files/`. `adb install -r` of the
debug build then succeeded as an update: the package kept its `firstInstallTime` and gained the
`DEBUGGABLE` flag, and `run-as` listed and read the files the release build had written. No recording
was made, so it was the app's own files that were read, not a raw file.

## To undo it

Once the app can export, or move recordings by any other way, stop copying the debug APK into `dist/`
and take its line out of the notes, stop the step "Keep the debug APK" or keep the release APK there
instead, and change `README.md`'s install line. A copy already published still installs over any
release whose version code is not higher than its own.
