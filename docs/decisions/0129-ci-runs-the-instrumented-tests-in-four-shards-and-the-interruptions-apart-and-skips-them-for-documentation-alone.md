---
number: 0129
title: 'CI runs the instrumented tests in four shards and the interruptions script apart, each on an emulator of its own, and skips them for a change to documentation alone'
status: Accepted
component: repo
area: tooling
date: 2026-12-10
---

# 0129 — CI runs the instrumented tests in four shards and the interruptions script apart, each on an emulator of its own, and skips them for a change to documentation alone

Amends: `0021`, `0048`, `0091`, `0115`

## Context

The emulator job sets how long every CI run takes. On master's run 48400378027 (2026-12-09) it took
18 min 45 s, and the build job beside it 5 min 25 s. Of the emulator job's 1125 s, the instrumented
tests took 747 s, `scripts/interruptions.sh` 122 s after them, the debug build 98 s while the
emulator booted beside it, installing the emulator and its image 44 s, restoring the two caches 52
s, and the step that waits for System UI's error dialog 30 s (the run's jobs and steps, from GitHub's
API, read 2026-12-10). It ran on every push and pull request, one that changed only `docs/`
included.

The question was how to make CI faster in wall-clock time while keeping everything it checks. "The
use of standard GitHub-hosted runners is free: In public repositories"
(docs.github.com/en/billing/concepts/product-billing/github-actions, read 2026-12-10), so more
runners side by side cost nothing but what setting each up takes.

What the tools offer, each read 2026-12-10:

