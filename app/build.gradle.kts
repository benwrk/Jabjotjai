plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// The app's semantic version, set in version.txt beside this file. It is kept out of this file so
// that setting it leaves CI's cache of Gradle's downloads in place: the cache is found by a hash of
// the files matching `**/*.gradle*` and a few other patterns, with no fallback to an older entry
// (setup-gradle v6.4.1 docs, "Basic Caching", read 2026-11-30). Set here, the version started every
// release's CI run from an empty cache, and on 2026-11-30 Maven Central refused the downloads with
// 429. Read through a provider, so the configuration cache sees the file as an input.
//
// Android refuses to install a lower versionCode over a higher one
// (developer.android.com/studio/publish/versioning), so versionCode is derived from the version
// rather than maintained by hand, and grows whenever the version does.
val appVersion = providers.fileContents(layout.projectDirectory.file("version.txt")).asText.get().trim()
require(Regex("""\d+\.\d+\.\d+""").matches(appVersion)) { "app/version.txt must hold MAJOR.MINOR.PATCH, not \"$appVersion\"" }
val appVersionCode = appVersion.split('.').map(String::toInt).let { (major, minor, patch) ->
    require(minor < 1000 && patch < 1000) { "minor and patch must stay below 1000: $appVersion" }
    major * 1_000_000 + minor * 1_000 + patch
}

// Every build, debug and release, is signed with the one stable key, so any build installs over
// any other. Android accepts an update only if it is signed with the installed app's certificate
// or carries a valid proof-of-rotation; otherwise the app must first be uninstalled, "which erases
// all app data from the device" (developer.android.com/google/play/app-updates, read 2026-11-27),
// every recording included. The keystore and its passwords come from Gradle properties set
// outside the repository, and the build stops if any is missing rather than falling back to the
// debug key of whichever machine it runs on. Decision 0010.
val signingProperties = listOf(
    "jabjotjaiSigningStoreFile",
    "jabjotjaiSigningStorePassword",
    "jabjotjaiSigningKeyAlias",
    "jabjotjaiSigningKeyPassword",
).associateWith { providers.gradleProperty(it).orNull.orEmpty() }
val missingSigningProperties = signingProperties.filterValues(String::isEmpty).keys
if (missingSigningProperties.isNotEmpty()) {
    throw GradleException(
        "Signing is not configured: set ${missingSigningProperties.joinToString()} in " +
            "gradle.properties in the Gradle user home (~/.gradle unless GRADLE_USER_HOME is set), " +
            "naming the project's keystore (decision 0010). An APK signed with any other key " +
            "cannot be installed over the app without uninstalling it, which deletes its recordings.",
    )
}
val signingStoreFile = file(signingProperties.getValue("jabjotjaiSigningStoreFile"))
if (!signingStoreFile.isFile) {
    throw GradleException("jabjotjaiSigningStoreFile names $signingStoreFile, which is not a file.")
}

