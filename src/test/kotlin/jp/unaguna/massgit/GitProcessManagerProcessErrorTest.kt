package jp.unaguna.massgit

import jp.unaguna.massgit.configfile.Repo
import jp.unaguna.massgit.testcommon.assertion.assertNotContains
import jp.unaguna.massgit.testcommon.io.createTempTextFile
import jp.unaguna.massgit.testcommon.process.DummyProcessExecutor
import jp.unaguna.massgit.testcommon.stdio.trapStdoutStderrResult
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.Arguments.arguments
import org.junit.jupiter.params.provider.MethodSource
import java.nio.file.Path
import java.util.stream.Stream
import kotlin.test.assertContains
import kotlin.test.assertEquals

/**
 * Tests for the case that some git processes fail to start.
 */
class GitProcessManagerProcessErrorTest {
    @ParameterizedTest
    @MethodSource("params of test process error")
    fun `test process error`(
        subcommandArgs: List<String>,
        summaryFormat: SummaryFormat,
        exitCodes: List<Int>,
        errorAt: Set<Int>,
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(subcommandArgs)
        val conf = MainConfigurations(mainArgs.mainOptions)
        val repos = List(exitCodes.size) { index ->
            Repo(dirname = "repo$index")
        }
        val eachProcessStdout = List(exitCodes.size) { index ->
            createTempTextFile(tempDir, "stdout$index") {
                println("output of repo$index")
            }
        }
        val processExecutor = DummyProcessExecutor(exitCodes, stdout = eachProcessStdout, errorAt = errorAt)
        val processManager = mainArgs.subCommand!!.gitProcessManager(
            mainArgs,
            conf,
            processExecutor,
        )

        val (actualStdout, actualStderr, actualExitCode) = trapStdoutStderrResult {
            processManager.run(repos, massgitBaseDir = tempDir)
        }

        // If at least one process fails to start, exit code is 127 regardless of the others.
        assertEquals(127, actualExitCode)

        // The failure of a repository doesn't stop processing the other repositories.
        assertEquals(repos.size, processExecutor.executeCount)

        repos.forEachIndexed { index, repo ->
            val errorMessage = "${repo.dirname}: canceled to run the git process"
            if (index in errorAt) {
                assertContains(actualStderr, errorMessage)
                assertNotContains(actualStdout, "output of ${repo.dirname}")
            } else {
                assertNotContains(actualStderr, errorMessage)
                assertContains(actualStdout, "output of ${repo.dirname}")
            }
        }

        // Repositories whose process fails to start are counted as 'Failed'.
        val failedCnt = repos.indices.count { it in errorAt || exitCodes[it] != 0 }
        val successCnt = repos.size - failedCnt
        when (summaryFormat) {
            SummaryFormat.REGULAR -> assertContains(
                actualStderr,
                "Success: $successCnt, Failed: $failedCnt, Total: ${repos.size}",
            )
            SummaryFormat.PULL -> assertContains(
                actualStderr,
                "Success: $successCnt, Already UP-TO-DATE: 0, Failed: $failedCnt, Total: ${repos.size}",
            )
            SummaryFormat.NONE -> assertNotContains(actualStderr, "Total")
        }
    }

    enum class SummaryFormat {
        REGULAR,
        PULL,
        NONE,
    }

    companion object {
        private val subcommands = listOf(
            // OtherGitSubcommand uses RegularExitCodeDecider and RegularSummaryPrinter
            Pair(listOf("fetch"), SummaryFormat.REGULAR),
            Pair(listOf("pull"), SummaryFormat.PULL),
            // grep uses GrepExitCodeDecider
            Pair(listOf("grep", "word"), SummaryFormat.NONE),
            Pair(listOf("ls-files"), SummaryFormat.NONE),
            Pair(listOf("diff"), SummaryFormat.NONE),
            Pair(listOf("diff", "--name-only"), SummaryFormat.NONE),
        )

        // Pairs of (exit codes, indices of processes which fail to start)
        private val errorPatterns = listOf(
            Pair(listOf(0, 0, 0), setOf(0)),
            Pair(listOf(0, 0, 0), setOf(1)),
            Pair(listOf(0, 0, 0), setOf(2)),
            Pair(listOf(0, 0, 0), setOf(0, 1, 2)),
            // 127 even if the others return 1 ('not found' for grep)
            Pair(listOf(1, 1, 1), setOf(1)),
            // 127 even if the others return an error code
            Pair(listOf(2, 0, 0), setOf(1)),
        )

        @JvmStatic
        fun `params of test process error`(): Stream<Arguments> = subcommands.flatMap { (args, summary) ->
            errorPatterns.map { (exitCodes, errorAt) -> arguments(args, summary, exitCodes, errorAt) }
        }.stream()
    }
}
