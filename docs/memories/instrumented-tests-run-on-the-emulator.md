# Instrumented tests run on the emulator, never on the test phone

The recordings on the test phone live in the app's private storage, with no export yet, and are
the dataset. Uninstalling the app deletes them.

A connected test run (`connectedDebugAndroidTest`, or a run in Android Studio, which uses that task)
installs the app and its test APK, records in the app's own storage, ending any recording in
progress, and by default uninstalls both APKs afterwards. It runs on every device connected,
the phone among them though an emulator is too, unless `--serial` or `ANDROID_SERIAL` names some;
given `--serial`, on the task or on `connectedCheck`, it ignores `ANDROID_SERIAL` (the Android
Gradle plugin 9.5.3's sources, read 2026-12-05 and 2026-12-08). So:

- **The build refuses** every `connected…` and `uninstall…` task in a build given `--serial`, and
  otherwise unless `ANDROID_SERIAL` names only emulators (`app/build.gradle.kts`), and
  `gradle.properties` has a connected run leave the app installed, should one get past that.
- Run instrumented tests on the managed emulator: `gradlew api37DebugAndroidTest`, with
  `-Pandroid.testInstrumentationRunnerArguments.class=<test class>` for one class.
- If a test ever has to run on the phone, copy its recordings off first (`adb exec-out run-as
  com.benwrk.jabjotjai cat files/raw/<file>` for each file, as the local store's backup does), then
  install both APKs with `adb install -r` and start the test with `adb shell am instrument`, as
  `StrapStallTest` says.
- Installing a build with `adb install -r` keeps the app's data; that is how builds reach the phone.
