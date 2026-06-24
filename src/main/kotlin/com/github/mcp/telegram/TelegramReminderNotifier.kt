package com.github.mcp.telegram

import com.github.mcp.reminder.notifier.ReminderNotifier
import org.slf4j.LoggerFactory

class TelegramReminderNotifier(
    private val telegramClient: TelegramClient,
) : ReminderNotifier {

    private val log = LoggerFactory.getLogger(TelegramReminderNotifier::class.java)

    override suspend fun send(chatId: Long, text: String) {
        log.debug("Dispatching reminder via Telegram chatId={}", chatId)
        telegramClient.sendMessage(chatId, text)
    }
}
