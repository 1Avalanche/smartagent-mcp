package com.github.mcp.telegram

import com.github.mcp.reminder.notifier.ReminderNotifier
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory

class TelegramReminderNotifier(
    private val telegramClient: TelegramClient,
) : ReminderNotifier {

    private val log = LoggerFactory.getLogger(TelegramReminderNotifier::class.java)

    override suspend fun send(chatId: Long, text: String) {
        log.info("Sending reminder to Telegram. chatId={} text={}", chatId, text)
        try {
            telegramClient.sendMessage(chatId, text)
            log.info("Telegram reminder delivered. chatId={}", chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("Telegram reminder delivery failed. chatId={}", chatId, e)
            throw e
        }
    }
}
