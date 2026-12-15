package jp.unaguna.massgit

import jp.unaguna.massgit.configfile.Repo
import jp.unaguna.massgit.testcommon.assertion.assertNotContains
import jp.unaguna.massgit.testcommon.io.buildStringByPrintStream
import jp.unaguna.massgit.testcommon.io.createTempTextFile
import jp.unaguna.massgit.testcommon.process.DummyProcessExecutor
import jp.unaguna.massgit.testcommon.stdio.trapStdoutStderrResult
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.Arguments.arguments
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource
import java.nio.file.Path
import java.util.stream.Stream
import kotlin.io.path.createFile
import kotlin.test.Test
import kotlin.test.assertEquals

class GitProcessManagerDiffTest {
    @Test
    fun `test stdout without options`(@TempDir tempDir: Path) {
        val mainArgs = MainArgs.of(listOf("diff"))
        val repos = List(2) { index -> Repo(dirname = "repo$index") }
        val eachProcessStdout = List(repos.size) { index ->
            createTempTextFile(tempDir, "stdout$index") {
                println("diff --git a/file$index b/file$index")
                println("-old$index")
                println("+new$index")
            }
        }
        // The repository name is printed as a header line, and the output of git is printed as it is.
        val expectedStdout = buildStringByPrintStream {
            println("repo0: ")
            println("diff --git a/file0 b/file0")
            println("-old0")
            println("+new0")
            println("repo1: ")
            println("diff --git a/file1 b/file1")
            println("-old1")
            println("+new1")
        }

        val (actualStdout, actualStderr, actualExitCode) = runDiff(mainArgs, repos, eachProcessStdout)

        assertEquals(expectedStdout, actualStdout)
        assertEquals("", actualStderr)
        assertEquals(0, actualExitCode)
    }

    @Test
    fun `test stdout without options when a repository has no diff`(@TempDir tempDir: Path) {
        val mainArgs = MainArgs.of(listOf("diff"))
        val repos = List(2) { index -> Repo(dirname = "repo$index") }
        val eachProcessStdout = listOf(
            tempDir.resolve("empty").createFile(),
            createTempTextFile(tempDir, "stdout1") {
                println("+new1")
            },
        )
        // Current behavior: the header line is printed even if the repository has no diff.
        val expectedStdout = buildStringByPrintStream {
            println("repo0: ")
            println("repo1: ")
            println("+new1")
        }

        val (actualStdout, _, actualExitCode) = runDiff(mainArgs, repos, eachProcessStdout)

        assertEquals(expectedStdout, actualStdout)
        assertEquals(0, actualExitCode)
    }

    @ParameterizedTest
    @CsvSource(
        value = [
            "--name-only,/",
            "--numstat,': '",
            "--shortstat,': '",
            "--raw,': '",
            "--name-status,': '",
        ]
    )
    fun `test stdout with options which add prefix to each line`(
        option: String,
        expectedRepSuffix: String,
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(listOf("diff", option))
        val repos = List(2) { index -> Repo(dirname = "repo$index") }
        val eachProcessStdout = List(repos.size) { index ->
            createTempTextFile(tempDir, "stdout$index") {
                println("line1 of repo$index")
                println("line2 of repo$index")
            }
        }
        // Each line is prefixed with the repository name; no header line is printed.
        val expectedStdout = buildStringByPrintStream {
            println("repo0${expectedRepSuffix}line1 of repo0")
            println("repo0${expectedRepSuffix}line2 of repo0")
            println("repo1${expectedRepSuffix}line1 of repo1")
            println("repo1${expectedRepSuffix}line2 of repo1")
        }

        val (actualStdout, _, actualExitCode) = runDiff(mainArgs, repos, eachProcessStdout)

        assertEquals(expectedStdout, actualStdout)
        assertEquals(0, actualExitCode)
    }

    @ParameterizedTest
    @ValueSource(strings = ["--stat", "--cached", "HEAD"])
    fun `test stdout with options which don't add prefix to each line`(
        option: String,
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(listOf("diff", option))
        val repos = List(2) { index -> Repo(dirname = "repo$index") }
        val eachProcessStdout = List(repos.size) { index ->
            createTempTextFile(tempDir, "stdout$index") {
                println("line of repo$index")
            }
        }
        val expectedStdout = buildStringByPrintStream {
            println("repo0: ")
            println("line of repo0")
            println("repo1: ")
            println("line of repo1")
        }

        val (actualStdout, _, actualExitCode) = runDiff(mainArgs, repos, eachProcessStdout)

        assertEquals(expectedStdout, actualStdout)
        assertEquals(0, actualExitCode)
    }

