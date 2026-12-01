# Memory index

Durable facts that are not tied to one area of the tree, so a path-scoped rule cannot reach
them. This index is imported and loads every session; the entries themselves are read on demand.

Memory is **curated, not accumulated**, the opposite of `docs/decisions/`, which keeps what was
decided even once it changes. Delete an entry when it stops being true rather than adding a
correction. One line per entry: `- [Title](file.md) — what it saves you from`.

Anything that binds one area belongs in [`docs/rules/`](../rules/); anything with a rejected
alternative belongs in [`docs/decisions/`](../decisions/).

- [PowerShell pipes can change the bytes they pass on](powershell-pipes-change-bytes.md) — piping text into git added an invisible byte-order mark, and captured output gains `\r\n`; pass text as arguments and check raw bytes
- [In CI, "plugin was not found" can be a failed download](ci-plugin-not-found-can-be-a-network-failure.md) — Gradle prints the same message for a network error as for a missing plugin, and only `--debug` shows which; it was Maven Central's 429, which a run starting with an empty cache meets, and decision `0030` makes such runs rare
- [Instrumented tests run on the emulator, never on the test phone](instrumented-tests-run-on-the-emulator.md) — a connected test run uninstalls the app afterwards, deleting the recordings in its private storage
- [A Dual Messenger copy of the app cannot ask for permissions](a-dual-messenger-copy-cannot-ask-for-permissions.md) — a first-run look without touching the recordings, if its permissions are granted by hand with `pm grant --user 95`
- [The H10's RR intervals miss beats for seconds after movement](the-h10-misses-beats-for-seconds-after-movement.md) — a long RR interval next to movement is the sensor not counting, not a pause: all five over 2 s on the first night were, and running it misses single beats; the ECG keeps them