- **The test runner splits a run into shards.** AndroidJUnitRunner takes `numShards` and
  `shardIndex`, "where numShards is an integer greater than 0 and shardIndex is an integer between
  0 (inclusive) and numShards (exclusive)", and in log-only mode (`-e log true`) it "will load and
  iterate through all test classes and methods, but will bypass actual test execution"
  (developer.android.com/reference/androidx/test/runner/AndroidJUnitRunner). Which tests go to a
  shard is not documented. In androidx.test:runner 1.7.0, the version the instrumented tests use,
  `TestRequestBuilder.ShardingFilter` keeps a test when `Math.abs(description.hashCode()) %
  numShards == shardIndex` (its bytecode); the runner's main branch now uses `Math.floorMod`
  (android/android-test, `ShardingFilter.java`). Hashing each test's `method(class)` as Java hashes a
  string put every one of the 144 tests in the shard the runner's own log-only listing did, for 4
  shards (a local emulator of CI's image). So a test keeps its shard until it or its class is
  renamed, or the number of shards changes.
- **AGP passes runner arguments from Gradle properties.** Every property named
  `android.testInstrumentationRunnerArguments.<key>` reaches the runner as `<key>`
  (`ProjectOptions.readTestRunnerArgs` and `AbstractTestDataImpl` in AGP 9.5.3's sources).
  developer.android.com's page on testing from the command line documents only `am instrument`'s
  `-e` keys (developer.android.com/studio/test/command-line). A local run of
  `connectedDebugAndroidTest` with `numShards` 4 and `shardIndex` 0 ran exactly the 31 tests the
  runner listed for that shard, of 144.
- **GitHub Actions.** A job's `strategy.matrix` runs it once for each value; `fail-fast` "defaults to
  `true`", when "GitHub will cancel all in-progress and queued jobs in the matrix if any job in the
  matrix fails" (docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax). "If a
  job fails or is skipped, all jobs that need it are skipped" unless their `if` says otherwise (the
  same page), and "A job that is skipped will report its status as "Success". It will not prevent a
  pull request from merging, even if it is a required check"
  (docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-jobs-with-conditions).
  No page says in words that a job needing a job with a matrix waits for every part of it; the
  shared-matrix example has one need another (docs.github.com/actions/using-jobs/using-a-matrix-for-your-jobs).
  A path filter, `on.<push|pull_request>.paths-ignore` on the same page, belongs to the workflow's
  trigger, so it skips every job or none. Master has no
  branch protection and no rulesets (GitHub's API, `branches/master` and `rules/branches/master`).

How the tests' time falls by the runner's hashing, from the durations of two runs (Evidence): with 3
shards the longest holds about half of it, with 4 about a third, and more shards barely shorten the
longest, which a few long tests set.

## Decision

It is in `.github/workflows/ci.yml`.

- **The emulator job runs in five parts side by side**, a matrix on `part`, each on an emulator of
  its own set up as the one job's was: KVM, the cached emulator and image, the same AVD, the boot
  wait and the step that closes error dialogs. Every part runs to its end when another fails
  (`fail-fast: false`) and keeps a failed run's reports as `emulator-reports-<part>`.
- **Four parts run the instrumented tests, a shard each**: `tests-K-of-4` runs
  `connectedDebugAndroidTest` with `numShards` 4 and `shardIndex` K - 1. Each builds its own debug
  and test APKs while its emulator boots, as before. Each part checks that its place in the matrix,
  `strategy.job-index`, is the one its name gives, `tests-K-of-4` the Kth and the script's part the
  last, of as many as the shards and that part, so every shard is run by exactly one part: a shard
  listed twice and another left out fails. GitHub's docs give the index as the job's "in the matrix"
  without saying it follows the order the values are listed in; if it did not, every run would
  fail there rather than pass with a shard unrun.
- **Each of them proves it ran its share.** After its tests it lists, with the runner in log-only
  mode on its own emulator, the whole suite and each of the four shards. Its check, besides the
  skips and failures checked before, fails unless every listing ran to its end with as many tests as
  the runner counted, the shards hold every test of the suite once, and the tests in its own results
  are exactly its shard's. Since every part checks this and the release job needs them all, the
  shards that passed ran the whole suite between them, each test once; a shard that ran nothing, or
  its arguments lost, fails the run.
- **A fifth part runs `scripts/interruptions.sh`**, on an emulator the instrumented tests have not
  run on, on the build job's release APK as decision `0115` has it. It compiles the unit tests the
  script's Gradle runs while its emulator boots, and checks that `InterruptedRecordingFilesTest` ran
  and was not skipped.
- **Caches.** The parts that run the tests share the emulator job's entry of Gradle's downloads, and
  only the first shard's part saves it, under the rules of decision `0030`. The script's part
  restores the build job's entry, which holds everything the script's unit test needs, and saves
  none. Only the first shard's part saves the emulator and its image.
- **A `changes` job decides whether the emulator job runs.** A version tag always runs it. A push to
  master or a pull request skips it when every file it changes is documentation: anything under
  `docs/`, or a Markdown file outside `app/` but `THIRD_PARTY_NOTICES.md`, which the app shows. It
  compares a push with the commit master was at before it and a pull request's merge commit with
  the commit it is to be merged into, lists a rename as a deletion and an addition, and runs the job
  whenever it cannot tell: no such commit, another event, or nothing changed. The build job runs
  for every change: a unit test reads the notices, and its check of them reads `docs/licenses`.
- **The release job still needs the build and emulator jobs**, so a tag's draft waits for every
  part, and the emulator job is never skipped for a tag.

## Rejected

**Three shards**, as the change was first proposed. By the runner's hashing the longest of three
holds 49 to 51% of the tests' time in both runs under Evidence, where the longest of four holds 30
to 34%: about 2 minutes longer on CI, to save a runner, which costs nothing.

**Five or more shards.** The longest barely shrinks (27 to 31% with five, 26 to 28% with six), since
a few long tests set it, while each part sets up an emulator and restores its caches.

**Shards chosen by class**, such as `-e class` for the heaviest and `-e notClass` for the rest. It
would balance the present tests better, but each new or renamed class would have to be placed by
hand, where the runner's hashing needs nothing.

**The script in one shard's part, after its tests**, as it ran after all of them before. That part
would end the script's two minutes after the others. In a part of its own the script starts as soon
as the build job hands on the release APK, and reports whatever the tests do, as before.

**A job of its own that checks the shards together**, needing them all and reading their results as
artifacts. Its start would come after the slowest part, on every run's longest path, and a re-run of
one failed part would leave it reading artifacts across attempts. Each part proves its own share
instead, from the runner's lists.

**Taking the debug and test APKs from the build job**, which decision `0115` turned down for the
emulator job. The build job builds them with the same configuration but the key: on master and tags
the stable key signs them, where the emulator job signs with a key made for its run. That alone
would not stop it: both APKs would come from one build, signed alike, and taking them would not put
the stable key in the emulator job (`0059`). Left all the same, for three reasons. The tests run
through Gradle's `connectedDebugAndroidTest`, which builds what it installs and writes the results
the checks read, so taking the APKs means running the tests with `am instrument` and writing the
results by hand. The build costs no wall-clock time: it ends in 98 s beside a boot of 74 to 98 s
(decision `0115`). And the build job makes them only within `./gradlew build`, after lint and the
unit tests.

**A path filter on the workflow's trigger** (`paths-ignore`), which would skip the build job too,
whose unit tests read `THIRD_PARTY_NOTICES.md`. **A third-party action** such as
`dorny/paths-filter`: a dependency for what one `git diff` does.

**Counting more as documentation**, such as `.claude/` or `.githooks/`. They are not documentation,
and what changes how the project is built or checked runs everything.

## Consequences

- **Expected time.** A part that runs tests should take its 245 s of setup, as the one job did
  before its tests, then its shard's share of the 747 s, about a third, and 10 to 20 s of listings:
  about 8.5 to 9 minutes. The script's part should end about 2 minutes after the build job hands on
  the release APK, which it did 287 to 502 s after the run began in the runs decision `0115` read:
  about 7 to 10.5 minutes, the slowest part only when the build job is slow. With the `changes` job
  before them, whose length is not measured, a run should take about 9 to 10.5 minutes where it
  took 18 min 45 s: 8 to 10 minutes saved on a run that changes code, and about 13 on one that
  changes only documentation, which ends with the build job. Not yet run on GitHub.
- The `changes` job starts the emulator job later by its own run, a checkout and a `git diff`.
- A run uses seven runners rather than two, and each emulator part restores the emulator's cache and
  an entry of Gradle's downloads.
- A test that relied on running after another on the same emulator may now fail in its shard. The
  four shards passed on a local emulator of CI's image, but one after another on one emulator booted
  once, each leaving the app and its test APK installed for the next (Evidence), not as CI runs
  them, each on a fresh emulator. The first run on GitHub is the real check.
- The script now runs on a fresh emulator with nothing run on it before, where it used to follow the
  instrumented tests on theirs, with the test APK installed and its task's card in recent apps. It
  finds Clear all past such cards and should need none, but it has not yet run so, locally or on
  GitHub; its first run there is the check.
- A push or pull request that changes only documentation no longer restores the emulator job's
  caches, the emulator and its image and the test parts' entry of Gradle's downloads, and GitHub
  removes an entry not accessed in over 7 days (decision `0030`). So the first run that changes code
  after more than a week of documentation alone starts without them: all five parts download the
  emulator and its image afresh, which took 10 min 15 s in run 48088329223 (decision `0048`), and
  the four test parts each download from Maven Central what the instrumented tests need beyond the
  build job's entry, which they fall back to, at once, which is how runs met its 429 (decisions
  `0030`, `0031`). Left until it is seen; a run that fails so is re-run later, as `0030` says.
- After a docs-only push to master the newest commit has no emulator run of its own, so master's
  newest run reads green while a failure of the emulator job on the change before it stands on that
  run. A version tag always runs the job, so no release is drafted past it.
- Should master gain branch protection, its required checks would be the build job and each part,
  `emulator (tests-1-of-4)` and so on. GitHub's page on conditions says nothing of the check a job
  with a matrix reports when its `if` skips it, so that is to be seen before one is required.
- That the release job waits for every part is to be seen on the first tag after this.
- Decisions `0021`, `0048`, `0091` and `0115` gain `Amended by: 0129`. `0021` and `0048` ran the
  instrumented tests on every push and pull request and the script on the emulator the tests ran
  on; `0091` and `0115` had the emulator job run beside the build job on every push and pull
  request.

## Evidence

The share of the instrumented tests' time each shard holds, by the runner's hashing modelled as
above, which agreed with the runner's own listing for all 144 tests:

| Shards | Run 48166189159, 119 tests, 493 s, CI | Local run, 144 tests, 487 s |
| ------ | -------------------------------------- | --------------------------- |
| 3      | 23%, 27%, 51%                          | 30%, 21%, 49%               |
| 4      | 19%, 20%, 26%, 34%                     | 11%, 29%, 30%, 30%          |
| 5      | 27% at most                            | 31% at most                 |
| 6      | 26% at most                            | 28% at most                 |

Run 48166189159 (2026-12-08) is the latest CI run at hand, from the reports a failed run keeps, whose
tests did not wait out System UI's error dialog (`.github/workflows/ci.yml` names the runs that did,
above the step that closes one). One of
its 119 tests failed, in under 2 s. Its JUnit results give each test's time. The
local run, on 2026-12-10, used an API 36 `default` x86_64 emulator, revision 2 as CI's, made with
CI's cores, memory and data partition, on Windows, with error dialogs hidden. It ran the four shards
through `connectedDebugAndroidTest` with `ANDROID_SERIAL` naming it, one after another on that one
emulator, booted once, each run leaving the app and its test APK installed for the next, as
`gradle.properties` has a connected run do: each passed, the four Gradle runs taking 67, 152, 163
and 158 s for 31, 40, 34 and 39 tests, with ReadmeScreenshots, StrapStallTest and the Live Update
test the only skips. The log-only listing of the suite took about 2 s, and the listing step, both
installs included, 9 s. `scripts/interruptions.sh` was not run.

