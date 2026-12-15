package jp.unaguna.massgit

import jp.unaguna.massgit.configfile.Repo
import jp.unaguna.massgit.summaryprinter.GrepSummaryPrinter
import jp.unaguna.massgit.testcommon.assertion.assertNotContains
import jp.unaguna.massgit.testcommon.io.buildStringByPrintStream
import jp.unaguna.massgit.testcommon.io.createTempTextFile
import jp.unaguna.massgit.testcommon.logging.captureLogs
import jp.unaguna.massgit.testcommon.process.DummyProcessExecutor
import jp.unaguna.massgit.testcommon.process.PreErrorProcessExecutor
import jp.unaguna.massgit.testcommon.stdio.trapStdoutStderr
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class GitProcessManagerGrepTest {
    @ParameterizedTest
    @CsvSource(
        value = [
            "0:0:0,0",
            "1:0:0,0",
            "0:0:1,0",
            "0:1:1,0",
            // not found (1) if all processes return not found (1)
            "1:1:1,1",
            // error if one or more processes return error
            "2:1:1,2",
            "1:2:1,2",
            "1:1:2,2",
            "2:0:0,2",
            "0:2:0,2",
            "0:0:2,2",
            "0:2:5,5",
        ]
    )
    fun test_exit_codes(
        exitCodesStr: String,
        expectedExitCode: Int,
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(listOf("grep", "word"))
        val conf = MainConfigurations(mainArgs.mainOptions)
        val exitCodes = exitCodesStr.split(":").map { it.toInt() }
        val repos = List(exitCodes.size) { index ->
            Repo(dirname = "repo$index")
        }
        val processExecutor = DummyProcessExecutor(exitCodes)
        val processManager = mainArgs.subCommand!!.gitProcessManager(
            mainArgs,
            conf,
            processExecutor,
        )

        val actualExitCode = processManager.run(repos, massgitBaseDir = tempDir)
        assertEquals(expectedExitCode, actualExitCode)
        assertEquals(repos.size, processExecutor.executeCount)
    }

    @Test
    fun test_stdout(
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(listOf("grep", "word"))
        val conf = MainConfigurations(mainArgs.mainOptions)
        val exitCodes = listOf(0, 0, 0)
        val repos = List(exitCodes.size) { index ->
            Repo(dirname = "repo$index")
        }
        val eachProcessStdout = List(exitCodes.size) { index ->
            createTempTextFile(tempDir, "stdout$index") {
                println("gradle.properties:org.gradle.jvmargs=-Xmx2048M")
                println("Binary file gradle/wrapper/gradle-wrapper.jar matches")
            }
        }
        val expectedStdout = buildStringByPrintStream {
            println("repo0/gradle.properties:org.gradle.jvmargs=-Xmx2048M")
            println("repo0/Binary file gradle/wrapper/gradle-wrapper.jar matches")
            println("repo1/gradle.properties:org.gradle.jvmargs=-Xmx2048M")
            println("repo1/Binary file gradle/wrapper/gradle-wrapper.jar matches")
            println("repo2/gradle.properties:org.gradle.jvmargs=-Xmx2048M")
            println("repo2/Binary file gradle/wrapper/gradle-wrapper.jar matches")
        }

        val processExecutor = DummyProcessExecutor(exitCodes, stdout = eachProcessStdout)
        val processManager = mainArgs.subCommand!!.gitProcessManager(
            mainArgs,
            conf,
            processExecutor,
        )

        val (actualStdout, actualStderr) = trapStdoutStderr {
            processManager.run(repos, massgitBaseDir = tempDir)
        }
        assertEquals(expectedStdout, actualStdout)
        // not contain summary in stderr
        assertNotContains(actualStderr, "Total")
        assertEquals(repos.size, processExecutor.executeCount)
    }

    @Test
    fun `test stdout --name-only`(
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(listOf("grep", "--name-only", "word"))
        val conf = MainConfigurations(mainArgs.mainOptions)
        val exitCodes = listOf(0, 0, 0)
        val repos = List(exitCodes.size) { index ->
            Repo(dirname = "repo$index")
        }
        val eachProcessStdout = List(exitCodes.size) { index ->
            createTempTextFile(tempDir, "stdout$index") {
                println("gradle.properties")
                println("gradle/wrapper/gradle-wrapper.jar")
            }
        }
        val expectedStdout = buildStringByPrintStream {
            println("repo0/gradle.properties")
            println("repo0/gradle/wrapper/gradle-wrapper.jar")
            println("repo1/gradle.properties")
            println("repo1/gradle/wrapper/gradle-wrapper.jar")
            println("repo2/gradle.properties")
            println("repo2/gradle/wrapper/gradle-wrapper.jar")
        }

        val processExecutor = DummyProcessExecutor(exitCodes, stdout = eachProcessStdout)
        val processManager = mainArgs.subCommand!!.gitProcessManager(
            mainArgs,
            conf,
            processExecutor,
        )

        val (actualStdout, actualStderr) = trapStdoutStderr {
            processManager.run(repos, massgitBaseDir = tempDir)
        }
        assertEquals(expectedStdout, actualStdout)
        // not contain summary in stderr
        assertNotContains(actualStderr, "Total")
        assertEquals(repos.size, processExecutor.executeCount)
    }

    @ParameterizedTest
    @CsvSource(
        value = [
            "0:0:0,3,0,0",
            "1:1:1,0,3,0",
            "2:2:2,0,0,3",
            "0:1:2,1,1,1",
            "0:1:128:1,1,2,1",
        ]
    )
    fun test_summary_log(
        exitCodesStr: String,
        expectedMatched: Int,
        expectedUnmatched: Int,
        expectedFailed: Int,
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(listOf("grep", "word"))
        val conf = MainConfigurations(mainArgs.mainOptions)
        val exitCodes = exitCodesStr.split(":").map { it.toInt() }
        val repos = List(exitCodes.size) { index ->
            Repo(dirname = "repo$index")
        }
        val processExecutor = DummyProcessExecutor(exitCodes)
        val processManager = mainArgs.subCommand!!.gitProcessManager(
            mainArgs,
            conf,
            processExecutor,
        )

        val logs = captureLogs(GrepSummaryPrinter::class.java) {
            processManager.run(repos, massgitBaseDir = tempDir)
        }

        assertEquals(
            listOf(
                "Matched repos: $expectedMatched, Unmatched repos: $expectedUnmatched, " +
                    "Failed repos: $expectedFailed, Total repos: ${repos.size}",
            ),
            logs,
        )
    }

    @Test
    fun `test summary log when processes cannot start`(
        @TempDir tempDir: Path,
    ) {
        val mainArgs = MainArgs.of(listOf("grep", "word"))
        val conf = MainConfigurations(mainArgs.mainOptions)
        val repos = List(2) { index ->
            Repo(dirname = "repo$index")
        }
        val processExecutor = PreErrorProcessExecutor()
        val processManager = mainArgs.subCommand!!.gitProcessManager(
            mainArgs,
            conf,
            processExecutor,
        )

        val logs = captureLogs(GrepSummaryPrinter::class.java) {
            // suppress error messages printed to stderr for each repository that cannot start a process
            trapStdoutStderr {
                processManager.run(repos, massgitBaseDir = tempDir)
            }
        }

        assertEquals(
            listOf("Matched repos: 0, Unmatched repos: 0, Failed repos: 2, Total repos: 2"),
            logs,
        )
    }
}
