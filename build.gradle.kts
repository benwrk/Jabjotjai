// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    // Gives this project a `check` task, which Spotless adds its check to, so `./gradlew build`
    // checks the Kotlin's formatting as part of building it.
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.spotless)
}

// Kotlin is formatted by ktlint, with its settings in .editorconfig (decision 0032). `./gradlew
// spotlessApply` formats; `spotlessCheck`, part of `check` and so of `build`, fails on Kotlin that
// is not formatted.
spotless {
    // Line endings are git's to set, from .gitattributes and core.autocrlf, so a file written with
    // either is formatted alike.
    lineEndings = com.diffplug.spotless.LineEnding.PRESERVE
    kotlin {
        target("app/src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}
