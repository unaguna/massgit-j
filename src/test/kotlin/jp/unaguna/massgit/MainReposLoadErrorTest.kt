package jp.unaguna.massgit

import jp.unaguna.massgit.configfile.Repo
import jp.unaguna.massgit.exception.MassgitException
import jp.unaguna.massgit.testcommon.process.DummyProcessExecutor
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests of errors on loading repos.json and filtering repositories by markers.
 */
class MainReposLoadErrorTest {
    @Test
    fun `error if repos file doesn't exist`(@TempDir tempDir: Path) {
        val reposPath = tempDir.resolve("repos.json")
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val e = assertThrows<MassgitException> {
            runWithReposFile(listOf("ls-files"), reposPath, processExecutor)
        }

        assertEquals("failed to load repos file: the repos file is not found: $reposPath", e.consoleMessage)
        assertEquals(0, processExecutor.executeCount)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "{",
            // not an array
            """{"dirname": "repo1"}""",
            // dirname is required
            """[{"url": "https://example.com/repo1"}]""",
        ]
    )
    fun `error if repos file is invalid`(reposJson: String, @TempDir tempDir: Path) {
        val reposPath = tempDir.resolve("repos.json").apply { writeText(reposJson) }
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val e = assertThrows<MassgitException> {
            runWithReposFile(listOf("ls-files"), reposPath, processExecutor)
        }

        assertEquals("failed to load repos file", e.consoleMessage)
        assertEquals(0, processExecutor.executeCount)
    }

    @Test
    fun `error if repos file has no repositories`(@TempDir tempDir: Path) {
        val reposPath = tempDir.resolve("repos.json").apply { writeText("[]") }
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val e = assertThrows<MassgitException> {
            runWithReposFile(listOf("ls-files"), reposPath, processExecutor)
        }

        assertEquals("No target repositories have been registered.", e.consoleMessage)
        assertEquals(0, processExecutor.executeCount)
    }

    @ParameterizedTest
    @ValueSource(strings = ["ls-files", "mg-clone", "mg-marker"])
    fun `error if no repositories match the marker condition`(subcommand: String) {
        val repos = listOf(
            Repo(dirname = "repo1", markers = listOf("m1"), url = "https://example.com/repo1"),
            Repo(dirname = "repo2", url = "https://example.com/repo2"),
        )
        val processExecutor = DummyProcessExecutor(listOf(0, 0))
        val args = listOf("-m", "m9", subcommand) + if (subcommand == "mg-marker") listOf("list") else emptyList()

        val e = assertThrows<MassgitException> {
            Main().run(MainArgs.of(args), reposInj = repos, processExecutor = processExecutor)
        }

        assertEquals("No repositories were targeted.", e.consoleMessage)
        assertEquals(0, processExecutor.executeCount)
    }

    @ParameterizedTest
    @ValueSource(strings = ["m1 and", "and m1", "m1 m2", "(m1", "m1)", "not"])
    fun `error if marker condition is illegal`(markerExpression: String) {
        val repos = listOf(
            Repo(dirname = "repo1", markers = listOf("m1")),
            Repo(dirname = "repo2"),
        )
        val processExecutor = DummyProcessExecutor(listOf(0, 0))

        val e = assertThrows<MassgitException> {
            Main().run(
                MainArgs.of(listOf("-m", markerExpression, "ls-files")),
                reposInj = repos,
                processExecutor = processExecutor,
            )
        }

        assertEquals("illegal marker condition expression: $markerExpression", e.consoleMessage)
        assertEquals(0, processExecutor.executeCount)
    }

    private fun runWithReposFile(args: List<String>, reposPath: Path, processExecutor: DummyProcessExecutor): Int {
        val mainArgs = MainArgs.of(args)
        val conf = MainConfigurations(mainArgs.mainOptions, reposFilePathInj = reposPath)
        return Main().run(mainArgs, conf, processExecutor = processExecutor)
    }
}
