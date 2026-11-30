---
number: 0036
title: "The libraries under Polar's SDK are raised past their advisories, and downloads are not checksummed"
status: Accepted
component: app
area: tooling
date: 2026-12-01
---

# 0036 — The libraries under Polar's SDK are raised past their advisories, and downloads are not checksummed

## Context

The Polar BLE SDK 9.0.0 brings into the release build gson 2.8.5, okhttp 3.14.9, okio 1.17.2,
commons-io 2.11.0 and protobuf-javalite 3.20.0 (`gradlew :app:dependencies --configuration
releaseRuntimeClasspath`, 2026-12-01). OSV lists advisories against each (api.osv.dev, queried
2026-12-01):

| Library | Advisories | First fixed |
| --- | --- | --- |
| gson 2.8.5 | GHSA-4jrv-ppp4-jm57 (CVE-2022-25647) | 2.8.9 |
| okhttp 3.14.9 | GHSA-3cqm-mf7h-prrj (CVE-2021-0341), "can accept the wrong certificate" | 4.9.2 |
| okio 1.17.2 | GHSA-w33c-445m-f8w7 (CVE-2023-3635) | 1.17.6 |
| commons-io 2.11.0 | GHSA-78wr-2p64-hpwj (CVE-2024-47554) | 2.14.0 |
| protobuf-javalite 3.20.0 | GHSA-h4h5-3hr4-j3g2, GHSA-4gg5-vx3j-xwc7, GHSA-g5ww-5jh7-63cx, GHSA-735f-pc8j-v9w8 | 3.25.5 covers all four |

The backlog also asked for Gradle's dependency verification: a checksum, kept in the tree, for
every artifact the build downloads.

## Decision

- **Four libraries are raised to the first version that fixes them**: gson 2.8.9, okio 1.17.6,
  commons-io 2.14.0 and protobuf-javalite 3.25.5, each within the major version the SDK asks for.
  They are dependency constraints in `app/build.gradle.kts`, which change the version resolved
  without adding a library the SDK does not use. The release classpath resolves them
  (2026-12-01).
- **okhttp stays at 3.14.9.** Its advisory concerns TLS connections, and the app cannot open
  one: the release build's merged manifest requests no INTERNET permission (2026-12-01). The fix
  is in 4.9.2, a major version the SDK was not built against.
- **The raised libraries are not yet seen working with the strap.** No test runs the SDK against
  a sensor, so until a recording on the test phone, on a build that has them, shows all three
  streams, they are unproven. The backlog holds that check.
- **Downloads are not checksummed.** Dependency verification was built and tested: a build with
  one checksum altered failed, naming `activity-1.13.0.aar`, and passed once it was restored
  (2026-12-01). It was turned down for its upkeep:
  - Every update of a library, a plugin or the Android Gradle plugin fails until the file is
    regenerated. The file's old entries are then deleted by hand, since Gradle "cannot
    automatically determine that an entry is outdated" (Gradle 9.9.3's
    `securing_dependencies.adoc`, read 2026-12-01).
  - aapt2 is published once per operating system, and Gradle records only the one it ran on, so
    the others would be added by hand on every Android Gradle plugin update.
  - Android Studio's sync fails on anything it fetches that the file does not list.
  - Google's sample app Now in Android does not use it. Signal-Android does, as a security
    product with a team to keep it (`gradle/verification-metadata.xml` in each, 2026-12-01).

  The one artifact built on demand, Polar's SDK from JitPack, is already confined to its group by
  an exclusive repository. Revisit this if the app gains network access, or the build another
  repository that builds on demand.

## Rejected

**okhttp 4.9.2 or later under the SDK.** It would fix an advisory the app cannot reach, at the
cost of a major version the SDK was not built against.

**The newest version of each raised library.** The first fixed version is the smallest step from
what the SDK was built against.

**Keeping dependency verification.** See above.
