# Memory index

Durable facts that are not tied to one area of the tree, so a path-scoped rule cannot reach
them. This index is imported and loads every session; the entries themselves are read on demand.

Memory is **curated, not accumulated**, the opposite of `docs/decisions/`, which keeps what was
decided even once it changes. Delete an entry when it stops being true rather than adding a
correction. One line per entry: `- [Title](file.md) — what it saves you from`.

Anything that binds one area belongs in [`docs/rules/`](../rules/); anything with a rejected
alternative belongs in [`docs/decisions/`](../decisions/).

- [PowerShell pipes can change the bytes they pass on](powershell-pipes-change-bytes.md) — piping text into git added an invisible byte-order mark, and captured output gains `\r\n`; pass text as arguments and check raw bytes
- [Instrumented tests run on the emulator, never on the test phone](instrumented-tests-run-on-the-emulator.md) — a connected test run uninstalls the app afterwards, deleting the recordings in its private storage, so the build refuses one given `--serial`, or unless `ANDROID_SERIAL` names only emulators
- [A Dual Messenger copy of the app cannot ask for permissions](a-dual-messenger-copy-cannot-ask-for-permissions.md) — a first-run look without touching the recordings, if its permissions are granted by hand with `pm grant --user 95`
- [Android's scan log shows what Bluetooth actually heard](androids-scan-log-shows-what-bluetooth-heard.md) — whether a sensor is advertising is in logcat's `BtScan.ScanController` onScanResult lines, not in an SDK's list; group them by time before concluding
- [Many emulators at once can freeze the machine](many-emulators-can-freeze-the-machine.md) — each commits 4 to 6 GB and the page file grows onto the system drive; one per task, started only with 8 GB of RAM free, and a guard on load tests
- [Local emulators draw with the GPU, CI's with software](local-emulators-draw-with-the-gpu.md) — `-gpu host` works headless and took a third of the CPU of SwiftShader on a screen test; software only to match CI or test a slow device, as `-gpu swiftshader`
- [Killed emulators leave their disks in temp](killed-emulators-leave-their-disks-in-temp.md) — `-read-only` emulators killed rather than shut down left 27 GB in `%TEMP%\AndroidEmulator`; shut down with `adb emu kill`, clear files untouched for an hour
- [Git Bash rewrites a device's paths given to adb](git-bash-rewrites-device-paths.md) — `/sdcard/...` becomes `C:/Program Files/Git/sdcard/...`; export `MSYS_NO_PATHCONV=1`, and scan pushed files so a file manager shows them
- [The local AVD and CI's emulator differ in language](the-local-avd-and-cis-emulator-differ-in-language.md) — `ui014` runs the app in British English with a 24-hour clock and CI in US English, so two `ViewingBarTest` tests passed locally and failed on CI; pin the language and clock in the test, or run it in both
