---
number: 0048
title: 'CI runs the instrumented tests and the interruptions script on one API 36 emulator it starts itself, not on a Gradle Managed Device'
status: Accepted
component: repo
area: tooling
date: 2026-12-01
---

# 0048 — CI runs the instrumented tests and the interruptions script on one API 36 emulator it starts itself, not on a Gradle Managed Device

Amends: `0021`
Amended by: `0060`, `0091`, `0115`, `0129`

## Context

Decision `0021` has CI run the instrumented tests "in a job of its own: Gradle Managed Devices,
with an image at API 37, the target level", and has `scripts/interruptions.sh` drive "the same
emulator" with `adb`.

**A managed device and the script do not fit.** Gradle starts a managed device for the test task
and closes it when the task ends: "Gradle will: 1. Automatically start up an emulator matching the
device definition ... 2. Run the tests on this device. 3. Close the emulator upon completion." The
same page says "These APIs are experimental and may change without notice"
(developer.android.com/reference/tools/gradle-api/9.0/com/android/build/api/dsl/
ManagedVirtualDevice, read 2026-12-01). By the time the script could run, the emulator the tests
ran on is gone.

**The API 37 image cannot run the tests on GitHub's runners.** On the API 37.0 `default` x86_64
image (revision 6) with emulator 37.3.10, reading a frame back from the emulator's renderer aborted
with "Assertion failed: !rcEnc->featureInfo()->hasReadColorBufferDma":

- Under `swiftshader_indirect`, nine instrumented tests ran, then system_server aborted in its
  `TaskSnapshotPersister` thread and the run ended with "INSTRUMENTATION_ABORTED: System has
  crashed".
- `screencap` aborted with the same message under `swiftshader`, `software`, `lavapipe`, `swangle`,
  and `swiftshader` with `-feature -GLDMA`, each on an emulator of its own (2026-12-01).
- On Windows, with the same image and emulator version under `swiftshader_indirect`, `screencap`
  gave a picture and system_server survived a task going to the background. The runner's emulator
  log has no Vulkan lines, where the Windows one sets up SwiftShader's Vulkan ICD. Mechanism
  unconfirmed.

Other projects report the same abort on API 37 images in CI, each read 2026-12-01:
rock3r/clockblock#122 (`google_apis`, stable 37.2.12 and canary 37.3.3, also under `-gpu guest`;
its e2e job was made non-blocking), pohunekd/pohunek-companion-android#25 (`google_apis`, 37.2.12,
also with `-feature -GLDMA,-GLDMA2,-HostComposition`; moved to
`system-images;android-36;google_apis;x86_64`, where `screencap` gave pictures),
not-mehul/Mise#10 ("API 36 is still the required emulator check") and
JMR-dev/LibreMediaConverter#190. Google issue 557246813 was named as tracking it; its page needs
signing in, and was not read.

**Other facts the job rests on**, each checked on 2026-12-01:

- **The API 36 image.** `system-images;android-36;default;x86_64`, AOSP's image as the local
  `api37` managed device uses at 37, is revision 2 and needs emulator 35.4.9 or later
  (dl.google.com/android/repository/sys-img/android/sys-img2-3.xml). The script needs `adb root`,
  and checks that it works.
- **The renderer.** The emulator's default, `auto`, lets it "choose between hardware or software
  graphics acceleration" and is "the recommended mode for most users";
  `swiftshader_indirect`, which `0021` records managed devices on GitHub Actions needing, is
  "Deprecated in version 36.4.9" (developer.android.com/studio/run/emulator-acceleration).
- **The tests on a named device.** AGP 9.5.3's `connectedDebugAndroidTest` offers `--serial`, which
  "will fail if it cannot connect to the device" (`gradlew help --task
  :app:connectedDebugAndroidTest`), but on the runner it failed with a bare
  `UnsupportedOperationException` before any test ran. In the task's bytecode,
  `getFilteredDevices` removes each serial it finds from the list `ListProperty.get()` returned,
  which throws that if the list cannot be changed; the stack trace was not seen. The task also
  reads `ANDROID_SERIAL`, which developer.android.com documents only for `adb`: its
  `ConnectedDeviceProvider` then tests only that device, and fails with "Connected device with
  serial ... not found!" if it is absent (AGP 9.5.3's classes).
- **Acceleration.** GitHub's standard Linux runners give the emulator KVM after a udev rule
  (github.blog/changelog/2024-04-02-github-actions-hardware-accelerated-android-virtualization-now-
  available), as `0021` records.
- **Proof that the tests ran.** A test whose assumption fails is skipped, and its task still
  succeeds. `InterruptedRecordingFilesTest` skips itself when the script's files are missing, and
  two instrumented tests skip themselves without instrumentation arguments: `ReadmeScreenshots`,
  run by `scripts/readme-screenshots.sh`, and `StrapStallTest`, which needs a worn sensor.

## Decision

An API 36 image for CI until the API 37 one is fixed was chosen, over running only the tests that
do not draw plus the script, and over leaving the device tests out of CI; and, on the runner,
removing the app from recent apps with Clear all when a swipe does not. This is what the
`emulator` job in `.github/workflows/ci.yml` does.

