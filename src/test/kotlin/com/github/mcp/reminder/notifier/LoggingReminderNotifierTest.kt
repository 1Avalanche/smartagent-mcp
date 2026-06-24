package com.github.mcp.reminder.notifier

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class LoggingReminderNotifierTest {

    private val notifier = LoggingReminderNotifier()

    @Test
    fun `send completes without throwing for valid chatId and text`() = runTest {
        notifier.send(chatId = 42L, text = "Buy milk")
    }

    @Test
    fun `send completes without throwing for empty text`() = runTest {
        notifier.send(chatId = 1L, text = "")
    }

    @Test
    fun `send completes without throwing for zero chatId`() = runTest {
        notifier.send(chatId = 0L, text = "reminder")
    }
}
