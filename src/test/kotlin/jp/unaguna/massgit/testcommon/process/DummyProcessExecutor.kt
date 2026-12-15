package jp.unaguna.massgit.testcommon.process

import jp.unaguna.massgit.ProcessExecutor
import jp.unaguna.massgit.testcommon.io.EmptyInputStream
import jp.unaguna.massgit.testcommon.io.EmptyOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Path
import kotlin.io.path.inputStream

/**
 * Mock of [ProcessExecutor] which doesn't run actual processes.
 *
 * @param exitCodes exit codes of each process in execution order. If exhausted, 0 is used.
 * @param stdout files whose contents are used as stdout of each process in execution order.
 * @param stderr files whose contents are used as stderr of each process in execution order.
 * @param errorAt 0-based execution indices at which [execute] throws [DummyProcessStartException]
 *   instead of returning a process, as if the process failed to start.
 *   Even then, an element of [exitCodes], [stdout] and [stderr] is consumed
 *   so that the n-th element of them always corresponds to the n-th execution.
 */
class DummyProcessExecutor(
    exitCodes: List<Int>,
    stdout: List<Path>? = null,
    stderr: List<Path>? = null,
    private val errorAt: Set<Int> = emptySet(),
) : ProcessExecutor {
    val exitCodesStock = ArrayDeque(exitCodes)
    val stdoutStock = if (stdout != null) ArrayDeque(stdout) else null
    val stderrStock = if (stderr != null) ArrayDeque(stderr) else null
    var executeCount = 0
        private set
    private val commandHistory: MutableList<HistoryLine> = mutableListOf()

    override fun execute(
        command: List<String>,
        workingDir: Path?
    ): Process {
        val nextExitCode = exitCodesStock.removeFirstOrNull() ?: 0
        val nextStdout = stdoutStock?.removeFirstOrNull()
        val nextStderr = stderrStock?.removeFirstOrNull()
        val executionIndex = executeCount
        executeCount += 1
        commandHistory.add(HistoryLine(command, workingDir))

        if (executionIndex in errorAt) {
            throw DummyProcessStartException(executionIndex)
        }

        return DummyProcess(nextExitCode, stdout = nextStdout, stderr = nextStderr)
    }

    fun getHistory(index: Int) = commandHistory[index]

    fun getHistories() = commandHistory.toList()

    data class HistoryLine(val command: List<String>, val workDir: Path?) {
        val dirname: String?
            get() {
                val indexOfC = command.indexOf("-C")
                return if (indexOfC == -1) null else command[indexOfC + 1]
            }
    }

    class DummyProcess(
        private val exitCode: Int,
        private val stdout: Path? = null,
        private val stderr: Path? = null,
    ) : Process() {
        private val stdoutStream by lazy {
            stdout?.inputStream() ?: EmptyInputStream()
        }

        private val stderrStream by lazy {
            stderr?.inputStream() ?: EmptyInputStream()
        }

        override fun getOutputStream(): OutputStream {
            return EmptyOutputStream()
        }

        override fun getInputStream(): InputStream {
            return stdoutStream
        }

        override fun getErrorStream(): InputStream {
            return stderrStream
        }

        override fun waitFor(): Int {
            return exitValue()
        }

        override fun exitValue(): Int {
            return exitCode
        }

        override fun destroy() {
            // do nothing
        }
    }
}

class DummyProcessStartException(executionIndex: Int) :
    RuntimeException("mock to fail to start process at execution index $executionIndex")