android {
    namespace = "com.benwrk.jabjotjai"
    compileSdk {
        // 37.2, the newest stable platform in Google's SDK repository (2026-11-28). Compose 1.13
        // refuses to build against anything before 37.1. CI installs the same platform.
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.benwrk.jabjotjai"
        minSdk = 33
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersion

        // Starts the app under test with an Application that supplies a fake sensor (decision 0021).
        testInstrumentationRunner = "com.benwrk.jabjotjai.JabjotjaiTestRunner"
    }

    sourceSets {
        getByName("androidTest") {
            // The reference files the unit tests read, for the fake sensor to replay.
            assets.directories.add("src/test/resources/raw-reference")
        }
    }

    signingConfigs {
        create("stable") {
            storeFile = signingStoreFile
            storePassword = signingProperties.getValue("jabjotjaiSigningStorePassword")
            keyAlias = signingProperties.getValue("jabjotjaiSigningKeyAlias")
            keyPassword = signingProperties.getValue("jabjotjaiSigningKeyPassword")
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("stable")
        }
        release {
            signingConfig = signingConfigs.getByName("stable")
            // R8 optimizes only AndroidX and Kotlin, which Android's guide names as "stable
            // libraries that have been configured for R8 compatibility"; the app's own code and
            // Polar's SDK ship as compiled, so they need no keep rules. packageScope is
            // experimental (developer.android.com/topic/performance/app-optimization/optimize-specified-packages,
            // read 2026-12-01). The release build's mapping.txt lists only androidx, kotlin and
            // kotlinx classes, and a few platform ones they refer to (AGP 9.5.3, 2026-12-01).
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        // The Polar BLE SDK is compiled for Java 21, and Kotlin cannot inline its functions into
        // bytecode that targets an older JVM.
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
    }
    // Every warning fails the build, so the zero that lint reached on 2026-12-01 stays zero
    // (decision 0032). The checks that a newer AGP, library or target SDK exists are only
    // informational, which warningsAsErrors leaves alone: their answer changes when someone else
    // publishes a release, not when this code changes, so as warnings they would fail an unchanged
    // build. They still show in lint's report and in Android Studio.
    lint {
        warningsAsErrors = true
        informational += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable", "OldTargetApi")
    }
    testOptions {
        // Tests that need a device run on an emulator Gradle starts itself, never on a phone that
        // is plugged in, so a test run cannot touch the test phone's recordings (decision 0021).
        // Run with `./gradlew api37DebugAndroidTest`. API 37.0 with 4 KB pages is what the test
        // phone runs (`ro.build.version.sdk_full` 37.0, `getconf PAGE_SIZE` 4096, probed
        // 2026-11-28); Google publishes API 37.1 and 37.2 images only with 16 KB pages. The AOSP
        // image keeps SystemUI, which the notification tests need and an ATD image leaves out.
        // Gradle-managed devices are an incubating API, which the IDE's UnstableApiUsage reports;
        // there is no stable one to use instead.
        @Suppress("UnstableApiUsage")
        managedDevices {
            localDevices {
                create("api37") {
                    device = "Pixel 6"
                    sdkVersion = 37
                    systemImageSource = "aosp"
                    require64Bit = true
                }
            }
        }
    }
}

// Every compiler warning fails the build too, in every source set, so a newly deprecated API is
// dealt with when it appears rather than found later among others (decision 0032).
kotlin {
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

// The third-party notices each release carries, packaged into the app, which shows them, from the same
// file, so the two cannot differ (decision 0015).
abstract class NoticesAsset : DefaultTask() {
    @get:InputFile
    abstract val notices: RegularFileProperty

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @TaskAction
    fun copy() {
        notices.get().asFile.let { it.copyTo(assets.file(it.name).get().asFile, overwrite = true) }
    }
}
val thirdPartyNotices: RegularFile = rootProject.layout.projectDirectory.file("THIRD_PARTY_NOTICES.md")
val noticesAsset = tasks.register<NoticesAsset>("noticesAsset") { notices = thirdPartyNotices }
androidComponents {
    onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(noticesAsset, NoticesAsset::assets) }
}
// A unit test reads the notices (NoticePartTest), so a change to them runs the unit tests again.
tasks.withType<Test>().configureEach { inputs.file(thirdPartyNotices) }

// The app is written in Kotlin only. The format check and the compiler's warnings cover Kotlin
// alone, so a Java file fails the build until decision 0032 is revisited.
val kotlinOnly = tasks.register("kotlinOnly") {
    val javaFiles = fileTree("src") { include("**/*.java") }
    doLast {
        if (!javaFiles.isEmpty) throw GradleException("The app is written in Kotlin only (decision 0032); found ${javaFiles.files.joinToString()}")
    }
}
tasks.named("preBuild") { dependsOn(kotlinOnly) }

// Uninstalling the app deletes every recording on the device. The `uninstall` tasks do just that,
// and a `connected` test run can do it at its end, each on every device connected unless
// ANDROID_SERIAL names some (AGP 9.5.3's ConnectedDeviceProvider, read 2026-12-05). So they run only
// when it names nothing but emulators. Android Studio sets it to the devices its test run is aimed at
// (GradleConnectedAndroidTestInvoker in Android Studio's android.jar, read 2026-12-05).
//
// Given --serial, on itself or on connectedCheck, a connected test run tests the devices that names
// and ignores ANDROID_SERIAL (DeviceProviderInstrumentTestTask.run and getTargetSerials in AGP
// 9.5.3's sources, read 2026-12-08). So a build given --serial is refused whatever it names; with
// AGP 9.5.3 such a run fails before any test anyway (decision 0048). The option is looked for in the
// tasks the build was asked for, Gradle's record of the command line, rather than in the plugin's
// internal and deprecated task class, so it is seen whichever task it was given to.
val serialOptionGiven = gradle.startParameter.taskRequests.any { request -> request.args.any { it == "--serial" || it.startsWith("--serial=") } }
tasks.matching { it.name.startsWith("connected") || it.name.startsWith("uninstall") }.configureEach {
    val task = name
    val serials = providers.environmentVariable("ANDROID_SERIAL").orElse("")
    // Copied, so that the action, which the configuration cache stores, holds a Boolean rather
    // than a reference to this script.
    val serialGiven = serialOptionGiven
    doFirst {
        if (serialGiven) {
            throw GradleException(
                "$task can uninstall the app, which deletes its recordings, so it runs only on the emulators ANDROID_SERIAL names, " +
                    "and --serial would have it ignore ANDROID_SERIAL. Leave out --serial and set ANDROID_SERIAL to an emulator, " +
                    "such as emulator-5554, or for the tests run api37DebugAndroidTest.",
            )
        }
        if (!serials.get().split(',').all { it.startsWith("emulator-") }) {
            throw GradleException(
                "$task can uninstall the app, which deletes its recordings, so it runs only on emulators. " +
                    "For the tests run api37DebugAndroidTest, or set ANDROID_SERIAL to an emulator, such as emulator-5554.",
            )
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.polar.ble.sdk)
    // Raises libraries Polar's SDK brings in past the advisories against the versions it asks for,
    // without adding any it does not use (decision 0036).
    constraints {
        implementation(libs.gson)
        implementation(libs.okio)
        implementation(libs.commons.io)
        implementation(libs.protobuf.javalite)
    }
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Declared again, though the IDE calls it a duplicate: the test APK's classpath does not take
    // the platform from `implementation`, and without this line ui-test-junit4, which names no
    // version of its own, failed to resolve (debugAndroidTestRuntimeClasspath, AGP 9.5.3, 2026-11-30).
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
