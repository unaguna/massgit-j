package jp.unaguna.massgit.summaryprinter

import jp.unaguna.massgit.GitProcessResult
import jp.unaguna.massgit.SummaryPrinter
import org.slf4j.LoggerFactory

/**
 * Summary printer for grep, to output only into logging, not into stderr.
 *
 * Since `git grep` returns 1 when no match is found, repositories whose process returns 1 are counted as
 * 'Unmatched', not as 'Failed'.
 */
class GrepSummaryPrinter<An> : SummaryPrinter<An> {
    override fun printSummary(results: List<GitProcessResult<An>>) {
        val matched = results.count { it.process.isLeftAnd { p -> p.exitValue() == EXIT_CODE_MATCHED } }
        val unmatched = results.count { it.process.isLeftAnd { p -> p.exitValue() == EXIT_CODE_UNMATCHED } }
        val failed = results.size - matched - unmatched

        logger.info(
            "Matched repos: {}, Unmatched repos: {}, Failed repos: {}, Total repos: {}",
            matched,
            unmatched,
            failed,
            results.size,
        )
    }

    companion object {
        private val logger by lazy { LoggerFactory.getLogger(GrepSummaryPrinter::class.java) }
        private const val EXIT_CODE_MATCHED = 0
        private const val EXIT_CODE_UNMATCHED = 1
    }
}
