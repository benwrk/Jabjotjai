# In CI, "plugin was not found" can be a failed download, not a missing plugin

Gradle prints the same "Plugin [id: ...] was not found in any of the following sources" for a
network failure as for a plugin that does not exist, and keeps it with `--stacktrace` and `--info`;
only `--debug` shows the request that failed. In this project's CI it was Maven Central refusing
with 429, rate limiting, on runs that started with an empty Gradle cache, and a failed run's
incomplete cache kept it coming back until decision `0030`. The investigation, with its run
numbers and what was ruled out, is `docs/observations/ci-plugin-not-found-was-a-failed-download.md`.

## If it happens again

Since decision `0030` (2026-12-01) CI caches Gradle's downloads with `actions/cache`: a run whose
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
