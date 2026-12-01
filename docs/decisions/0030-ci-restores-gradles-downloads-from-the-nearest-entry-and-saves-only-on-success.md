---
number: 0030
title: "CI restores Gradle's downloads from the nearest cache entry, and saves only after a master run succeeds"
status: Accepted
component: repo
area: tooling
date: 2026-12-01
---

# 0030 — CI restores Gradle's downloads from the nearest cache entry, and saves only after a master run succeeds

Amends: `0011`
Corrected by: `0031`

Corrected 2026-12-01: Maven Central's 429 was not seen on 2026-11-27. The four runs that failed
with "plugin was not found" that day logged no status code, as the step that records each
repository's answer was not there yet. It was seen three times on 2026-11-30, in runs 46449734353,
46460694001 and 46472896548, each on its first attempt (their logs, read 2026-12-01).

## Context

Decision `0011` cached Gradle's downloads with setup-gradle's `basic` provider. Its key is a hash of
the build files, and "Basic Caching does not use restore keys. If no exact cache key match is
found, the cache starts empty" (setup-gradle docs at v6.4.1, "Basic Caching", read 2026-12-01).
So every change to a build file, such as setting the version or a Gradle update, started a run
with nothing cached, downloading everything at once.

Such runs failed at the first request: Maven Central answered 429, rate limiting, on 2026-11-27
and three times on 2026-11-30 (`docs/observations/ci-plugin-not-found-was-a-failed-download.md`).
Each failed run then saved its half-filled cache, about 129 MiB where a complete one is about
590 MiB, and every rerun restored that entry instead of a complete one until it was deleted by
hand.

Sonatype says of 429s that "In most cases, the right answer is not to retry harder" and that
"More retries usually make the problem worse"; it recommends "caching artifacts, consolidating
requests through a repository manager", and repeated overconsumption can extend a block "up to a
maximum of 30 days" (central.sonatype.org/faq/429-error and /faq/429-shared-egress, read
2026-12-01).

## Decision

- **GitHub's `actions/cache` caches `~/.gradle/caches` and `~/.gradle/wrapper`**, through its
  separate restore and save actions (v6.1.0, pinned to its commit). setup-gradle stays, with its
  caching disabled, to check the wrapper jar against Gradle's checksums.
- **Every run restores the nearest entry**: the one for its build files, or else, through
  `restore-keys`, the newest one saved. A run whose build files changed then downloads only what
  changed. The prefix of setup-gradle's own entries is a further fallback, so the first run after
  the switch starts warm.
- **Only a master run saves, after every step before it succeeded**, with Gradle's daemon stopped
  first, and only when no entry exists for its build files. A failed run saves nothing.
- **No automatic retry.**

## Rejected

**setup-gradle's `basic` provider, as before.** No restore keys, so every build-file change is a
cold start, and it saved what a failed run had downloaded.

**setup-gradle's default, enhanced provider**, which has restore keys: a commercial library under
its own licence terms, rejected in `0011`.

**Retrying the build after a download failure.** Sonatype advises against it, and blocks can grow
with repeated requests. It would also retry a genuine dependency mistake, and, if not limited to
download failures, rerun a failing test until it passed.

**A mirror of Maven Central.** One hosted by Google answered requests on 2026-12-01, but no
official page documenting it was found, so its trust and availability are not established.

**A repository manager** to proxy the downloads: it needs a server this project does not have.

## Consequences

- A run starts empty only when no entry exists at all: before the first save, or after a week
  without a run, since "GitHub will remove any cache entries that have not been accessed in over
  7 days" (docs.github.com, "Dependency caching reference", read 2026-12-01).
- An entry restored from older build files carries what they used as well, until Gradle deletes
  a downloaded file after 30 days unused, checking "once every 24 hours" (Gradle 9.9.3 user
  manual, "Gradle Directories", read 2026-12-01). The entry grows with each change until then,
  within the 10 GB GitHub keeps per repository.
- The restore prefix for setup-gradle's entries serves only until they are evicted; it can be
  removed then.
- Whether setup-gradle still checks the wrapper with its caching disabled is to be seen in the
  first run's log.
