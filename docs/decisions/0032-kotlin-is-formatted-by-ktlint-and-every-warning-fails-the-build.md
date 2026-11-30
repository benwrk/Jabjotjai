---
number: 0032
title: "Kotlin is formatted by ktlint, and every warning fails the build"
status: Accepted
component: repo
area: tooling
date: 2026-12-01
---

# 0032 — Kotlin is formatted by ktlint, and every warning fails the build

## Context

Android Studio formats Kotlin when asked (Code > Reformat Code), to the Kotlin coding conventions
that `kotlin.code.style=official` in `gradle.properties` selects, but nothing checked that code
was formatted, so CI could not tell formatted code from unformatted. Warnings from lint and the
Kotlin compiler did not fail the build, so they accumulated until a clean-up brought lint to none
on 2026-12-01.

Android has no formatter check bundled with its tools, as some web frameworks bundle one. Google's
sample app Now in Android runs ktlint through the Spotless Gradle plugin, with ktlint's settings
in `.editorconfig`, and turns off ktlint's `class-signature` and `function-signature` rules among
others (github.com/android/nowinandroid, `.editorconfig` and `build-logic/.../Spotless.kt`, read
2026-12-01 at its commit of 2026-10-20).

## Decision

- **ktlint formats Kotlin, run by Spotless**, as in Now in Android. `./gradlew spotlessApply`
  formats; `spotlessCheck` fails on Kotlin that is not formatted. The root project applies
  Gradle's `base` plugin, so the check is part of `check` and of `./gradlew build`, which CI runs.
- **Its settings are in `.editorconfig`**: 4-space indent and lines of up to 160 characters, which
  Android Studio reads too, and ktlint's `intellij_idea` style with three rules off. With
  `class-signature`, `function-signature` and `blank-line-between-when-conditions` on, ktlint
  joined every signature that fits on a line, split supertypes and added blank lines between
  `when` branches. Android Studio's formatter leaves all three as written, so 60 files would have
  changed for nothing it asks for. Composable functions are exempt from ktlint's lower-case
  function names.
- **What Android Studio's formatter writes, ktlint accepts.** On 2026-12-01 Android Studio's own
  formatter (`bin/format.bat` of build 262.10968.63.2622.17032966, with the project's code style)
  was run over ktlint's output. ktlint then rejected two spots, which were rewritten into a form
  both accept. The formatter's check-only mode then passed 144 of the 145 Kotlin files. It
  flagged `app/build.gradle.kts`, although formatting that file changed no byte; mechanism
  unconfirmed.
- **A pre-commit hook** in `.githooks` runs `spotlessCheck` when a commit holds Kotlin, so a
  formatting failure shows before CI's.
- **Every warning fails the build**: the Kotlin compiler's `allWarningsAsErrors` and lint's
  `warningsAsErrors`. Lint's checks that a newer Android Gradle plugin, library or target SDK
  exists are made informational, which `warningsAsErrors` leaves alone, so they are still
  reported and do not fail the build. On 2026-12-01, with junit set back to 4.13.1, `lintDebug`
  passed and reported "A newer version of junit:junit than 4.13.1 is available: 4.13.2
  [NewerVersionAvailable]".
- **An update lands as its own change.** Updating the Android Gradle plugin, Kotlin, a library or
  the target SDK can deprecate what the code uses, and the deprecation then fails the build. The
  update lands with the code moved off what it deprecates, or with a suppression at the use that
  says why it stays. `warningsAsErrors` is never turned off to get an update through.
- **The app is written in Kotlin only.** The format check and the compiler's warnings cover Kotlin
  alone, so the `kotlinOnly` task fails the build on a `.java` file under `app/src`. If Java is
  ever needed, this decision is revisited, and its formatting and warnings are checked too.
- **After changing `.editorconfig`, stop the Gradle daemon** (`./gradlew --stop`). A running
  daemon kept ktlint's earlier reading of the file, here as in Spotless issue #1924 ("Spotless
  Gradle plugin doesn't respect .editorconfig changes when using daemon", open, read
  2026-12-01); a fresh daemon read it correctly. CI starts a fresh daemon on every run.

## Rejected

**ktlint's `android_studio` style.** ktlint's documentation says it "aims to be compatible with
default formatter of Android Studio" (pinterest/ktlint, `docs/rules/code-styles.md`, read
2026-12-01). With it, ktlint 1.8.0 joined class signatures and added blank lines between `when`
branches although `.editorconfig` turns those rules off, in a fresh Gradle daemon, where
`intellij_idea` with the same settings passed. Mechanism unconfirmed.

**ktlint's default style, `ktlint_official`.** Its documentation says it "in some cases formats
code in a way which is not accepted by the default code formatters in IntelliJ IDEA and Android
Studio", and advises not formatting in the editor.

**ktlint's settings in the build script**, through Spotless's `editorConfigOverride`. A running
daemon did not pick up a change to them either, so it avoided nothing, and it would put ktlint's
settings where only Spotless reads them.

**Checking Java too, with google-java-format.** The app has no Java, and google-java-format would
need the same reconciling with Android Studio's Java formatter that ktlint needed for Kotlin.
