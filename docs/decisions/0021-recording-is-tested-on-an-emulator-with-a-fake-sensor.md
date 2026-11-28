---
number: 0021
title: 'Recording is tested on an emulator in CI with a fake sensor behind the app''s own interface'
status: Proposed
component: app
area: tooling
date: 2026-11-28
---

# 0021 — Recording is tested on an emulator in CI with a fake sensor behind the app's own interface

Amends: `0011`

## Context

The stop-and-resume paths of decision `0013`, and the way a dropout is recorded, have only been
checked by hand, on the test phone with the sensor worn (`docs/backlog.md`, the entry on testing
interruptions in CI without a sensor). On 2026-11-28 such a check found an update that did not
resume the recording while the app was on screen, and Bluetooth was switched off while capturing
for the first time. The backlog asks for tests that run on every push, with a fake sensor that
exists only in test code.

The app has the libraries for tests on a device (Compose's `ui-test-junit4`, Espresso, AndroidX
JUnit) and the default `AndroidJUnitRunner`. Its one such test, `LockLayerTest`, checks the
monitor lock with Compose's test rule, finding it by its content description, and is run by hand
on a device or an emulator; CI runs no instrumented tests (decision `0011`).

Nothing can hand the app a fake sensor. `PolarApi.get` creates the process's one Polar SDK
instance with `PolarBleApiDefaultImpl`, and `CaptureService` and `ScanViewModel` call it. In SDK
9.0.0, `PolarBleApi` is an abstract class, not an interface: it implements 17 interfaces and, with
them, has up to 156 abstract members (`javap` on `polar-ble-sdk-9.0.0.aar`, 2026-11-28). The app
calls eight: `setApiCallback`, `connectToDevice`, `disconnectFromDevice`, `requestStreamSettings`,
`startEcgStreaming`, `startAccStreaming` and `startHrStreaming` from `PolarH10Link`, and
`searchForDevice` from `ScanViewModel`. The data and callback types these take and return have
public constructors, so a test can build them.

What the platform and its tools give, each read on 2026-11-28:

- **A test in the app's `androidTest` runs in the app's process**: "an instrumentation thread is
  started inside the application process VM" (source.android.com/docs/core/tests/development/
  instrumentation). A test that force-stops, kills or reinstalls the app ends itself. The
  Macrobenchmark library left the app's process for that reason: "In process, macrobench wouldn't
  be able to compile/kill/cold start the app" (developer.android.com/jetpack/androidx/releases/
  benchmark, 1.2.0-alpha07). How it runs in a process of its own, a `com.android.test` module with
  the property `android.experimental.self-instrumenting`, is not documented on
  developer.android.com; only Google's sample `android/performance-samples` sets it.
- **A test can give the app another `Application` class**: a custom runner overrides
  `newApplication`, which Hilt's testing guide gives as a general way "to specify a custom
  application to run in tests" (developer.android.com/training/dependency-injection/hilt-testing).
  No document says which `Application` a process uses when the operating system restarts it after
  a kill; the `Instrumentation` reference has that class created "when running with
  instrumentation turned on".
- **UI Automator tests "across system and installed apps"**: it can press Home and Recents and
  run shell commands "using shell user identity" (developer.android.com/training/testing/
  other-components/ui-automator-legacy; the `UiDevice` reference).
- **Gradle Managed Devices start emulators from Gradle and run the tests on them**. Their DSL
  "may change without notice", and AGP 9.0 removed its `devices` property
  (developer.android.com/studio/test/gradle-managed-devices; the AGP 9.5 DSL reference; the AGP 9.0
  release notes). On GitHub Actions they need `swiftshader_indirect` rendering. The Automated Test
  Device images they can use leave out SystemUI and the launcher, so there is no notification
  shade, Home or Recents on them; Google's SDK repository lists them for API 30 to 37, though the
  page says API 30 only.
- **GitHub's standard Linux runners give the emulator hardware acceleration**, since 2024-04-02,
  after a udev rule (github.blog/changelog/2024-04-02-github-actions-hardware-accelerated-android-
  virtualization-now-available), though GitHub's runner documentation calls nested virtualization
  "not officially supported" (docs.github.com/en/actions/concepts/runners/github-hosted-runners).
- **A test cannot read what the monitor draws.** Compose UI tests find what is in the semantics
  tree, and a composable with no semantics properties "isn't included" in it
  (developer.android.com/develop/ui/compose/accessibility/semantics). The monitor draws its traces
  and its reading under a held finger on a canvas.
- **The emulator has Bluetooth, Classic and BLE, from API 31** (developer.android.com/studio/run/
  emulator-networking). A simulated peripheral speaking a vendor's own protocol is documented only
  by the Bumble project, not by Android. The manifest's required `bluetooth_le` does not stop an
  install: such elements "are informational only" (the `<uses-feature>` reference).

`AGENTS.md` rules out any build or runtime switch through which a shipped build behaves
differently. The three schema 1.2 reference files in `app/src/test/resources/raw-reference` hold
ECG, accelerometer and heart-rate frames as the SDK delivered them on the test phone.

## Decision

Proposed; nothing is built until the owner accepts it.

