---
number: 0104
title: 'The build names its commit from git as it runs, counts untracked files as changes, and fails rather than leave a checkout unnamed'
status: Accepted
component: app
area: tooling
date: 2026-12-09
---

# 0104 — The build names its commit from git as it runs, counts untracked files as changes, and fails rather than leave a checkout unnamed

Amends: `0079`

## Context

Decision `0079` has each segment's header name the build that wrote it, in a field `build` beside
`app`: `commit`, the commit the build was made from, and `uncommitted_changes`, true when the tree had
changes not committed, both taken from git when the app is built; a build made outside a git checkout
leaves `build` out. It leaves open what counts as a change, how a build tells that it is outside a
checkout, and how the build reads git.

The app is built by Gradle with the configuration cache on (`gradle.properties`). A value read at
configuration time is a configuration input: "The external process will be executed for every build
to determine if the Configuration Cache is `UP-TO-DATE`", and when its value changes "the cache is
invalidated" (docs.gradle.org/current/userguide/configuration_cache_requirements.html, Gradle 9.9.3,
read 2026-12-09). A `ValueSource`'s `obtain()` "is only called if the provider value is requested"
(its javadoc, read 2026-12-09).

`git describe --dirty`, the usual way to mark a build, appends `-dirty` "if the working tree has local
modification" (git-scm.com/docs/git-describe, read 2026-12-09), which does not say whether a file git
does not track is one. In a repository made to find out, with git 2.49.0 on 2026-12-09, a new file not
yet added left `git describe --dirty` and the exit status of `git diff --quiet HEAD` as on a clean
tree, while `git status --porcelain` listed it (`?? b.txt`); a changed tracked file gave `-dirty`.

On Windows, git opens a long path only with `core.longpaths` set: "Enable long path (> 260) support
for builtin commands in Git for Windows. This is disabled by default" (git-config as git
2.49.0.vfs.0.3 for Windows installs it, read 2026-12-09). A clone of this repository made with the
setting given on git's command line, so not kept in the clone's own configuration, at a root 131
characters deep, had nine decision files whose paths came to 260 to 276 characters there, and `git
status --porcelain` listed each as modified, `git diff` saying "Filename too long"; with `-c
core.longpaths=true` it listed nothing (2026-12-09). The clone had written its index in the same
second as the files, and git reads a file whose time is not older than the index's to tell whether
it changed ("Racy Git" in git's `technical/racy-git.adoc`): once a status with the setting had
written the index again, a second later, the status without it listed nothing too. So without the
setting such a clone builds as having changes while it has none.

## Decision

- **Untracked files count as changes.** `uncommitted_changes` is true when `git status --porcelain
  --untracked-files=normal` lists anything: a file changed, staged, deleted, or new and not ignored.
  A new source file not yet added changes what is built as much as an edit does. Ignored files, the
  build's own outputs and `local.properties` among them, do not count. Git is run with
  `core.longpaths` set, so a checkout at a deep path on Windows is not taken for one with changes.
  Git on Linux does not know the setting, which `git help --config` of git 2.34.1 does not list, and
  answered with it as without it (probed 2026-12-09).
- **A tree is a checkout when `.git` is at the root of the project**, a directory, or a file in a
  worktree. Without one, as in a source archive, git is not run and the header leaves `build` out.
  With one, git must answer: if it cannot run or fails, the build fails, rather than write segments
  whose headers look like a build made outside a checkout.
- **Git is read by a `ValueSource` that only the `BuildConfig` generation asks for**, so the commit
  and the state of the tree are read each time the app is built, while the configuration cache
  stays reusable across commits. The `BuildConfig` class carries them into the app as `COMMIT`, empty
  outside a checkout, and `UNCOMMITTED_CHANGES`. With Gradle 9.9.3 and AGP 9.5.3 on 2026-12-09, a
  build of `generateDebugBuildConfig` run again after a commit said "Reusing configuration cache"
  and wrote the new commit into `BuildConfig`.
- **A Gradle task checks the reading against repositories it makes for the purpose**, clean, with a
  file changed, with a new file, with an ignored one, with a path longer than 260 characters, and
  outside a checkout, before the unit tests run: a mistake there would name every build wrongly
  without anything else failing.

## Rejected

**`git describe --dirty`, or `git diff --quiet HEAD`.** Neither sees a new file not yet added, so a
build of a tree with one would pass for the commit's own.

**Shorter names for the files with long paths.** However short its names, a tree at a deep enough
root passes 260 characters.

**Leaving `build` out whenever git fails.** A checkout whose git failed, such as one a CI runner
does not own, would write segments that read as built outside any checkout: a failure taken for the
absence of a value.

**Reading git while the build is configured**, as `providers.exec(...).get()` in the build script.
It works, but every commit, and every first change to a clean tree, would discard the configuration
cache.

**A plugin of the project's own in `buildSrc`**, with the reading in it and its tests in JUnit. The
conventional home, but it brings the Kotlin DSL plugin and its downloads into every build, and its
tests would not run with the app's unless wired in, for one class of a few lines.

## Consequences

- A build in a tree with any file not committed and not ignored says so, including one an editor
  or a tool left behind, until it is committed, removed or ignored.
- Building the app needs git wherever `.git` is, which every developer and CI already have.
