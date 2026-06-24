package com.github.mcp.reminder.service

import com.github.mcp.reminder.model.Reminder
import java.time.Instant

interface ReminderService {
    suspend fun createReminder(chatId: Long, text: String, executeAt: Instant): Reminder
    suspend fun getPendingReminders(): List<Reminder>
    suspend fun getDueReminders(now: Instant): List<Reminder>
    suspend fun markSent(id: Long)
}