    @ParameterizedTest
    @MethodSource("params of test --rep-suffix")
    fun `test --rep-suffix`(
        diffOptions: List<String>,
        expectedStdoutLines: List<String>,
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(listOf("--rep-suffix", "@", "diff") + diffOptions)
        val repos = List(2) { index -> Repo(dirname = "repo$index") }
        val eachProcessStdout = List(repos.size) { index ->
            createTempTextFile(tempDir, "stdout$index") {
                println("line of repo$index")
            }
        }
        val expectedStdout = buildStringByPrintStream {
            expectedStdoutLines.forEach { println(it) }
        }

        val (actualStdout, _, actualExitCode) = runDiff(mainArgs, repos, eachProcessStdout)

        assertEquals(expectedStdout, actualStdout)
        assertEquals(0, actualExitCode)
    }

    @Test
    fun `test stderr`(@TempDir tempDir: Path) {
        val mainArgs = MainArgs.of(listOf("diff"))
        val repos = List(2) { index -> Repo(dirname = "repo$index") }
        val eachProcessStderr = List(repos.size) { index ->
            createTempTextFile(tempDir, "stderr$index") {
                println("warning of repo$index")
            }
        }
        // stderr of git is prefixed with the repository name, and no summary is printed.
        val expectedStderr = buildStringByPrintStream {
            println("repo0: warning of repo0")
            println("repo1: warning of repo1")
        }

        val (_, actualStderr, _) = runDiff(mainArgs, repos, stderr = eachProcessStderr)

        assertEquals(expectedStderr, actualStderr)
    }

    @ParameterizedTest
    @CsvSource(
        value = [
            "0:0:0,0",
            // 'diff --exit-code' returns 1 if there are differences
            "1:0:0,1",
            "0:1:1,1",
            "1:1:1,1",
            "2:1:0,2",
            "0:1:2,2",
        ]
    )
    fun `test exit codes with --exit-code`(
        exitCodesStr: String,
        expectedExitCode: Int,
    ) {
        val mainArgs = MainArgs.of(listOf("diff", "--exit-code"))
        val exitCodes = exitCodesStr.split(":").map { it.toInt() }
        val repos = List(exitCodes.size) { index -> Repo(dirname = "repo$index") }

        val (_, actualStderr, actualExitCode) = runDiff(mainArgs, repos, exitCodes = exitCodes)

        assertEquals(expectedExitCode, actualExitCode)
        // no summary is printed into stderr
        assertNotContains(actualStderr, "Total")
    }

    @Test
    fun `test git command`(@TempDir tempDir: Path) {
        val mainArgs = MainArgs.of(listOf("diff", "--name-only", "HEAD~1"))
        val repos = List(2) { index -> Repo(dirname = "repo$index") }
        val processExecutor = DummyProcessExecutor(listOf(0, 0))
        val processManager = mainArgs.subCommand!!.gitProcessManager(
            mainArgs,
            MainConfigurations(mainArgs.mainOptions),
            processExecutor,
        )

        trapStdoutStderrResult { processManager.run(repos, massgitBaseDir = tempDir) }

        assertEquals(repos.size, processExecutor.executeCount)
        repos.forEachIndexed { index, repo ->
            val history = processExecutor.getHistory(index)
            assertEquals(listOf("git", "-C", repo.dirname, "diff", "--name-only", "HEAD~1"), history.command)
            assertEquals(tempDir, history.workDir)
        }
    }

    private fun runDiff(
        mainArgs: MainArgs,
        repos: List<Repo>,
        stdout: List<Path>? = null,
        stderr: List<Path>? = null,
        exitCodes: List<Int> = List(repos.size) { 0 },
    ): Triple<String, String, Int> {
        val processExecutor = DummyProcessExecutor(exitCodes, stdout = stdout, stderr = stderr)
        val processManager = mainArgs.subCommand!!.gitProcessManager(
            mainArgs,
            MainConfigurations(mainArgs.mainOptions),
            processExecutor,
        )

        val (actualStdout, actualStderr, actualExitCode) = trapStdoutStderrResult {
            processManager.run(repos)
        }
        assertEquals(repos.size, processExecutor.executeCount)
        return Triple(actualStdout, actualStderr, actualExitCode)
    }

    companion object {
        @JvmStatic
        fun `params of test --rep-suffix`(): Stream<Arguments> = Stream.of(
            // header mode
            arguments(
                emptyList<String>(),
                listOf("repo0@", "line of repo0", "repo1@", "line of repo1"),
            ),
            // prefix mode; --rep-suffix takes precedence over the default '/' of --name-only
            arguments(
                listOf("--name-only"),
                listOf("repo0@line of repo0", "repo1@line of repo1"),
            ),
            arguments(
                listOf("--numstat"),
                listOf("repo0@line of repo0", "repo1@line of repo1"),
            ),
        )
    }
}
