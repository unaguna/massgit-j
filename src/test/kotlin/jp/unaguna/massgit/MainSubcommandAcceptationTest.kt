package jp.unaguna.massgit

import jp.unaguna.massgit.configfile.Prop
import jp.unaguna.massgit.configfile.Repo
import jp.unaguna.massgit.exception.MassgitException
import jp.unaguna.massgit.testcommon.io.createTempTextFile
import jp.unaguna.massgit.testcommon.process.DummyProcessExecutor
import jp.unaguna.massgit.testcommon.stdio.trapStdoutStderrResult
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.nio.file.Path
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/**
 * Tests of [Main.run] about whether the subcommand is accepted.
 */
class MainSubcommandAcceptationTest {
    private val repos = listOf(
        Repo(dirname = "repo1"),
        Repo(dirname = "repo2"),
    )

    @ParameterizedTest
    @ValueSource(strings = ["clone", "init", "help"])
    fun `prohibited subcommand by default properties is not executed`(subcommand: String) {
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val e = assertThrows<MassgitException> {
            Main().run(MainArgs.of(listOf(subcommand)), reposInj = repos, processExecutor = processExecutor)
        }

        assertEquals("subcommand '$subcommand' is prohibited", e.consoleMessage)
        assertEquals(0, processExecutor.executeCount)
    }

    @ParameterizedTest
    @ValueSource(strings = ["unknown-subcommand", "Fetch"])
    fun `unknown subcommand by default properties is not executed`(subcommand: String) {
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val e = assertThrows<MassgitException> {
            Main().run(MainArgs.of(listOf(subcommand)), reposInj = repos, processExecutor = processExecutor)
        }

        assertEquals("unknown subcommand '$subcommand'", e.consoleMessage)
        assertEquals(0, processExecutor.executeCount)
    }

    @ParameterizedTest
    @CsvSource(
        value = [
            // known and not prohibited
            "cmd1,OK",
            // known and prohibited
            "cmd2,PROHIBITED",
            // unknown and not prohibited
            "cmd3,UNKNOWN",
            // unknown and prohibited; 'prohibited' takes precedence over 'unknown'
            "cmd4,PROHIBITED",
        ]
    )
    fun `test subcommand acceptation`(
        subcommand: String,
        expected: MainConfigurations.SubcommandAcceptation,
        @TempDir tempDir: Path,
    ) {
        val propPath = createTempTextFile(tempDir, "prop") {
            println("subcommands.known=cmd1, cmd2")
            println("subcommands.prohibited.default=false")
            println("subcommands.prohibited.cmd2=true")
            println("subcommands.prohibited.cmd4=true")
        }
        val conf = MainConfigurations(MassgitOptions.build(emptyList()).first, propOnly(propPath, tempDir))

        assertEquals(expected, conf.subcommandAcceptation(subcommand))
    }

    @Test
    fun `all subcommands are known if subcommands-known is not defined`(@TempDir tempDir: Path) {
        val propPath = createTempTextFile(tempDir, "prop") {
            println("subcommands.prohibited.default=false")
        }
        val conf = MainConfigurations(MassgitOptions.build(emptyList()).first, propOnly(propPath, tempDir))

        assertEquals(
            MainConfigurations.SubcommandAcceptation.OK,
            conf.subcommandAcceptation("any-subcommand"),
        )
    }

    @Test
    fun `usage is printed if subcommand is not specified`() {
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val (actualStdout, actualStderr, actualExitCode) = trapStdoutStderrResult {
            Main().run(MainArgs.of(listOf("--rep-suffix", "@")), reposInj = repos, processExecutor = processExecutor)
        }

        assertEquals(127, actualExitCode)
        assert(actualStdout.startsWith("Usage:")) { "stdout: $actualStdout" }
        assertContains(actualStdout, "massgit [<options>] <subcommand> [<args>]")
        assertEquals("", actualStderr)
        assertEquals(0, processExecutor.executeCount)
    }

    @Test
    fun `--help is prior to --version`() {
        val (actualStdout, _, actualExitCode) = trapStdoutStderrResult {
            Main().run(MainArgs.of(listOf("--version", "--help")), reposInj = repos)
        }

        assertEquals(0, actualExitCode)
        assertContains(actualStdout, "massgit [<options>] <subcommand> [<args>]")
        assert(!actualStdout.startsWith("massgit on java")) { "stdout: $actualStdout" }
    }

    @ParameterizedTest
    @ValueSource(strings = ["fetch", "clone", "unknown-subcommand"])
    fun `root --help with subcommand prints root help without executing subcommand`(subcommand: String) {
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val (actualStdout, actualStderr, actualExitCode) = trapStdoutStderrResult {
            Main().run(MainArgs.of(listOf("--help", subcommand)), reposInj = repos, processExecutor = processExecutor)
        }

        assertEquals(0, actualExitCode)
        assertContains(actualStdout, "massgit [<options>] <subcommand> [<args>]")
        assertEquals("", actualStderr)
        assertEquals(0, processExecutor.executeCount)
    }

    @Test
    fun `--help for git subcommand without help definition`() {
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val (actualStdout, actualStderr, actualExitCode) = trapStdoutStderrResult {
            Main().run(MainArgs.of(listOf("fetch", "--help")), reposInj = repos, processExecutor = processExecutor)
        }

        assertEquals(127, actualExitCode)
        assertEquals("", actualStdout)
        assertContains(actualStderr, "cannot use --help for 'massgit fetch'.")
        assertEquals(0, processExecutor.executeCount)
    }

    @Test
    fun `unknown root option`() {
        val e = assertThrows<MassgitException> {
            MainArgs.of(listOf("--unknown", "fetch"))
        }

        assertEquals("Unknown option: --unknown", e.consoleMessage)
    }

    private fun propOnly(propPath: Path, tempDir: Path): Prop {
        val emptyUrl = createTempFile(tempDir, "empty").toUri().toURL()
        return Prop(
            defaultUrl = propPath.toUri().toURL(),
            defaultByExecutableTypeUrl = emptyUrl,
            systemUrl = emptyUrl,
            systemByExecutableTypeUrl = emptyUrl,
            localUrl = emptyUrl,
            localByExecutableTypeUrl = emptyUrl,
        )
    }
}
