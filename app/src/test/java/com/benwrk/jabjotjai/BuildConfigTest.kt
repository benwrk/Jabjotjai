package com.benwrk.jabjotjai

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The build that each segment's header names comes from `BuildConfig`, which the build writes from git
 * as it generates the class, in the same run as these tests (`app/build.gradle.kts`, decision `0104`).
 * How the build tells a tree with changes from one without is checked by its `gitTreeCheck` task.
 */
class BuildConfigTest {

    @Test
    fun theCommitTheBuildNamesIsTheOneGitSaysTheTreeIsAt() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }
        assumeTrue("$root is not a git checkout, so the build names no commit", File(root, ".git").exists())
        val git = ProcessBuilder("git", "rev-parse", "HEAD").directory(root).redirectErrorStream(true).start()
        val head = git.inputStream.bufferedReader().readText().trim()
        assertEquals(head, 0, git.waitFor())
        assertEquals(head, BuildConfig.COMMIT)
    }
}