The new steps' scripts, as the workflow has them, were run under `bash --noprofile --norc -eo
pipefail` on 2026-12-10:

- The `changes` job's on a repository made for it, in 23 cases: documentation alone skipped the
  emulator job, including a file with a space or a non-ASCII letter in its name; code, a Markdown
  file under `app/`, the notices, the workflow, a rename out of `app/`, a commit not found, an empty
  change, another event and a tag ran it. With `--no-renames` removed, the rename skipped it; with
  `app/` taken out of its first pattern, a Markdown file under `app/` did.
- The first step for every part of 11 matrices, each part given its place as `strategy.job-index`:
  the workflow's matrix, and one of three shards, passed; a shard listed twice with another left
  out, shards out of order, the script's part not last, a shard missing or one too many, no
  script's part, counts that disagree, a shard 0 and a misspelt part each failed in at least one
  part. Without the check of the place, a shard listed twice and shards out of order passed.
- The listing step against a stand-in `adb` answering with the local emulator's output, and on that
  emulator itself; it failed when no instrumentation, two, or a failing `pm` or `am` answered.
- The check on the local run's results and listings, passing for each shard; and failing for a
  shard given another's results, no results, a listing missing, cut short, missing a test, or equal
  to another's, and a failed test, as for the script's part with its test skipped or missing. With
  the comparison of what ran against the shard removed, the shard given another's results passed;
  with the check that the shards split the suite removed, the listing missing a test did.
- `actionlint` 1.7.12 with ShellCheck 0.12.0 found nothing in the new steps; its six findings are in
  steps as they were.
- On GitHub (read 2026-12-10): master run 48424045936, the first, passed all five parts, each on a
  fresh emulator, the test parts in 5 min 6 s to 7 min 29 s and the script's in 7 min 39 s, every
  shard's check finding its share of the suite and nothing else; tag `v0.13.0`'s run 48483192281
  passed all five and its release job ran only after the last of them; and master run 48485939447,
  for a change to the README and its screenshots alone, ran the build and `changes` jobs and skipped
  the emulator and release jobs.