- **The app reaches the sensor through an interface of its own**, `SensorApi`, holding the eight
  calls above with the SDK's own types. `PolarSensorApi` passes each to the SDK and does nothing
  else. `PolarH10Link` and the scan take a `SensorApi`; `PolarApi` stays the one place that
  creates the SDK.
- **The app gets an `Application` class that supplies its `SensorApi`**: the real one, created
  when first asked for. The shipped app has no flag, property, setter or build variant that
  selects another.
- **Tests give the app a fake sensor through a test runner** that overrides `newApplication` with
  a test `Application` whose `SensorApi` is the fake. The runner, that `Application` and the fake
  are in `app/src/androidTest` only.
- **The fake sensor replays a reference file**: the frames of a schema 1.2 file at their own pace,
  and on cue what the SDK would report: connecting and connected, features ready, a
  disconnection, a stream error, a reconnection, and the sensor's clock starting again.
- **The tests run in the app's process and check what is written**, not only what is shown: a
  recording fed by the fake sensor, its raw file read back with the app's own decoders (frames,
  events, `gap` records), dropouts and reconnections, the monitor, the offer to resume and the
  list of recordings. A test that needs the notification shade uses UI Automator.
- **Each row's reading under a held finger is also its content description**, so a test can read
  it, and so can TalkBack.
- **CI runs them on an emulator on every push and pull request**, in a job of its own: Gradle
  Managed Devices, with an image at API 37, the target level, that includes SystemUI, which the
  notification tests need and an ATD image leaves out. Which such image Google publishes for API 37
  is checked when the job is built. This replaces decision `0011`'s "No instrumented tests run in
  CI".
- **The interruptions that end the app's process are driven from outside it**, since an update,
  Force stop, a kill that the operating system restarts and swiping the app away all end a test
  that runs in it. A script on the CI machine drives the same emulator with `adb`, as the test
  phone was driven on 2026-11-28 (`install -r`, `am force-stop`, `kill`, input), then pulls the raw
  files and checks them with the app's own decoders on the JVM; it uses only documented tools. The
  app runs without a test runner there, so it uses the real SDK and finds no sensor: the script
  checks the lifecycle the backlog names, the ending note and its reason, the resumed segment's
  `continues`, and whether the service came back, not frames after the resume. On an emulator
  without a sensor the scan finds nothing, and whether a recording started by a test with the fake
  keeps capturing after the test run ends is not documented, so how the script starts a recording
  is settled by a probe on the emulator before it is built.
- **The test phone checks them too, with the sensor worn**: before a release, and after a change
  to how a recording stops or resumes. It covers what only it can show: frames after the resume,
  and One UI's own handling, such as the update that did not resume the recording while the app
  was on screen. Recommended, not required for a release, as the backlog asks.

The owner chose the script, with the test phone as well at times (2026-11-28), over a separate
test module and over leaving these to the test phone alone.

## Rejected

**A separate `com.android.test` module running in a process of its own**, through
`android.experimental.self-instrumenting`, to drive the app with UI Automator. Android does not
document the property; only its benchmark sample uses it.

**Leaving the interruptions to the test phone alone.** They would then be checked only when
someone has the phone and the sensor at hand, which is what the backlog set out to change.

**Faking `PolarBleApi` itself.** A subclass of the SDK's abstract class would override up to 156
members to use eight, and would break whenever an SDK upgrade added one. Java's proxies, which can
answer the unused ones generically, work only for interfaces.

**A setter, flag or build variant in the app that selects the fake.** A way for a shipped build to
behave differently (`AGENTS.md`).

**A dependency-injection framework such as Hilt.** A dependency and a code generator for one seam;
Hilt's testing guide swaps the `Application` through `newApplication`, as this does.

**Appium or Maestro.** Tools outside the Gradle build that CI would install and run separately. UI
Automator reaches the system UI from the same Kotlin test code.

**Robolectric for these tests.** It runs the app on the JVM, where nothing kills or restarts it as
the operating system does, which is what these paths are about.

**A simulated H10 in the emulator's Bluetooth, through Bumble.** It would test the SDK as well,
with no seam in the app, but means writing a peripheral that speaks Polar's streaming protocol, and
Android documents no such peripheral working with an emulated device. Worth revisiting if the SDK
itself needs testing.

**Screenshot tests of the monitor.** Android's tool for them is experimental on AGP 9.5
(developer.android.com/studio/preview/compose-screenshot-testing-with-testsuites, read 2026-11-28),
and an image changes with any change of font or rendering. The values are checked through their
content descriptions instead.

**Devices in the cloud, such as Firebase Test Lab.** An account and a cost for what an emulator
covers. The test phone stays for what only it can show: the sensor and One UI's battery
management.

## Consequences

- `PolarH10Link` changes only in the type it takes. `PolarSensorApi` is covered only on the test
  phone.
- An SDK upgrade touches `PolarSensorApi`, and nothing in the tests.
- CI gains a job that starts an emulator; how long it takes is not measured.
- Once accepted, decision `0011` gains `Amended by: 0021`, and the backlog entries on testing
  interruptions in CI and on splitting `CaptureService` point here.
