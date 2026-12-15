package jp.unaguna.massgit.testcommon.logging

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory

/**
 * Capture formatted log messages output by the specified logger while executing the block.
 */
fun captureLogs(loggerClass: Class<*>, level: Level = Level.INFO, block: () -> Unit): List<String> {
    val logger = LoggerFactory.getLogger(loggerClass) as Logger
    val originalLevel = logger.level
    val appender = ListAppender<ILoggingEvent>().apply { start() }

    logger.level = level
    logger.addAppender(appender)
    try {
        block()
    } finally {
        logger.detachAppender(appender)
        logger.level = originalLevel
        appender.stop()
    }

    return appender.list.map { it.formattedMessage }
}
