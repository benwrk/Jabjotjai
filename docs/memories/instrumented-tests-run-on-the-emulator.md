# Instrumented tests run on the emulator, never on the test phone

The recordings on the test phone live in the app's private storage, with no export yet, and are
the dataset. Uninstalling the app deletes them.

A connected test run (`connectedDebugAndroidTest`, or a run in Android Studio aimed at the phone)
installs the app and its test APK, runs the tests, and then uninstalls the APKs, unless the property
`android.injected.androidTest.leaveApksInstalledAfterRun` is set. Read 2026-12-01 in the Android
Gradle plugin 9.5.3's classes: the property is a `BooleanOption`, and the connected-test classes
carry an uninstall step. Its default was not read from source, and the run was not tried on the
phone.

So:

- Run instrumented tests on the managed emulator: `gradlew api37DebugAndroidTest`, with
  `-Pandroid.testInstrumentationRunnerArguments.class=<test class>` for one class.
- If a test ever has to run on the phone, copy its recordings off first (`adb exec-out run-as
  com.benwrk.jabjotjai cat files/raw/<file>` for each file, as the local store's backup does).
- Installing a build with `adb install -r` keeps the app's data; that is how builds reach the phone.
