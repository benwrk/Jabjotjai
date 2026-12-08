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