- **CI tests on API 36 until Google fixes the API 37 image.** The app's target, API 37, stays
  checked on the test phone, with the sensor worn, as `0021` has it.
- **The emulator job starts one emulator itself**: an AVD made with `avdmanager` from the API 36
  `default` image, a Pixel 6 with the local managed device's cores, memory and data partition,
  started without a window, audio or snapshot, with the emulator's default renderer. It boots while
  the job builds the APKs, and the job stops at once if `screencap` gives no picture.
- **The instrumented tests and then the script run on it**: `connectedDebugAndroidTest` with
  `ANDROID_SERIAL` naming it, then `sh scripts/interruptions.sh` against the same serial, which
  runs `InterruptedRecordingFilesTest` on the files it copied off. The script runs even when the
  instrumented tests failed, so each reports on its own.
- **On the runner the app leaves recent apps by Clear all.** The script swipes its card away over
  300 ms, then drags it the whole way up (600 ms at first, which a local API 36 emulator
  never took; the drag removed the card 14 times in 14 there and 6 in 6 on API 37), and when both
  leave it there taps Clear all, saying so in the log; the checks
  after it are the same. On the runner neither swipe dismissed the card in three runs, the
  launcher's log reading as a scroll of the recent apps, mechanism unconfirmed, while on a local
  API 36 emulator a swipe of 200 to 300 ms did 6 times in 6 and on API 37 one of 300 ms 4 times in 5
  (2026-12-01). So CI checks removal from recent apps by Clear all, and the swipe itself is checked
  on a local emulator and the test phone. Whether the operating system removes a task the same way
  for both is not documented.
- **The job then reads the JUnit results** and fails unless instrumented tests ran with only
  `ReadmeScreenshots` and `StrapStallTest` skipped, and `InterruptedRecordingFilesTest` ran and was
  not skipped. On an emulator before Android 16 QPR2 (API 36.1), as CI's API 36.0 one is,
  `RecordingWithFakeSensorTest.theNotificationCanBeALiveUpdate` may skip as well, since an app can
  ask for a Live Update only from 36.1 (the test says why). So CI never checks that the recording's
  notification can be promoted to a Live Update; the local managed device, at API 37, does.
- **A failed run keeps** the reports, the test results, the script's files, the emulator's log,
  a logcat dump, a screenshot, what UI Automator reads on screen and the recent tasks.
- **It runs beside the build job, needing nothing from it**, on every push and pull request the
  workflow runs for. The release job does not wait for it.
- **The managed device stays at API 37 for running the tests locally**, with
  `gradlew api37DebugAndroidTest`.

## Rejected

**A managed device for the tests and a second emulator for the script.** The job would boot the
same image twice, configured in two places, and would carry the code that starts and waits for an
emulator anyway, for the script.

**A managed device for both.** Gradle closes it when the test task ends, before the script could
reach it.

**A third-party action to start the emulator**, such as `ReactiveCircus/android-emulator-runner`:
its README gives its `script` input as where to run the tests on the emulator (read 2026-12-01),
so the action would run the Gradle builds that hold the signing secrets. The start and the wait it
would replace are two steps of the workflow.

**Only the tests that do not draw, plus the script, on API 37.** system_server aborted in its
`TaskSnapshotPersister` thread, and the script presses Home with the app on screen, so which tests
and steps would survive is not clear from what they draw. It was not measured.

**Leaving the device tests out of CI until the API 37 image is fixed**, or running them without
letting them fail the run, as rock3r/clockblock did: the interruptions would again be checked only
on the test phone, which `0021` set out to change, and a check that cannot fail shows nothing.

## Consequences

- CI no longer runs the app on its target level. Behaviour that differs between API 36 and 37 is
  checked only on the test phone and by the local managed device.
- When Google publishes an API 37 image that gives a frame back on the runner, CI moves to it: a
  change to `SYSTEM_IMAGE` and this entry's successor.
- On the runner the emulator booted in about 50 s ("Boot completed in 50428 ms", API 37), within
  the 1.5 minutes the build takes beside it, and installing the emulator and its image took about a
  minute (2026-12-01).
- A new instrumented test that skips itself without arguments fails CI until the job's list of
  tests that may skip names it.
- Decision `0021` gains `Amended by: 0048`.
- The job keeps its own entry of Gradle's downloads, restored first, the build job's nearest when
  it has none, and saved only after a master run succeeds, as decision `0030` has the build job do.
  Added: the instrumented tests download what the build job never does, the test
  platform's JUnit artifacts among them, and fetched afresh on its second master run they met Maven
  Central's 429 (run 46675593194).
- Added: the job keeps the emulator and its system image between runs too, in an entry named after
  their revisions on disk. The newest entry is restored, sdkmanager installs only what is missing
  or updated since, and a master run that succeeds with other revisions than it restored saves
  them anew, so a newer emulator is still taken as before. The step installing them took 10 min
  15 s of a 25 min job on run 48088329223 (2026-12-08), where installing them took about a minute
  on 2026-12-01; why it grew is unconfirmed. A key bumped by hand was not chosen: it would keep an emulator Google has
  updated since until someone bumped it, and once its entry had expired, save the newest under a
  name that no longer said what it held.
