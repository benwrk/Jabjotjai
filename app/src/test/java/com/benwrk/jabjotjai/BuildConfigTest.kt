package com.benwrk.jabjotjai

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * The build that each segment's header names comes from `BuildConfig`, which the build writes from git
 * as it generates the class, in the same run as these tests (`app/build.gradle.kts`, decision `0104`).
 * These compare what it wrote with git's own answer for the tree as it is when they run, asked as the
 * build asks it; which states of a tree count as changes is checked by the build's `gitTreeCheck` task.
 */
class BuildConfigTest {

    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }

    @Before
    fun aCheckout() {
        assumeTrue("$root is not a git checkout, so the build names no commit", File(root, ".git").exists())
    }

    @Test
    fun theCommitTheBuildNamesIsTheOneGitSaysTheTreeIsAt() {
        assertEquals(git("rev-parse", "HEAD").trim(), BuildConfig.COMMIT)
    }

    @Test
    fun theBuildSaysTheTreeHadChangesExactlyWhenGitListsSome() {
        val changes = git("--no-optional-locks", "status", "--porcelain", "--untracked-files=normal")
        assertEquals("git status listed \"$changes\"", changes.isNotEmpty(), BuildConfig.UNCOMMITTED_CHANGES)
    }

    /**
     * What git printed to its standard output, run as the build runs it (`GitTree` in `app/build.gradle.kts`);
     * its errors go to the test's own.
     */
    private fun git(vararg arguments: String): String {
        val command = listOf("git", "-c", "core.longpaths=true") + arguments
        val git = ProcessBuilder(command).directory(root).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val output = git.inputStream.bufferedReader().readText()
        assertEquals("git ${arguments.joinToString(" ")} printed \"$output\"", 0, git.waitFor())
        return output
    }
}
