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
and three times on 2026-11-30 (Evidence, below).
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

## Evidence

Added 2026-12-01: the investigation this decision rests on, kept until then as a memory and
briefly as an observation, moved here so it sits with the decision it led to.
### What happened

On 2026-11-27 the CI run for tag `v0.2.0` (run 46004980566, attempt 1) failed in 27 seconds,
while `settings.gradle.kts` was being evaluated. Later the same day it happened three times in a
row: master run 46035021402 at 16:36:21Z and its rerun at 16:38:05Z, then the `v0.5.0` tag run
46036187683. A master run between them, 46035565533 at 16:40:18Z, passed. Each failure was:

```
Plugin [id: 'org.gradle.toolchains.foojay-resolver-convention', version: '1.0.0'] was not found
in any of the following sources: ... Plugin Repositories (could not resolve plugin artifact ...)
Searched in the following repositories: Google, MavenRepo, Gradle Central Plugin Repository
```

### Ruled out

- **The code.** The master run for the same commit (46004973434) started nine seconds earlier and
  passed.
- **A plugin missing from the repositories.** Both the marker POM and the plugin's POM returned
  200 from `plugins.gradle.org` a few minutes later.
- **A recorded outage.** Gradle's status page listed no incident for that day
  (`status.gradle.com/api/v2/incidents.json`, read 2026-11-27).

### What the evidence shows

- **Gradle prints the same message for a network failure as for a missing plugin.** The message
  stays the same with `--stacktrace` and with `--info`. Only `--debug` shows the real error
  (`Could not GET … Connection refused`), along with retries after 1 s and 2 s. This was
  reproduced locally (Gradle 9.9.2) by sending all traffic to a dead proxy from an empty Gradle
  user home. A control run without the proxy got past plugin resolution.
- **On a repository error Gradle stops at that repository.** In the reproduction it never
  contacted `plugins.gradle.org`; it failed on Maven Central, which `pluginManagement` lists
  first and which returns 404 for this plugin. So the failing repository in CI could have been
  Maven Central or the Plugin Portal.
- **Both runs started with an empty Gradle cache.** setup-gradle's `basic` provider keys its
  cache on a hash of the build files and has no fallback keys, so the version bump in
  `app/build.gradle.kts` made both runs download everything at once. The rerun (attempt 2) got
  an exact hit on the cache the master run had saved, and needed no plugin download at all. Its
  success says nothing about whether the repositories had recovered.

### Why reruns kept failing

- **setup-gradle saves its cache even when the build fails.** Run 46035021402's first attempt
  started with no cache entry for its build files, failed on the plugin, and saved key
  `setup-java-Linux-x64-gradle-1e8d8f15…`. That entry was 129 MiB, where a complete one was
  about 596 MiB: little more than the Gradle distribution.
- **An entry is never replaced.** setup-gradle's docs say "once a cache entry is written for a
  key, it cannot be overwritten" (v6.4.1). The key is a hash of the build files, so every later
  run with the same build files restored the incomplete entry, and its own save was refused
  with "already exists". The rerun, the passing master run and the tag run all restored it.
- So every one of those runs downloaded everything again, and the flaky download had another
  chance to fail each time. A complete cache would have needed almost no network.

### Maven Central rate limiting, seen on 2026-11-30

The master run for the commit that set the version to 0.9.0 (run 46449734353, attempt 1) failed
the same way, again with an empty cache after the version bump. Its "Record what the repositories
answer" step showed Maven Central answering the plugin's marker with **429** in 0.03 s while the
Plugin Portal answered 200, and the `--debug` attempt gave "Received status code 429 from server:
Too Many Requests". It saved a 129 MiB cache entry, which was deleted before the rerun.

Two more runs the same day failed on their first attempt with the same 429 and passed when rerun:
46460694001 at 16:20 UTC and 46472896548 at 17:24 UTC. Added 2026-12-01 from the runs' logs,
where this section had named only the first.

Sonatype says a 429 "means the aggregate traffic Maven Central sees from your organization,
network, provider, platform, toolchain, or shared egress path has crossed a consumption
threshold". It adds that "Rate limit blocks are temporary", and names "Hosted CI systems" among
the shared egress paths (central.sonatype.org/faq/429-error and
central.sonatype.org/faq/429-shared-egress, both read 2026-11-27). The failures of 2026-11-27
recorded no status code, so whether they were the same is not known.

## If it happens again

Since this decision (2026-12-01) CI caches Gradle's downloads with `actions/cache`: a run whose
build files changed restores the newest entry instead of starting empty, and a failed run saves
nothing. A run now starts empty only when no entry exists, such as after a week without a run,
when GitHub evicts them. The version, set in `app/version.txt`, is not in the key at all.

- Read the failed run's "Record what the repositories answer" step. Since commit `c0b7338`, CI
  prints each repository's HTTP status to the runner and the failing request from a `--debug`
  attempt whenever the build step fails. A 429 there confirms rate limiting.
- Re-run later rather than at once: Sonatype says more retries "usually make the problem worse"
  (central.sonatype.org/faq/429-error, read 2026-11-27).
  A failed run leaves no entry behind, so there is nothing to delete first.
- Keep a `--debug` log out of uploaded artifacts. The job log showed the signing passwords as
  `***`, but nothing checked that an artifact gets the same treatment.
