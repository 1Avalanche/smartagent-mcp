package com.github.mcp.reminder.notifier

import org.slf4j.LoggerFactory

class LoggingReminderNotifier : ReminderNotifier {

    private val log = LoggerFactory.getLogger(LoggingReminderNotifier::class.java)

    override suspend fun send(chatId: Long, text: String) {
        log.info("[REMINDER] chatId={} text={}", chatId, text)
    }
}
