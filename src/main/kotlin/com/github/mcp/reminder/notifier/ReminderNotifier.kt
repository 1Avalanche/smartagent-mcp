package com.github.mcp.reminder.notifier

interface ReminderNotifier {
    suspend fun send(chatId: Long, text: String)
}
